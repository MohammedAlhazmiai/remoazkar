package com.example.data

import android.content.Context
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * يتحقق تلقائيًا عبر الإنترنت من إصدارات التطبيق المنشورة على GitHub
 * ويوفّر رابط التحميل المباشر الخارجي لملف الـ APK بدون الحاجة لتسجيل الدخول في GitHub.
 */
class AppUpdateChecker(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun shouldAutomaticallyCheck(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val lastCheck = preferences.getLong(KEY_LAST_CHECK, 0L)
        return lastCheck == 0L || nowMillis - lastCheck >= AUTOMATIC_CHECK_INTERVAL_MILLIS
    }

    fun wasAutomaticallyPromptedFor(version: String): Boolean =
        preferences.getString(KEY_LAST_PROMPTED_VERSION, null) == version

    fun markAutomaticallyPrompted(version: String) {
        preferences.edit().putString(KEY_LAST_PROMPTED_VERSION, version).apply()
    }

    fun wasSystemNotifiedFor(version: String): Boolean =
        preferences.getString(KEY_LAST_NOTIFIED_VERSION, null) == version

    fun markSystemNotified(version: String) {
        preferences.edit().putString(KEY_LAST_NOTIFIED_VERSION, version).apply()
    }

    suspend fun check(force: Boolean = false): UpdateCheckResult = withContext(Dispatchers.IO) {
        if (!force && !shouldAutomaticallyCheck()) return@withContext UpdateCheckResult.Skipped

        try {
            // 1) الفحص الأساسي عبر GitHub Releases API للحصول على بيانات الإصدار والملف المباشر
            val apiUpdate = fetchFromLatestReleaseApi()
            if (apiUpdate is UpdateCheckResult.Available) {
                return@withContext apiUpdate
            }

            // 2) خطة احتياطية عبر توجيه صفحة /releases/latest (بدون حد طلبات GitHub API)
            val redirectUpdate = fetchFromLatestReleaseRedirect()
            if (redirectUpdate is UpdateCheckResult.Available) {
                return@withContext redirectUpdate
            }

            // 3) فحص الفرع الرئيسي main في المستودع لمعرفة إن رُفع إصدار أحدث
            val repoUpdate = fetchFromMainBranchGradle(
                fallbackDirectApk = (apiUpdate as? UpdateCheckResult.Available)?.update?.downloadUrl
            )
            if (repoUpdate != null) {
                return@withContext UpdateCheckResult.Available(repoUpdate)
            }

            // 4) خطة احتياطية من ملف التحديث الهوائي الموثّق (ota/remote_content.json)
            val otaUpdate = readFromOtaManifest()
            if (otaUpdate != null) {
                return@withContext UpdateCheckResult.Available(otaUpdate)
            }

            apiUpdate
        } catch (_: Exception) {
            UpdateCheckResult.Failed
        } finally {
            preferences.edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
        }
    }

    private fun readFromOtaManifest(): AppUpdateInfo? {
        val meta = com.example.data.ota.OtaContentManager.cachedAppUpdateMeta() ?: return null
        val comparison = compareDottedVersions(meta.latestVersion, BuildConfig.VERSION_NAME)
            ?: return null
        if (comparison <= 0) return null
        val download = meta.downloadUrl.ifBlank { buildDirectApkUrl(meta.latestVersion) }
        val release = meta.releaseUrl.ifBlank { RELEASES_LATEST_URL }
        return AppUpdateInfo(
            version = meta.latestVersion,
            currentVersion = BuildConfig.VERSION_NAME,
            releaseNotes = meta.releaseNotes,
            downloadUrl = download,
            releaseUrl = release
        )
    }

    private fun fetchFromLatestReleaseApi(): UpdateCheckResult {
        val request = Request.Builder()
            .url(LATEST_RELEASE_API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "ZadAlMuslimAndroid/${BuildConfig.VERSION_NAME}")
            .header("Cache-Control", "no-cache")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (response.code == 404) return UpdateCheckResult.NoPublishedRelease
            if (!response.isSuccessful) return UpdateCheckResult.Failed

            val json = response.body?.string()?.let(::JSONObject)
                ?: return UpdateCheckResult.Failed
            val version = json.optString("tag_name")
                .removePrefix("v")
                .takeIf(String::isNotBlank)
                ?: return UpdateCheckResult.Failed

            val comparison = compareDottedVersions(version, BuildConfig.VERSION_NAME)
                ?: return UpdateCheckResult.Failed
            if (comparison <= 0) return UpdateCheckResult.UpToDate

            val apkUrl = findApkDownloadUrl(json)
                ?: buildDirectApkUrl(version)
            return UpdateCheckResult.Available(
                AppUpdateInfo(
                    version = version,
                    currentVersion = BuildConfig.VERSION_NAME,
                    releaseNotes = json.optString("body").trim().take(MAX_RELEASE_NOTES_CHARS),
                    downloadUrl = apkUrl,
                    releaseUrl = json.optString("html_url").ifBlank { RELEASES_PAGE_URL }
                )
            )
        }
    }

    private fun fetchFromLatestReleaseRedirect(): UpdateCheckResult {
        val request = Request.Builder()
            .url(LATEST_RELEASE_HTML_URL)
            .header("User-Agent", "ZadAlMuslimAndroid/${BuildConfig.VERSION_NAME}")
            .header("Cache-Control", "no-cache")
            .get()
            .build()

        return runCatching {
            client.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                val tagMatch = Regex("/releases/tag/v?([0-9]+(?:\\.[0-9]+)*)").find(finalUrl)
                    ?: return@use UpdateCheckResult.Failed
                val version = tagMatch.groupValues[1]
                val comparison = compareDottedVersions(version, BuildConfig.VERSION_NAME)
                    ?: return@use UpdateCheckResult.Failed
                if (comparison <= 0) return@use UpdateCheckResult.UpToDate

                val directUrl = buildDirectApkUrl(version)
                val resolvedDownload = if (verifyAssetExists(directUrl)) directUrl else finalUrl
                UpdateCheckResult.Available(
                    AppUpdateInfo(
                        version = version,
                        currentVersion = BuildConfig.VERSION_NAME,
                        releaseNotes = "",
                        downloadUrl = resolvedDownload,
                        releaseUrl = finalUrl
                    )
                )
            }
        }.getOrDefault(UpdateCheckResult.Failed)
    }

    private fun fetchFromMainBranchGradle(fallbackDirectApk: String?): AppUpdateInfo? {
        val request = Request.Builder()
            .url(RAW_GRADLE_URL)
            .header("User-Agent", "ZadAlMuslimAndroid/${BuildConfig.VERSION_NAME}")
            .header("Cache-Control", "no-cache")
            .get()
            .build()

        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val text = response.body?.string() ?: return@use null
                val parsed = extractVersionFromGradle(text) ?: return@use null
                val remoteVersionName = parsed.first
                val remoteVersionCode = parsed.second
                val nameCompare = compareDottedVersions(remoteVersionName, BuildConfig.VERSION_NAME) ?: 0
                val isNewer = nameCompare > 0 || (remoteVersionCode != null && remoteVersionCode > BuildConfig.VERSION_CODE)
                if (!isNewer) return@use null

                val expectedDirectUrl = buildDirectApkUrl(remoteVersionName)
                val downloadUrl = when {
                    verifyAssetExists(expectedDirectUrl) -> expectedDirectUrl
                    !fallbackDirectApk.isNullOrBlank() -> fallbackDirectApk
                    else -> RELEASES_LATEST_URL
                }
                AppUpdateInfo(
                    version = remoteVersionName,
                    currentVersion = BuildConfig.VERSION_NAME,
                    releaseNotes = "تحديث جديد منشور على مستودع التطبيق ($remoteVersionName).",
                    downloadUrl = downloadUrl,
                    releaseUrl = RELEASES_PAGE_URL
                )
            }
        }.getOrNull()
    }

    private fun verifyAssetExists(url: String): Boolean {
        val headClient = client.newBuilder().followRedirects(false).build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "ZadAlMuslimAndroid/${BuildConfig.VERSION_NAME}")
            .head()
            .build()
        return runCatching {
            headClient.newCall(request).execute().use { resp ->
                resp.code in listOf(200, 206, 301, 302, 303, 307, 308)
            }
        }.getOrDefault(false)
    }

    private fun findApkDownloadUrl(release: JSONObject): String? {
        val assets = release.optJSONArray("assets") ?: return null
        val apkAssets = (0 until assets.length()).mapNotNull { index ->
            assets.optJSONObject(index)?.let { asset ->
                val name = asset.optString("name")
                val url = asset.optString("browser_download_url")
                if (name.endsWith(".apk", ignoreCase = true) && url.startsWith("https://")) {
                    name to url
                } else {
                    null
                }
            }
        }
        return apkAssets.firstOrNull { it.first.startsWith("zad-almuslim-", ignoreCase = true) }?.second
            ?: apkAssets.firstOrNull()?.second
    }

    companion object {
        private const val PREFERENCES_NAME = "github_app_updates"
        private const val KEY_LAST_CHECK = "last_check_millis"
        private const val KEY_LAST_PROMPTED_VERSION = "last_prompted_version"
        private const val KEY_LAST_NOTIFIED_VERSION = "last_notified_version"
        // فحص تلقائي خفيف كل دقيقة عند التشغيل أو الرجوع للتطبيق
        private const val AUTOMATIC_CHECK_INTERVAL_MILLIS = 60L * 1000L
        private const val MAX_RELEASE_NOTES_CHARS = 4_000
        private const val LATEST_RELEASE_API_URL =
            "https://api.github.com/repos/MohammedAlhazmiai/remoazkar/releases/latest"
        private const val LATEST_RELEASE_HTML_URL =
            "https://github.com/MohammedAlhazmiai/remoazkar/releases/latest"
        private const val RAW_GRADLE_URL =
            "https://raw.githubusercontent.com/MohammedAlhazmiai/remoazkar/main/app/build.gradle.kts"
        const val RELEASES_PAGE_URL =
            "https://github.com/MohammedAlhazmiai/remoazkar/releases"
        const val RELEASES_LATEST_URL =
            "https://github.com/MohammedAlhazmiai/remoazkar/releases/latest"

        fun buildDirectApkUrl(version: String): String {
            val clean = version.trim().removePrefix("v")
            return "https://github.com/MohammedAlhazmiai/remoazkar/releases/download/v$clean/zad-almuslim-v$clean.apk"
        }
    }
}

