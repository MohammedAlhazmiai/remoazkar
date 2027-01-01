package com.example.data.ota

import com.squareup.moshi.JsonClass
import java.net.URI

/**
 * نموذج البيانات الموحّد للتحديثات الهوائية للمحتوى والإعدادات (OTA Content & Config).
 *
 * ملاحظة التوافق مع سياسات أندرويد و Google Play:
 * يدعم هذا النموذج تحديث البيانات والإعدادات والروابط والصور عبر HTTPS فقط،
 * ولا يحمّل أو ينفّذ أي ملفات برمجية (.dex / .jar / .so / .apk).
 */
@JsonClass(generateAdapter = true)
data class OtaManifest(
    val schemaVersion: Int = OtaValidator.SUPPORTED_SCHEMA_VERSION,
    val contentVersion: Int = 1,
    val minAppVersionCode: Int = 1,
    val updatedAt: String = "",
    val featureFlags: OtaFeatureFlags = OtaFeatureFlags(),
    val announcement: OtaAnnouncement? = null,
    val dailyHighlight: OtaDailyHighlight? = null,
    val extraShortAzkar: List<OtaShortZikr> = emptyList(),
    val occasions: List<OtaOccasion> = emptyList(),
    val remoteWallpapers: List<OtaWallpaper> = emptyList(),
    val appUpdate: OtaAppUpdateMeta? = null
)

@JsonClass(generateAdapter = true)
data class OtaFeatureFlags(
    val showAnnouncementBanner: Boolean = true,
    val showDailyHighlight: Boolean = true,
    val enableRemoteOccasions: Boolean = true,
    val enableRemoteWallpapers: Boolean = true
)

@JsonClass(generateAdapter = true)
data class OtaAnnouncement(
    val id: String = "",
    val enabled: Boolean = false,
    val title: String = "",
    val body: String = "",
    val ctaLabel: String = "",
    val ctaUrl: String = "",
    val dismissible: Boolean = true
)

@JsonClass(generateAdapter = true)
data class OtaDailyHighlight(
    val enabled: Boolean = false,
    val text: String = "",
    val source: String = ""
)

@JsonClass(generateAdapter = true)
data class OtaShortZikr(
    val title: String = "",
    val text: String = ""
)

@JsonClass(generateAdapter = true)
data class OtaOccasion(
    val id: String = "",
    val hijriMonth: Int = 0,
    val startDay: Int = 1,
    val endDay: Int = 30,
    val title: String = "",
    val subtitle: String = "",
    val imageUrl: String = ""
)

@JsonClass(generateAdapter = true)
data class OtaWallpaper(
    val id: String = "",
    val title: String = "",
    val imageUrl: String = ""
)

@JsonClass(generateAdapter = true)
data class OtaAppUpdateMeta(
    val latestVersion: String = "",
    val downloadUrl: String = "",
    val releaseUrl: String = "",
    val releaseNotes: String = ""
)

/** نتيجة التحقق من سلامة ملف التحديث الهوائي. */
sealed class OtaValidationResult {
    data class Valid(val sanitized: OtaManifest) : OtaValidationResult()
    data class Invalid(val reason: String) : OtaValidationResult()
}

object OtaValidator {
    const val SUPPORTED_SCHEMA_VERSION = 1
    const val MAX_PAYLOAD_BYTES = 512 * 1024 // 512 KB

    private const val MAX_TITLE_CHARS = 120
    private const val MAX_BODY_CHARS = 1_000
    private const val MAX_URL_CHARS = 500
    private const val MAX_EXTRA_AZKAR = 200
    private const val MAX_OCCASIONS = 32
    private const val MAX_WALLPAPERS = 40

    private val BLOCKED_MEDIA_EXTENSIONS = listOf(
        ".apk", ".aab", ".dex", ".jar", ".so", ".zip", ".sh", ".bat", ".exe", ".js"
    )

