package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppVersionComparisonTest {
    @Test
    fun comparesNumericComponentsRatherThanText() {
        assertEquals(1, compareDottedVersions("1.10", "1.9"))
        assertEquals(-1, compareDottedVersions("1.6", "1.7"))
        assertEquals(0, compareDottedVersions("1.6.0", "v1.6"))
    }

    @Test
    fun rejectsMalformedVersions() {
        assertNull(compareDottedVersions("release-latest", "1.6"))
        assertNull(compareDottedVersions("1.7", "1.x"))
    }

    @Test
    fun parsesVersionFromGradleAndBuildsDirectApkUrl() {
        val sampleGradle = """
            defaultConfig {
              applicationId = "com.aistudio.zadulmuslim.kxmpzq"
              versionCode = 13
              versionName = "2.2"
            }
        """.trimIndent()
        val parsed = extractVersionFromGradle(sampleGradle)
        assertEquals("2.2" to 13, parsed)
        assertEquals(
            "https://github.com/MohammedAlhazmiai/remoazkar/releases/download/v2.2/zad-almuslim-v2.2.apk",
            AppUpdateChecker.buildDirectApkUrl("v2.2")
        )
    }
}
