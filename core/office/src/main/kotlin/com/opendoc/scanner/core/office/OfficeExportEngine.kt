package com.opendoc.scanner.core.office

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class OfficePageInput(
    val title: String,
    val ocrText: String,
    val imageFile: File? = null,
    val widthPx: Int = 1200,
    val heightPx: Int = 1600
)

// Clean-room ECMA-376 OOXML writer for valid DOCX, XLSX, PPTX, CSV, TXT, and Markdown files.
class OfficeExportEngine {

    suspend fun exportToDocx(
        documentTitle: String,
        pages: List<OfficePageInput>,
        embedImages: Boolean,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        outputFile.parentFile?.mkdirs()
        val imageEntries = if (embedImages) {
            pages.mapIndexedNotNull { idx, p ->
                p.imageFile?.takeIf { it.exists() }?.let { idx to it }
            }
        } else {
            emptyList()
        }

        ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { zos ->
            writeZipText(
                zos,
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Default Extension="jpg" ContentType="image/jpeg"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""
            )

            writeZipText(
                zos,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""
            )

            val docRels = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
                imageEntries.forEach { (idx, _) ->
                    append("""<Relationship Id="rIdImg${idx + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/image${idx + 1}.jpg"/>""")
                }
                append("</Relationships>")
            }
            writeZipText(zos, "word/_rels/document.xml.rels", docRels)

            imageEntries.forEach { (idx, file) ->
                writeZipFile(zos, "word/media/image${idx + 1}.jpg", file)
            }

            val bodyXml = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"><w:body>""")
                append("""<w:p><w:r><w:rPr><w:b/><w:sz w:val="32"/></w:rPr><w:t>${xmlEscape(documentTitle)}</w:t></w:r></w:p>""")

