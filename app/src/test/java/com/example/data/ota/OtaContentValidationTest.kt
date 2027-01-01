package com.example.data.ota

import com.example.data.HijriDate
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OtaContentValidationTest {

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val adapter = moshi.adapter(OtaManifest::class.java)

    @Test
    fun validatesManifestAndSanitizesUnsafeUrls() {
        val raw = OtaManifest(
            schemaVersion = 1,
            contentVersion = 2,
            minAppVersionCode = 14,
            announcement = OtaAnnouncement(
                id = "ramadan_notice",
                enabled = true,
                title = "تهنئة بشهر رمضان",
                body = "مبارك عليكم الشهر",
                ctaLabel = "القناة",
                ctaUrl = "javascript:alert(1)"
            ),
            extraShortAzkar = listOf(
                OtaShortZikr("ذكر", "سبحان الله العظيم"),
                OtaShortZikr("فارغ", "   ")
            ),
            occasions = listOf(
                OtaOccasion(
                    id = "ramadan_ext",
                    hijriMonth = 9,
                    startDay = 1,
                    endDay = 10,
                    title = "بداية رمضان",
                    imageUrl = "https://example.com/malicious.apk"
                ),
                OtaOccasion(
                    id = "invalid_month",
                    hijriMonth = 13,
                    title = "غير صالح"
                )
            ),
            remoteWallpapers = listOf(
                OtaWallpaper(id = "ok", title = "مسجد", imageUrl = "https://example.com/mosque.jpg"),
                OtaWallpaper(id = "bad_scheme", title = "خطر", imageUrl = "http://example.com/mosque.jpg"),
                OtaWallpaper(id = "bad_ext", title = "تنفيذي", imageUrl = "https://example.com/patch.dex")
            ),
            appUpdate = OtaAppUpdateMeta(
                latestVersion = "2.4",
                downloadUrl = "https://evil.example.com/app.apk",
                releaseUrl = "https://github.com/MohammedAlhazmiai/remoazkar/releases/latest"
            )
        )

        val result = OtaValidator.validate(raw, appVersionCode = 14)
        assertTrue(result is OtaValidationResult.Valid)
        val valid = (result as OtaValidationResult.Valid).sanitized

        assertEquals("", valid.announcement?.ctaUrl)
        assertEquals(1, valid.extraShortAzkar.size)
        assertEquals(1, valid.occasions.size)
        assertEquals("", valid.occasions.first().imageUrl)
        assertEquals(1, valid.remoteWallpapers.size)
        assertEquals("ok", valid.remoteWallpapers.first().id)
        assertNotNull(valid.appUpdate)
        assertEquals("", valid.appUpdate?.downloadUrl)
        assertEquals(
            "https://github.com/MohammedAlhazmiai/remoazkar/releases/latest",
            valid.appUpdate?.releaseUrl
        )
    }

    @Test
    fun rejectsUnsupportedSchemaOrNewerMinAppVersion() {
        val wrongSchema = OtaManifest(schemaVersion = 99, contentVersion = 2, minAppVersionCode = 14)
        assertTrue(OtaValidator.validate(wrongSchema, appVersionCode = 14) is OtaValidationResult.Invalid)

        val newerAppRequired = OtaManifest(schemaVersion = 1, contentVersion = 2, minAppVersionCode = 99)
        assertTrue(OtaValidator.validate(newerAppRequired, appVersionCode = 14) is OtaValidationResult.Invalid)
    }

    @Test
    fun parsesJsonManifestCorrectly() {
        val json = """
            {
              "schemaVersion": 1,
              "contentVersion": 3,
              "minAppVersionCode": 14,
              "extraShortAzkar": [
                { "title": "استغفار", "text": "أستغفر الله العظيم" }
              ],
              "occasions": [
                { "id": "eid", "hijriMonth": 10, "startDay": 1, "endDay": 3, "title": "عيد الفطر" }
              ]
            }
        """.trimIndent()

        val parsed = adapter.fromJson(json)
        assertNotNull(parsed)
        val result = OtaValidator.validate(parsed!!, appVersionCode = 14)
        assertTrue(result is OtaValidationResult.Valid)
        val sanitized = (result as OtaValidationResult.Valid).sanitized
        assertEquals(3, sanitized.contentVersion)
        assertEquals(1, sanitized.extraShortAzkar.size)
        assertEquals(1, sanitized.occasions.size)

        val match = sanitized.occasions.firstOrNull {
            val today = HijriDate(1448, 10, 2)
            it.hijriMonth == today.month && today.day in it.startDay..it.endDay
        }
        assertNotNull(match)

        val noMatch = sanitized.occasions.firstOrNull {
            val today = HijriDate(1448, 10, 5)
            it.hijriMonth == today.month && today.day in it.startDay..it.endDay
        }
        assertNull(noMatch)
    }
}
