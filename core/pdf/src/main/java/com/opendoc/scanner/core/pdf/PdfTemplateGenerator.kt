package com.opendoc.scanner.core.pdf

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class PrintableTemplateKind(val displayName: String, val subtitle: String) {
    RESUME_MINIMAL("Minimalist Resume / CV", "Structured A4 resume ready to fill and print"),
    INVOICE("Business Invoice", "Clean invoice layout with itemized table"),
    LINED_NOTES("Lined Note Sheet", "Ruled A4 writing paper with margin"),
    GRID_ENGINEERING("5mm Engineering Grid", "Precision A4 graph paper"),
    EXPENSE_LOG("Receipt & Expense Log", "Tabular monthly expense log")
}

class PdfTemplateGenerator {

    suspend fun generateTemplatePdf(
        kind: PrintableTemplateKind,
        heading: String,
        subheading: String,
        bodyNotes: String,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        outputFile.parentFile?.mkdirs()
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            val w = page.mediaBox.width
            val h = page.mediaBox.height

            PDPageContentStream(doc, page).use { cs ->
                when (kind) {
                    PrintableTemplateKind.RESUME_MINIMAL -> drawResume(cs, w, h, heading, subheading, bodyNotes)
                    PrintableTemplateKind.INVOICE -> drawInvoice(cs, w, h, heading, subheading, bodyNotes)
                    PrintableTemplateKind.LINED_NOTES -> drawLinedNotes(cs, w, h, heading)
                    PrintableTemplateKind.GRID_ENGINEERING -> drawGridPaper(cs, w, h, heading)
                    PrintableTemplateKind.EXPENSE_LOG -> drawExpenseLog(cs, w, h, heading, subheading)
                }
            }
            doc.save(outputFile)
        }
        outputFile
    }

    private fun drawResume(
        cs: PDPageContentStream,
        w: Float,
        h: Float,
        name: String,
        roleLine: String,
        body: String
    ) {
        val margin = 52f
        writeLine(cs, PDType1Font.HELVETICA_BOLD, 22f, margin, h - 70f, clean(name.ifBlank { "Full Name" }))
        writeLine(cs, PDType1Font.HELVETICA, 11f, margin, h - 90f, clean(roleLine.ifBlank { "Role Title  |  Email  |  Phone  |  City" }))
        cs.setStrokingColor(59, 79, 140)
        cs.setLineWidth(1.5f)
        cs.moveTo(margin, h - 104f)
        cs.lineTo(w - margin, h - 104f)
        cs.stroke()

        var y = h - 134f
        val sections = if (body.isNotBlank()) {
            listOf("SUMMARY & DETAILS" to body.lines())
        } else {
            listOf(
                "EXPERIENCE" to listOf("Company Name - Position (Year - Present)", "- Key measurable impact and responsibilities."),
                "EDUCATION" to listOf("University / Degree - Graduation Year"),
                "SKILLS" to listOf("Core technical and professional skills")
            )
        }
        sections.forEach { (secTitle, lines) ->
            writeLine(cs, PDType1Font.HELVETICA_BOLD, 11f, margin, y, secTitle)
            y -= 18f
            lines.forEach { ln ->
                ln.chunked(78).forEach { chunk ->
                    if (y > 60f) {
                        writeLine(cs, PDType1Font.HELVETICA, 10.5f, margin, y, clean(chunk))
                        y -= 15f
                    }
                }
            }
            y -= 14f
        }
    }

    private fun drawInvoice(
        cs: PDPageContentStream,
        w: Float,
        h: Float,
        issuer: String,
        client: String,
        notes: String
    ) {
        val margin = 48f
        writeLine(cs, PDType1Font.HELVETICA_BOLD, 20f, margin, h - 66f, "INVOICE")
        writeLine(cs, PDType1Font.HELVETICA, 10.5f, margin, h - 88f, "From: ${clean(issuer.ifBlank { "Sender Name" })}")
        writeLine(cs, PDType1Font.HELVETICA, 10.5f, margin, h - 106f, "Bill To: ${clean(client.ifBlank { "Client Name" })}")

        var y = h - 150f
        cs.setStrokingColor(180, 184, 194)
        cs.setLineWidth(0.8f)
        writeLine(cs, PDType1Font.HELVETICA_BOLD, 10f, margin, y + 6f, "Description")
        writeLine(cs, PDType1Font.HELVETICA_BOLD, 10f, w - 210f, y + 6f, "Qty")
        writeLine(cs, PDType1Font.HELVETICA_BOLD, 10f, w - 135f, y + 6f, "Amount")
        for (row in 0..10) {
            cs.moveTo(margin, y)
            cs.lineTo(w - margin, y)
            cs.stroke()
            y -= 28f
        }
        if (notes.isNotBlank()) {
            writeLine(cs, PDType1Font.HELVETICA, 10f, margin, y - 16f, "Notes: ${clean(notes).take(84)}")
        }
    }

    private fun drawLinedNotes(cs: PDPageContentStream, w: Float, h: Float, heading: String) {
        val margin = 52f
        if (heading.isNotBlank()) {
            writeLine(cs, PDType1Font.HELVETICA_BOLD, 14f, margin, h - 56f, clean(heading))
        }
        cs.setStrokingColor(200, 204, 212)
        cs.setLineWidth(0.6f)
        var y = h - 86f
        while (y > 54f) {
            cs.moveTo(margin, y)
            cs.lineTo(w - margin, y)
            cs.stroke()
            y -= 24f
        }
    }

    private fun drawGridPaper(cs: PDPageContentStream, w: Float, h: Float, heading: String) {
        val margin = 36f
        val step = 14.17f // 5 mm in PDF points
        if (heading.isNotBlank()) {
            writeLine(cs, PDType1Font.HELVETICA_BOLD, 12f, margin, h - 24f, clean(heading))
        }
        cs.setStrokingColor(208, 212, 220)
        cs.setLineWidth(0.4f)
        var x = margin
        while (x <= w - margin) {
            cs.moveTo(x, margin)
            cs.lineTo(x, h - margin)
            cs.stroke()
            x += step
        }
        var y = margin
        while (y <= h - margin) {
            cs.moveTo(margin, y)
            cs.lineTo(w - margin, y)
            cs.stroke()
            y += step
        }
    }

    private fun drawExpenseLog(cs: PDPageContentStream, w: Float, h: Float, title: String, period: String) {
        val margin = 44f
        writeLine(cs, PDType1Font.HELVETICA_BOLD, 16f, margin, h - 58f, clean(title.ifBlank { "Expense & Receipt Log" }))
        writeLine(cs, PDType1Font.HELVETICA, 10f, margin, h - 76f, "Period: ${clean(period.ifBlank { "Monthly" })}")

        val cols = floatArrayOf(margin, margin + 84f, margin + 270f, margin + 390f, w - margin)
        val headers = listOf("Date", "Merchant / Item", "Category", "Amount")
        var y = h - 108f
        headers.forEachIndexed { idx, label ->
            writeLine(cs, PDType1Font.HELVETICA_BOLD, 9.5f, cols[idx] + 4f, y + 6f, label)
        }
        cs.setStrokingColor(175, 180, 190)
        cs.setLineWidth(0.6f)
        val topY = y + 20f
        for (r in 0..22) {
            cs.moveTo(margin, y)
            cs.lineTo(w - margin, y)
            cs.stroke()
            y -= 26f
        }
        cols.forEach { cx ->
            cs.moveTo(cx, topY)
            cs.lineTo(cx, y + 26f)
            cs.stroke()
        }
    }

    private fun writeLine(cs: PDPageContentStream, font: PDType1Font, size: Float, x: Float, y: Float, text: String) {
        cs.beginText()
        cs.setNonStrokingColor(22, 25, 34)
        cs.setFont(font, size)
        cs.newLineAtOffset(x, y)
        runCatching { cs.showText(text) }
        cs.endText()
    }

    private fun clean(s: String): String =
        s.map { ch -> if (ch.code in 32..126) ch else ' ' }.joinToString("").trim()
}
