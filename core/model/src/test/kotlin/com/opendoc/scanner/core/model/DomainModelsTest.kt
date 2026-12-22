package com.opendoc.scanner.core.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainModelsTest {

    @Test
    fun allElevenEnhancementFiltersPresent() {
        assertEquals(11, FilterType.entries.size)
        val names = FilterType.entries.map { it.name }.toSet()
        assertTrue("UHD_PRO" in names)
        assertTrue("NO_SHADOW" in names)
        assertTrue("NO_HANDWRITING" in names)
        assertTrue("ERASE_MARKS" in names)
        assertTrue("BW" in names)
    }

    @Test
    fun allSixteenCaptureModesPresent() {
        assertEquals(16, CaptureMode.entries.size)
    }

    @Test
    fun quadPointsClampAndRoundTrip() {
        val raw = floatArrayOf(-0.2f, 0.1f, 1.4f, 0.05f, 0.95f, 1.2f, 0.02f, 0.9f)
        val q = QuadPoints.fromFloatArray(raw)
        assertEquals(0f, q.topLeft.x, 1e-5f)
        assertEquals(1f, q.topRight.x, 1e-5f)
        assertEquals(1f, q.bottomRight.y, 1e-5f)
        assertEquals(8, q.toFloatArray().size)
    }

    @Test
    fun idPhotoPresetCalculatesExact300DpiPixels() {
        val passport = IdPhotoPreset.STANDARD_PRESETS.first { it.id == "passport_intl" }
        // 35mm x 45mm at 300 DPI = 413 x 531 px
        assertEquals(413, passport.widthPx)
        assertEquals(531, passport.heightPx)
    }

    @Test
    fun pdfExportConfigDefaultsHaveZeroWatermarkAndFullQuality() {
        val cfg = PdfExportConfig()
        assertFalse(cfg.userWatermark.enabled)
        assertEquals("", cfg.userWatermark.text)
        assertEquals(CompressionPreset.ORIGINAL, cfg.compression)
        assertTrue(cfg.embedSearchableOcr)

        val encoded = Json.encodeToString(cfg)
        val decoded = Json.decodeFromString<PdfExportConfig>(encoded)
        assertEquals(cfg, decoded)
    }
}
