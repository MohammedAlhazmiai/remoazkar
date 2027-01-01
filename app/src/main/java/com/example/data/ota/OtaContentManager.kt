package com.example.data.ota

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.data.HijriDate
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

data class OtaSyncState(
    val manifest: OtaManifest? = null,
    val appliedVersion: Int = 0,
    val lastSyncMillis: Long = 0L,
    val isSyncing: Boolean = false,
    val lastStatus: OtaSyncStatus = OtaSyncStatus.Idle,
    val dismissedAnnouncementId: String? = null
)

sealed class OtaSyncStatus {
    object Idle : OtaSyncStatus()
    data class Updated(val version: Int) : OtaSyncStatus()
    data class UpToDate(val version: Int) : OtaSyncStatus()
    data class Incompatible(val reason: String) : OtaSyncStatus()
    data class Failed(val reason: String) : OtaSyncStatus()
}

/**
 * مدير المزامنة الهوائية للمحتوى والإعدادات (OTA Content & Config Manager).
 *
 * يجلب ملف JSON خفيفًا وموثق الإصدار عبر HTTPS من المستودع، يتحقق من صحته وحجمه
 * وتوافقه مع رقم إصدار التطبيق، ثم يخزّنه ذريًا داخل ذاكرة التطبيق الخاصة مع بقاء
 * المحتوى المدمج كخطة احتياطية كاملة عند انقطاع الإنترنت.
 */
object OtaContentManager {

    private const val TAG = "OtaContentManager"
    private const val PREFS_NAME = "ota_content_prefs"
    private const val KEY_LAST_SYNC_MILLIS = "last_sync_millis"
    private const val KEY_APPLIED_VERSION = "applied_content_version"
    private const val KEY_DISMISSED_ANNOUNCEMENT = "dismissed_announcement_id"
    private const val OTA_DIR_NAME = "ota"
    private const val CACHE_FILE_NAME = "remote_content_v1.json"
    private const val AUTOMATIC_SYNC_INTERVAL_MILLIS = 30L * 60L * 1000L // 30 دقيقة

    const val MANIFEST_URL =
        "https://raw.githubusercontent.com/MohammedAlhazmiai/remoazkar/main/ota/remote_content.json"

    private val syncMutex = Mutex()
    private val _state = MutableStateFlow(OtaSyncState())
    val state: StateFlow<OtaSyncState> = _state.asStateFlow()

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val manifestAdapter by lazy {
        moshi.adapter(OtaManifest::class.java)
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastSync = prefs.getLong(KEY_LAST_SYNC_MILLIS, 0L)
        val dismissed = prefs.getString(KEY_DISMISSED_ANNOUNCEMENT, null)
        val cachedManifest = readCachedManifest(appCtx)
        val appliedVersion = cachedManifest?.contentVersion ?: 0

        _state.value = OtaSyncState(
            manifest = cachedManifest,
            appliedVersion = appliedVersion,
            lastSyncMillis = lastSync,
            isSyncing = false,
            lastStatus = if (cachedManifest != null) OtaSyncStatus.UpToDate(appliedVersion) else OtaSyncStatus.Idle,
            dismissedAnnouncementId = dismissed
        )
        initialized = true
    }

    suspend fun sync(context: Context, force: Boolean = false): OtaSyncStatus =
        withContext(Dispatchers.IO) {
            val appCtx = context.applicationContext
            init(appCtx)

            syncMutex.withLock {
                val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val now = System.currentTimeMillis()
                val lastSync = prefs.getLong(KEY_LAST_SYNC_MILLIS, 0L)
                if (!force && lastSync > 0L && (now - lastSync) < AUTOMATIC_SYNC_INTERVAL_MILLIS) {
                    return@withLock _state.value.lastStatus
                }

                _state.value = _state.value.copy(isSyncing = true)

                try {
                    val bodyText = fetchManifestJson()
                    if (bodyText == null) {
                        val fail = OtaSyncStatus.Failed("تعذّر الاتصال بملف المحتوى الهوائي.")
                        _state.value = _state.value.copy(isSyncing = false, lastStatus = fail)
                        return@withLock fail
                    }

                    val parsed = runCatching { manifestAdapter.fromJson(bodyText) }.getOrNull()
                    if (parsed == null) {
                        val fail = OtaSyncStatus.Failed("تنسيق ملف التحديث الهوائي غير صالح.")
                        _state.value = _state.value.copy(isSyncing = false, lastStatus = fail)
                        return@withLock fail
                    }

                    when (val validation = OtaValidator.validate(parsed, BuildConfig.VERSION_CODE)) {
                        is OtaValidationResult.Invalid -> {
                            val status = OtaSyncStatus.Incompatible(validation.reason)
                            prefs.edit().putLong(KEY_LAST_SYNC_MILLIS, now).apply()
                            _state.value = _state.value.copy(
                                isSyncing = false,
                                lastSyncMillis = now,
                                lastStatus = status
                            )
                            return@withLock status
                        }
                        is OtaValidationResult.Valid -> {
                            val sanitized = validation.sanitized
                            val currentVersion = _state.value.appliedVersion
                            if (sanitized.contentVersion < currentVersion) {
                                // لا نعود لإصدار أقدم من المحتوى تلقائيًا لتفادي أي تراجع غير مقصود
                                prefs.edit().putLong(KEY_LAST_SYNC_MILLIS, now).apply()
                                val status = OtaSyncStatus.UpToDate(currentVersion)
                                _state.value = _state.value.copy(
                                    isSyncing = false,
                                    lastSyncMillis = now,
                                    lastStatus = status
                                )
                                return@withLock status
                            }

                            val serialized = manifestAdapter.toJson(sanitized)
                            writeCachedManifestAtomically(appCtx, serialized)
                            prefs.edit()
                                .putLong(KEY_LAST_SYNC_MILLIS, now)
                                .putInt(KEY_APPLIED_VERSION, sanitized.contentVersion)
                                .apply()

                            val status = if (sanitized.contentVersion > currentVersion) {
                                OtaSyncStatus.Updated(sanitized.contentVersion)
                            } else {
                                OtaSyncStatus.UpToDate(sanitized.contentVersion)
                            }

                            _state.value = _state.value.copy(
                                manifest = sanitized,
                                appliedVersion = sanitized.contentVersion,
                                lastSyncMillis = now,
                                isSyncing = false,
                                lastStatus = status
                            )
                            return@withLock status
                        }
                    }
                } catch (error: Exception) {
                    Log.w(TAG, "OTA content sync failed", error)
                    val fail = OtaSyncStatus.Failed("تعذّر تحديث المحتوى حاليًا.")
                    _state.value = _state.value.copy(isSyncing = false, lastStatus = fail)
                    return@withLock fail
                }
            }
        }