data class AppUpdateInfo(
    val version: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val releaseUrl: String,
    val currentVersion: String = BuildConfig.VERSION_NAME
)

sealed class UpdateCheckResult {
    data class Available(val update: AppUpdateInfo) : UpdateCheckResult()
    object UpToDate : UpdateCheckResult()
    object NoPublishedRelease : UpdateCheckResult()
    object Skipped : UpdateCheckResult()
    object Failed : UpdateCheckResult()
}

/** يستخرج versionName و versionCode من ملف build.gradle.kts في المستودع. */
internal fun extractVersionFromGradle(gradleText: String): Pair<String, Int?>? {
    val nameMatch = Regex("""versionName\s*=\s*"([0-9]+(?:\.[0-9]+)*)"""").find(gradleText)
        ?: return null
    val codeMatch = Regex("""versionCode\s*=\s*([0-9]+)""").find(gradleText)
    return nameMatch.groupValues[1] to codeMatch?.groupValues?.get(1)?.toIntOrNull()
}

/** Returns null for malformed version names; missing numeric components compare as zero. */
internal fun compareDottedVersions(first: String, second: String): Int? {
    fun parts(value: String): List<Long>? {
        val normalized = value.trim().removePrefix("v")
        if (!normalized.matches(Regex("\\d+(?:\\.\\d+)*"))) return null
        return normalized.split('.').map { it.toLongOrNull() ?: return null }
    }

    val left = parts(first) ?: return null
    val right = parts(second) ?: return null
    for (index in 0 until maxOf(left.size, right.size)) {
        val comparison = (left.getOrElse(index) { 0L }).compareTo(right.getOrElse(index) { 0L })
        if (comparison != 0) return comparison
    }
    return 0
}
