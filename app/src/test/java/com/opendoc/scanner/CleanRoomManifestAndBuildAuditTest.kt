package com.opendoc.scanner

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CleanRoomManifestAndBuildAuditTest {

    @Test
    fun manifestContainsZeroAdBillingOrTelemetryPermissions() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val forbidden = listOf(
            "BILLING",
            "AD_ID",
            "ADSERVICES",
            "appsflyer",
            "admob",
            "pangle",
            "mbridge",
            "intsig",
            "camscanner"
        )
        forbidden.forEach { token ->
            assertFalse("Forbidden token '$token' found in AndroidManifest.xml", manifest.contains(token, ignoreCase = true))
        }
        assertTrue(manifest.contains("android.permission.CAMERA"))
        assertTrue(manifest.contains("android.permission.USE_BIOMETRIC"))
    }
}