    fun dismissAnnouncement(context: Context, announcementId: String) {
        if (announcementId.isBlank()) return
        val appCtx = context.applicationContext
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DISMISSED_ANNOUNCEMENT, announcementId)
            .apply()
        _state.value = _state.value.copy(dismissedAnnouncementId = announcementId)
    }

    fun resetToBundledDefaults(context: Context) {
        val appCtx = context.applicationContext
        runCatching { cacheFile(appCtx).delete() }
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_APPLIED_VERSION)
            .remove(KEY_LAST_SYNC_MILLIS)
            .remove(KEY_DISMISSED_ANNOUNCEMENT)
            .apply()
        _state.value = OtaSyncState(lastStatus = OtaSyncStatus.Idle)
    }

    fun activeAnnouncement(): OtaAnnouncement? {
        val snapshot = _state.value
        val manifest = snapshot.manifest ?: return null
        if (!manifest.featureFlags.showAnnouncementBanner) return null
        val ann = manifest.announcement ?: return null
        if (!ann.enabled || ann.id.isBlank() || ann.title.isBlank()) return null
        if (ann.dismissible && snapshot.dismissedAnnouncementId == ann.id) return null
        return ann
    }

    fun activeDailyHighlight(): OtaDailyHighlight? {
        val manifest = _state.value.manifest ?: return null
        if (!manifest.featureFlags.showDailyHighlight) return null
        return manifest.dailyHighlight?.takeIf { it.enabled && it.text.isNotBlank() }
    }

    fun extraShortAzkar(): List<OtaShortZikr> {
        return _state.value.manifest?.extraShortAzkar ?: emptyList()
    }

    fun resolveActiveOccasion(hijriDate: HijriDate): OtaOccasion? {
        val manifest = _state.value.manifest ?: return null
        if (!manifest.featureFlags.enableRemoteOccasions) return null
        return manifest.occasions.firstOrNull { occ ->
            occ.hijriMonth == hijriDate.month && hijriDate.day in occ.startDay..occ.endDay
        }
    }

    fun remoteWallpapers(): List<OtaWallpaper> {
        val manifest = _state.value.manifest ?: return emptyList()
        if (!manifest.featureFlags.enableRemoteWallpapers) return emptyList()
        return manifest.remoteWallpapers
    }

    fun cachedAppUpdateMeta(): OtaAppUpdateMeta? = _state.value.manifest?.appUpdate

    private fun fetchManifestJson(): String? {
        val request = Request.Builder()
            .url(MANIFEST_URL)
            .header("Accept", "application/json")
            .header("User-Agent", "ZadAlMuslimAndroid/${BuildConfig.VERSION_NAME}")
            .header("Cache-Control", "no-cache")
            .get()
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val body = response.body ?: return@use null
            val contentLength = body.contentLength()
            if (contentLength > OtaValidator.MAX_PAYLOAD_BYTES) return@use null

            val buffer = ByteArrayOutputStream()
            val chunk = ByteArray(8 * 1024)
            body.byteStream().use { input ->
                var total = 0
                while (true) {
                    val read = input.read(chunk)
                    if (read == -1) break
                    total += read
                    if (total > OtaValidator.MAX_PAYLOAD_BYTES) return@use null
                    buffer.write(chunk, 0, read)
                }
            }
            buffer.toString(Charsets.UTF_8.name())
        }
    }

    private fun cacheDir(context: Context): File = File(context.filesDir, OTA_DIR_NAME).apply {
        if (!exists()) mkdirs()
    }

    private fun cacheFile(context: Context): File = File(cacheDir(context), CACHE_FILE_NAME)

    private fun readCachedManifest(context: Context): OtaManifest? {
        val file = cacheFile(context)
        if (!file.exists() || file.length() <= 0L || file.length() > OtaValidator.MAX_PAYLOAD_BYTES) {
            return null
        }
        return runCatching {
            val text = file.readText(Charsets.UTF_8)
            val parsed = manifestAdapter.fromJson(text) ?: return@runCatching null
            when (val result = OtaValidator.validate(parsed, BuildConfig.VERSION_CODE)) {
                is OtaValidationResult.Valid -> result.sanitized
                is OtaValidationResult.Invalid -> null
            }
        }.getOrNull()
    }

    private fun writeCachedManifestAtomically(context: Context, jsonText: String) {
        val dir = cacheDir(context)
        val target = File(dir, CACHE_FILE_NAME)
        val temp = File(dir, "$CACHE_FILE_NAME.tmp")
        temp.writeText(jsonText, Charsets.UTF_8)
        if (!temp.renameTo(target)) {
            target.writeText(jsonText, Charsets.UTF_8)
            runCatching { temp.delete() }
        }
    }
}
