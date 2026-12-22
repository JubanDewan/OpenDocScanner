package com.opendoc.scanner.core.office

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipFile

class OfficeExportEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val engine = OfficeExportEngine()

    @Test
    fun exportDocxProducesValidOoxmlArchiveWithoutWatermark() = runTest {
        val img = File(tempFolder.root, "sample.jpg").apply { writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())) }
        val out = File(tempFolder.root, "report.docx")

        engine.exportToDocx(
            documentTitle = "Q4 Audit & Notes",
            pages = listOf(OfficePageInput("Page 1", "Line 1 <clean> & verified\nLine 2", img, 1000, 1400)),
            embedImages = true,
            outputFile = out
        )

        assertTrue(out.exists() && out.length() > 100)
        ZipFile(out).use { zip ->
            val names = zip.entries().toList().map { it.name }.toSet()
            assertTrue("[Content_Types].xml" in names)
            assertTrue("_rels/.rels" in names)
            assertTrue("word/document.xml" in names)
            assertTrue("word/media/image1.jpg" in names)

            val docXml = zip.getInputStream(zip.getEntry("word/document.xml")).bufferedReader().readText()
            assertTrue(docXml.contains("Q4 Audit &amp; Notes"))
            assertTrue(docXml.contains("Line 1 &lt;clean&gt; &amp; verified"))
            assertFalse(docXml.contains("CamScanner", ignoreCase = true))
        }
    }

    @Test
    fun exportXlsxHandlesStringsNumbersAndWideColumns() = runTest {
        val out = File(tempFolder.root, "table.xlsx")
        val wideHeader = (1..28).map { "Col$it" }
        val rows = listOf(
            wideHeader,
            listOf("Coffee Beans", "45000", "00123")
        )

        engine.exportToXlsx("Expenses", rows, out)

        assertTrue(out.exists())
        ZipFile(out).use { zip ->
            val sheetXml = zip.getInputStream(zip.getEntry("xl/worksheets/sheet1.xml")).bufferedReader().readText()
            assertTrue(sheetXml.contains("""r="AB1""""))
            assertTrue(sheetXml.contains("<v>45000.0</v>"))
            // Leading-zero codes stay inline strings so IDs/ZIP codes are never truncated.
            assertTrue(sheetXml.contains("<t>00123</t>"))
        }
    }

    @Test
    fun exportPptxGeneratesWidescreenSlides() = runTest {
        val out = File(tempFolder.root, "deck.pptx")
        engine.exportToPptx(
            title = "Architecture Review",
            pages = listOf(
                OfficePageInput("Slide 1", "Key takeaway one"),
                OfficePageInput("Slide 2", "Key takeaway two")
            ),
            outputFile = out
        )

        ZipFile(out).use { zip ->
            val names = zip.entries().toList().map { it.name }.toSet()
            assertTrue("ppt/presentation.xml" in names)
            assertTrue("ppt/slides/slide1.xml" in names)
            assertTrue("ppt/slides/slide2.xml" in names)
        }
    }

    @Test
    fun exportCsvAndMarkdownEscapeProperly() = runTest {
        val csv = File(tempFolder.root, "items.csv")
        engine.exportToCsv(listOf(listOf("Item, \"Quoted\"", "100")), csv)
        assertTrue(csv.readText().contains("\"Item, \"\"Quoted\"\"\",100"))

        val md = File(tempFolder.root, "notes.md")
        engine.exportToText("Meeting Notes", listOf("Action item A"), asMarkdown = true, md)
        val mdText = md.readText()
        assertTrue(mdText.startsWith("# Meeting Notes"))
        assertTrue(mdText.contains("## Page 1"))
    }
}