    private val ALLOWED_UPDATE_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "raw.githubusercontent.com"
    )

    fun validate(raw: OtaManifest, appVersionCode: Int): OtaValidationResult {
        if (raw.schemaVersion != SUPPORTED_SCHEMA_VERSION) {
            return OtaValidationResult.Invalid("إصدار بنية الملف غير مدعوم (${raw.schemaVersion}).")
        }
        if (raw.contentVersion < 1) {
            return OtaValidationResult.Invalid("رقم إصدار المحتوى غير صالح.")
        }
        if (raw.minAppVersionCode > appVersionCode) {
            return OtaValidationResult.Invalid("يتطلب هذا المحتوى إصدارًا أحدث من التطبيق.")
        }

        val sanitizedAnnouncement = raw.announcement?.let { ann ->
            val safeCtaUrl = sanitizeHttpsUrl(ann.ctaUrl, allowBlank = true, rejectExecutables = true)
            if (ann.enabled && ann.id.isNotBlank() && ann.title.isNotBlank()) {
                ann.copy(
                    id = ann.id.trim().take(64),
                    title = ann.title.trim().take(MAX_TITLE_CHARS),
                    body = ann.body.trim().take(MAX_BODY_CHARS),
                    ctaLabel = ann.ctaLabel.trim().take(48),
                    ctaUrl = safeCtaUrl
                )
            } else {
                null
            }
        }

        val sanitizedHighlight = raw.dailyHighlight?.let { hl ->
            if (hl.enabled && hl.text.isNotBlank()) {
                hl.copy(
                    text = hl.text.trim().take(MAX_BODY_CHARS),
                    source = hl.source.trim().take(MAX_TITLE_CHARS)
                )
            } else {
                null
            }
        }

        val sanitizedAzkar = raw.extraShortAzkar
            .take(MAX_EXTRA_AZKAR)
            .mapNotNull { item ->
                val text = item.text.trim().take(300)
                if (text.isBlank()) null
                else OtaShortZikr(
                    title = item.title.trim().ifBlank { "ذكر" }.take(MAX_TITLE_CHARS),
                    text = text
                )
            }

        val sanitizedOccasions = raw.occasions
            .take(MAX_OCCASIONS)
            .mapNotNull { occ ->
                if (occ.hijriMonth !in 1..12 || occ.title.isBlank()) {
                    null
                } else {
                    val start = occ.startDay.coerceIn(1, 30)
                    val end = occ.endDay.coerceIn(start, 30)
                    occ.copy(
                        id = occ.id.trim().ifBlank { "occ_${occ.hijriMonth}_$start" }.take(64),
                        startDay = start,
                        endDay = end,
                        title = occ.title.trim().take(MAX_TITLE_CHARS),
                        subtitle = occ.subtitle.trim().take(300),
                        imageUrl = sanitizeImageUrl(occ.imageUrl)
                    )
                }
            }

        val sanitizedWallpapers = raw.remoteWallpapers
            .take(MAX_WALLPAPERS)
            .mapNotNull { wp ->
                val safeUrl = sanitizeImageUrl(wp.imageUrl)
                if (wp.title.isBlank() || safeUrl.isBlank()) null
                else wp.copy(
                    id = wp.id.trim().ifBlank { wp.title.hashCode().toString() }.take(64),
                    title = wp.title.trim().take(MAX_TITLE_CHARS),
                    imageUrl = safeUrl
                )
            }

        val sanitizedAppUpdate = raw.appUpdate?.let { upd ->
            val version = upd.latestVersion.trim().removePrefix("v").take(32)
            val safeDownload = sanitizeAllowedHostHttpsUrl(upd.downloadUrl, ALLOWED_UPDATE_HOSTS)
            val safeRelease = sanitizeAllowedHostHttpsUrl(upd.releaseUrl, ALLOWED_UPDATE_HOSTS)
            if (version.matches(Regex("\\d+(?:\\.\\d+)*")) && (safeDownload.isNotBlank() || safeRelease.isNotBlank())) {
                upd.copy(
                    latestVersion = version,
                    downloadUrl = safeDownload,
                    releaseUrl = safeRelease,
                    releaseNotes = upd.releaseNotes.trim().take(2_000)
                )
            } else {
                null
            }
        }

        return OtaValidationResult.Valid(
            OtaManifest(
                schemaVersion = raw.schemaVersion,
                contentVersion = raw.contentVersion,
                minAppVersionCode = raw.minAppVersionCode.coerceAtLeast(1),
                updatedAt = raw.updatedAt.trim().take(64),
                featureFlags = raw.featureFlags,
                announcement = sanitizedAnnouncement,
                dailyHighlight = sanitizedHighlight,
                extraShortAzkar = sanitizedAzkar,
                occasions = sanitizedOccasions,
                remoteWallpapers = sanitizedWallpapers,
                appUpdate = sanitizedAppUpdate
            )
        )
    }

    fun sanitizeHttpsUrl(
        url: String,
        allowBlank: Boolean = true,
        rejectExecutables: Boolean = true
    ): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.length > MAX_URL_CHARS) return ""
        return runCatching {
            val uri = URI(trimmed)
            if (!"https".equals(uri.scheme, ignoreCase = true)) return ""
            if (uri.host.isNullOrBlank()) return ""
            if (rejectExecutables) {
                val pathLower = uri.path.orEmpty().lowercase()
                if (BLOCKED_MEDIA_EXTENSIONS.any { pathLower.endsWith(it) }) return ""
            }
            trimmed
        }.getOrDefault(if (allowBlank) "" else "")
    }

    fun sanitizeImageUrl(url: String): String {
        val safe = sanitizeHttpsUrl(url, allowBlank = true, rejectExecutables = true)
        if (safe.isEmpty()) return ""
        return safe
    }

    fun sanitizeAllowedHostHttpsUrl(url: String, allowedHosts: Set<String>): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_URL_CHARS) return ""
        return runCatching {
            val uri = URI(trimmed)
            if (!"https".equals(uri.scheme, ignoreCase = true)) return ""
            val host = uri.host?.lowercase() ?: return ""
            if (host !in allowedHosts) return ""
            trimmed
        }.getOrDefault("")
    }
}
