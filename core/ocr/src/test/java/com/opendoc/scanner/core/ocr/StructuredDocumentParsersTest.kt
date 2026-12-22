package com.opendoc.scanner.core.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StructuredDocumentParsersTest {

    @Test
    fun parseReceiptExtractsMerchantDateItemsAndTotal() {
        val sample = """
            KOPI NUSANTARA ROASTERY
            Date: 2026-12-20
            Espresso Single    25.000
            Oat Latte          38.000
            Grand Total        63.000
        """.trimIndent()

        val parsed = StructuredDocumentParsers.parseReceipt(sample)
        assertEquals("KOPI NUSANTARA ROASTERY", parsed.merchant)
        assertEquals("2026-12-20", parsed.date)
        assertEquals("63.000", parsed.total)
        assertEquals(2, parsed.items.size)
        assertEquals("Espresso Single", parsed.items[0].description)
        assertTrue(parsed.toTableRows().size >= 5)
    }

    @Test
    fun normalizeFormulaConvertsUnicodeAndFractionsToLatex() {
        val latex = StructuredDocumentParsers.normalizeFormulaToLatex("x² + sqrt(a) = π × 3/4")
        assertTrue(latex.contains("^2"))
        assertTrue(latex.contains("\\sqrt{a}"))
        assertTrue(latex.contains("\\pi"))
        assertTrue(latex.contains("\\times"))
        assertTrue(latex.contains("\\frac{3}{4}"))
    }

    @Test
    fun offlineTranslatorHandlesEnIdAndCustomGlossary() {
        val out = StructuredDocumentParsers.translateOffline(
            sourceText = "Invoice approved for customer payment",
            direction = TranslationDirection.EN_TO_ID
        )
        assertTrue(out.contains("Faktur"))
        assertTrue(out.contains("disetujui"))
        assertTrue(out.contains("pembayaran"))

        val custom = StructuredDocumentParsers.parseCustomGlossaryTsv("widget\tkomponen\n")
        val outCustom = StructuredDocumentParsers.translateOffline(
            sourceText = "Widget report",
            direction = TranslationDirection.EN_TO_ID,
            customGlossary = custom
        )
        assertEquals("Komponen laporan", outCustom)
    }
}