                pages.forEachIndexed { idx, page ->
                    if (embedImages && page.imageFile != null && page.imageFile.exists()) {
                        val maxWidthEmu = 5715000L // ~6.25 inches
                        val ratio = page.heightPx.toDouble() / page.widthPx.coerceAtLeast(1)
                        val heightEmu = (maxWidthEmu * ratio).toLong().coerceIn(914400L, 8229600L)
                        val rId = "rIdImg${idx + 1}"
                        append(
                            """<w:p><w:r><w:drawing><wp:inline><wp:extent cx="$maxWidthEmu" cy="$heightEmu"/><wp:docPr id="${idx + 1}" name="Page ${idx + 1}"/><a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic><pic:nvPicPr><pic:cNvPr id="${idx + 1}" name="image${idx + 1}.jpg"/><pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip r:embed="$rId"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill><pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="$maxWidthEmu" cy="$heightEmu"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>"""
                        )
                    }
                    if (page.ocrText.isNotBlank()) {
                        page.ocrText.lines().forEach { line ->
                            append("""<w:p><w:r><w:t xml:space="preserve">${xmlEscape(line)}</w:t></w:r></w:p>""")
                        }
                    } else if (!embedImages) {
                        append("""<w:p><w:r><w:t>(No OCR text extracted on page ${idx + 1})</w:t></w:r></w:p>""")
                    }
                    if (idx < pages.lastIndex) {
                        append("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>""")
                    }
                }
                append("<w:sectPr/></w:body></w:document>")
            }
            writeZipText(zos, "word/document.xml", bodyXml)
        }
        outputFile
    }

    suspend fun exportToXlsx(
        sheetName: String,
        rows: List<List<String>>,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        outputFile.parentFile?.mkdirs()
        val safeSheet = sheetName.replace(Regex("[\\\\/*?:\\[\\]]"), "_").take(28).ifEmpty { "Sheet1" }

        ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { zos ->
            writeZipText(
                zos,
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""
            )

            writeZipText(
                zos,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )

            writeZipText(
                zos,
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="${xmlEscape(safeSheet)}" sheetId="1" r:id="rId1"/></sheets>
</workbook>"""
            )

            writeZipText(
                zos,
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""
            )

            val sheetXml = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
                rows.forEachIndexed { rIdx, row ->
                    val rowNum = rIdx + 1
                    append("""<row r="$rowNum">""")
                    row.forEachIndexed { cIdx, cellVal ->
                        val ref = "${columnLetter(cIdx)}$rowNum"
                        val trimmed = cellVal.trim()
                        val numeric = trimmed.replace(",", "").toDoubleOrNull()
                        if (numeric != null && !trimmed.startsWith("0") || trimmed == "0") {
                            append("""<c r="$ref"><v>$numeric</v></c>""")
                        } else {
                            append("""<c r="$ref" t="inlineStr"><is><t>${xmlEscape(trimmed)}</t></is></c>""")
                        }
                    }
                    append("</row>")
                }
                append("</sheetData></worksheet>")
            }
            writeZipText(zos, "xl/worksheets/sheet1.xml", sheetXml)
        }
        outputFile
    }

    suspend fun exportToPptx(
        title: String,
        pages: List<OfficePageInput>,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        require(pages.isNotEmpty()) { "At least one slide is required for PPTX export." }
        outputFile.parentFile?.mkdirs()

        ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { zos ->
            val slideOverrides = pages.indices.joinToString("\n") { i ->
                """  <Override PartName="/ppt/slides/slide${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>"""
            }
            writeZipText(
                zos,
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Default Extension="jpg" ContentType="image/jpeg"/>
  <Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>
$slideOverrides
</Types>"""
            )

            writeZipText(
                zos,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
</Relationships>"""
            )

            val sldIdList = pages.indices.joinToString("") { i ->
                """<p:sldId id="${256 + i}" r:id="rId${i + 1}"/>"""
            }
            writeZipText(
                zos,
                "ppt/presentation.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:sldIdLst>$sldIdList</p:sldIdLst>
  <p:sldSz cx="12192000" cy="6858000"/>
  <p:notesSz cx="6858000" cy="9144000"/>
</p:presentation>"""
            )

            val presRels = pages.indices.joinToString("") { i ->
                """<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide${i + 1}.xml"/>"""
            }
            writeZipText(
                zos,
                "ppt/_rels/presentation.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">$presRels</Relationships>"""
            )

            pages.forEachIndexed { idx, page ->
                val slideNum = idx + 1
                val hasImg = page.imageFile != null && page.imageFile.exists()
                if (hasImg) {
                    writeZipFile(zos, "ppt/media/slide$slideNum.jpg", page.imageFile!!)
                    writeZipText(
                        zos,
                        "ppt/slides/_rels/slide$slideNum.xml.rels",
                        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rIdImg" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="../media/slide$slideNum.jpg"/>
</Relationships>"""
                    )
                }

                val picXml = if (hasImg) {
                    """<p:pic><p:nvPicPr><p:cNvPr id="2" name="SlideImage"/><p:cNvPicPr/><p:nvPr/></p:nvPicPr><p:blipFill><a:blip r:embed="rIdImg"/><a:stretch><a:fillRect/></a:stretch></p:blipFill><p:spPr><a:xfrm><a:off x="457200" y="342900"/><a:ext cx="11277600" cy="6172200"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr></p:pic>"""
                } else {
                    """<p:sp><p:nvSpPr><p:cNvPr id="2" name="TextBox"/><p:cNvSpPr txBox="1"/><p:nvPr/></p:nvSpPr><p:spPr><a:xfrm><a:off x="600000" y="600000"/><a:ext cx="10900000" cy="5600000"/></a:xfrm></p:spPr><p:txBody><a:bodyPr/><a:lstStyle/><a:p><a:r><a:t>${xmlEscape(page.ocrText.ifBlank { title })}</a:t></a:r></a:p></p:txBody></p:sp>"""
                }

                writeZipText(
                    zos,
                    "ppt/slides/slide$slideNum.xml",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/>$picXml</p:spTree></p:cSld>
</p:sld>"""
                )
            }
        }
        outputFile
    }

    suspend fun exportToCsv(rows: List<List<String>>, outputFile: File): File = withContext(Dispatchers.IO) {
        outputFile.parentFile?.mkdirs()
        val csv = rows.joinToString("\r\n") { row ->
            row.joinToString(",") { cell ->
                val escaped = cell.replace("\"", "\"\"")
                if (escaped.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"$escaped\"" else escaped
            }
        }
        outputFile.writeText(csv, Charsets.UTF_8)
        outputFile
    }

    suspend fun exportToText(title: String, pageTexts: List<String>, asMarkdown: Boolean, outputFile: File): File =
        withContext(Dispatchers.IO) {
            outputFile.parentFile?.mkdirs()
            val content = buildString {
                if (asMarkdown) append("# $title\n\n") else append("$title\n\n")
                pageTexts.forEachIndexed { idx, txt ->
                    if (asMarkdown) append("## Page ${idx + 1}\n\n") else append("--- Page ${idx + 1} ---\n")
                    append(txt.trim())
                    append("\n\n")
                }
            }
            outputFile.writeText(content.trimEnd() + "\n", Charsets.UTF_8)
            outputFile
        }

    private fun writeZipText(zos: ZipOutputStream, entryName: String, content: String) {
        zos.putNextEntry(ZipEntry(entryName))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun writeZipFile(zos: ZipOutputStream, entryName: String, file: File) {
        zos.putNextEntry(ZipEntry(entryName))
        FileInputStream(file).use { it.copyTo(zos) }
        zos.closeEntry()
    }

    private fun columnLetter(indexZeroBased: Int): String {
        var n = indexZeroBased
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A'.code + (n % 26)).toChar())
            n = n / 26 - 1
        }
        return sb.reverse().toString()
    }

    private fun xmlEscape(input: String): String = buildString(input.length) {
        input.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> if (ch.code >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') append(ch)
            }
        }
    }
}
