package com.opendoc.scanner.feature.pdftools

import org.junit.Assert.assertEquals
import org.junit.Test

class PdfPageRangeParserTest {

    @Test
    fun parsesRangesSinglePagesAndDeduplicates() {
        assertEquals(listOf(1, 2, 3, 5), parsePageRanges("1-3, 5, 2"))
        assertEquals(listOf(4, 7, 8), parsePageRanges("4, 7-8"))
        assertEquals(emptyList<Int>(), parsePageRanges("0, -2, abc"))
    }
}
