package com.opendoc.scanner.core.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.opendoc.scanner.core.model.CompressionPreset
import com.opendoc.scanner.core.model.OcrWordBox
import com.opendoc.scanner.core.model.PageOrientation
import com.opendoc.scanner.core.model.PdfExportConfig
import com.opendoc.scanner.core.model.PdfPageSize
import com.opendoc.scanner.core.model.UserWatermarkConfig
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class PdfSourcePage(
    val imagePath: String,
    val ocrText: String = "",
    val ocrBoxes: List<OcrWordBox> = emptyList()
)

data class PdfCompressionReport(
    val outputFile: File,
    val originalBytes: Long,
    val compressedBytes: Long,
    val pageCount: Int
)

data class PdfInspectionInfo(
    val pageCount: Int,
    val isEncrypted: Boolean,
    val extractedText: String
)

class OpenDocPdfEngine {

    suspend fun createCleanPdf(
        pages: List<PdfSourcePage>,
        config: PdfExportConfig,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        require(pages.isNotEmpty()) { "At least one page is required to create a PDF." }
        outputFile.parentFile?.mkdirs()

        PDDocument().use { document ->
            // Clean metadata with zero branding watermarks injected into page content.
            document.documentInformation.producer = "OpenDoc Scanner"
            document.documentInformation.creator = ""

            val maxDim = dpiToMaxPixels(config.compression.maxDpi)
            val jpegQuality = (config.compression.jpegQuality / 100f).coerceIn(0.45f, 0.98f)

            pages.forEachIndexed { index, srcPage ->
                val bmp = decodeScaledBitmap(srcPage.imagePath, maxDim)
                    ?: error("Missing page image: ${srcPage.imagePath}")
                try {
                    val pageRect = resolvePageRectangle(config, bmp.width, bmp.height)
                    val pdPage = PDPage(pageRect)
                    document.addPage(pdPage)

                    val margin = config.margin.marginPt
                    val headerReserve = if (config.headerText.isNotBlank()) 22f else 0f
                    val footerReserve = if (config.footerText.isNotBlank() || config.includePageNumbers) 22f else 0f

                    val availW = (pageRect.width - margin * 2f).coerceAtLeast(32f)
                    val availH = (pageRect.height - margin * 2f - headerReserve - footerReserve).coerceAtLeast(32f)
                    val scale = min(availW / bmp.width, availH / bmp.height)
                    val drawW = bmp.width * scale
                    val drawH = bmp.height * scale
                    val drawX = margin + (availW - drawW) / 2f
                    val drawY = margin + footerReserve + (availH - drawH) / 2f

                    val pdImage = JPEGFactory.createFromImage(document, bmp, jpegQuality)
                    PDPageContentStream(document, pdPage).use { stream ->
                        stream.drawImage(pdImage, drawX, drawY, drawW, drawH)

                        // Embed invisible selectable OCR text layer for Searchable PDF.
                        if (config.embedSearchableOcr && (srcPage.ocrBoxes.isNotEmpty() || srcPage.ocrText.isNotBlank())) {
                            embedSearchableTextLayer(stream, srcPage, drawX, drawY, drawW, drawH)
                        }

                        if (config.headerText.isNotBlank()) {
                            drawHeaderFooterText(
                                stream = stream,
                                text = sanitizePdfAscii(config.headerText),
                                x = margin.coerceAtLeast(24f),
                                y = pageRect.height - 18f,
                                fontSize = 9.5f
                            )
                        }

                        if (config.footerText.isNotBlank() || config.includePageNumbers) {
                            val footerParts = buildList {
                                if (config.footerText.isNotBlank()) add(sanitizePdfAscii(config.footerText))
                                if (config.includePageNumbers) add("Page ${index + 1} / ${pages.size}")
                            }
                            drawHeaderFooterText(
                                stream = stream,
                                text = footerParts.joinToString("   |   "),
                                x = margin.coerceAtLeast(24f),
                                y = 12f,
                                fontSize = 9.5f
                            )
                        }

                        // Optional user-authored watermark ONLY when explicitly enabled by the user.
                        if (config.userWatermark.enabled && config.userWatermark.text.isNotBlank()) {
                            drawUserWatermarkPdf(stream, pageRect, config.userWatermark)
                        }
                    }
                } finally {
                    bmp.recycle()
                }
            }

            if (!config.password.isNullOrBlank()) {
                val access = AccessPermission()
                val policy = StandardProtectionPolicy(config.password, config.password, access).apply {
                    encryptionKeyLength = 128
                }
                document.protect(policy)
            }

            document.save(outputFile)
        }
        outputFile
    }

    suspend fun mergePdfs(inputFiles: List<File>, outputFile: File): File = withContext(Dispatchers.IO) {
        require(inputFiles.size >= 2) { "Select at least two PDF files to merge." }
        outputFile.parentFile?.mkdirs()
        val merger = PDFMergerUtility()
        inputFiles.forEach { merger.addSource(it) }
        merger.destinationFileName = outputFile.absolutePath
        merger.mergeDocuments(null)
        outputFile
    }

    suspend fun extractPdfPages(
        inputFile: File,
        oneBasedPageIndices: List<Int>,
        outputFile: File,
        password: String = ""
    ): File = withContext(Dispatchers.IO) {
        require(oneBasedPageIndices.isNotEmpty()) { "Select at least one page to extract." }
        outputFile.parentFile?.mkdirs()
        PDDocument.load(inputFile, password).use { srcDoc ->
            PDDocument().use { dstDoc ->
                val maxPage = srcDoc.numberOfPages
                oneBasedPageIndices.distinct().filter { it in 1..maxPage }.forEach { oneBased ->
                    dstDoc.importPage(srcDoc.getPage(oneBased - 1))
                }
                require(dstDoc.numberOfPages > 0) { "No valid page numbers within 1..$maxPage." }
                dstDoc.save(outputFile)
            }
        }
        outputFile
    }

    suspend fun compressPdf(
        inputFile: File,
        preset: CompressionPreset,
        customQuality: Int = preset.jpegQuality,
        outputFile: File
    ): PdfCompressionReport = withContext(Dispatchers.IO) {
        outputFile.parentFile?.mkdirs()
        val origBytes = inputFile.length()
        val qualityFloat = (customQuality.coerceIn(35, 96) / 100f)
        val dpiScale = preset.maxDpi / 72f

        var renderedPages = 0
        PDDocument().use { outDoc ->
            ParcelFileDescriptor.open(inputFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    renderedPages = renderer.pageCount
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { page ->
                            val wPt = page.width.toFloat()
                            val hPt = page.height.toFloat()
                            val pxW = (wPt * dpiScale).roundToInt().coerceIn(200, 2600)
                            val pxH = (hPt * dpiScale).roundToInt().coerceIn(200, 3400)
                            val bmp = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            try {
                                val pdPage = PDPage(PDRectangle(wPt, hPt))
                                outDoc.addPage(pdPage)
                                val pdImg = JPEGFactory.createFromImage(outDoc, bmp, qualityFloat)
                                PDPageContentStream(outDoc, pdPage).use { cs ->
                                    cs.drawImage(pdImg, 0f, 0f, wPt, hPt)
                                }
                            } finally {
                                bmp.recycle()
                            }
                        }
                    }
                }
            }
            outDoc.save(outputFile)
        }

        PdfCompressionReport(
            outputFile = outputFile,
            originalBytes = origBytes,
            compressedBytes = outputFile.length(),
            pageCount = renderedPages
        )
    }

    suspend fun encryptPdf(
        inputFile: File,
        userPassword: String,
        ownerPassword: String = userPassword,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        require(userPassword.isNotBlank()) { "Password cannot be empty." }
        outputFile.parentFile?.mkdirs()
        PDDocument.load(inputFile).use { doc ->
            val policy = StandardProtectionPolicy(ownerPassword, userPassword, AccessPermission()).apply {
                encryptionKeyLength = 128
            }
            doc.protect(policy)
            doc.save(outputFile)
        }
        outputFile
    }

    suspend fun decryptPdf(
        inputFile: File,
        password: String,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        outputFile.parentFile?.mkdirs()
        PDDocument.load(inputFile, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            doc.save(outputFile)
        }
        outputFile
    }

    suspend fun renderPdfToImages(
        inputFile: File,
        outputDir: File,
        dpi: Int = 200,
        asPng: Boolean = false,
        pageIndices1Based: List<Int>? = null
    ): List<File> = withContext(Dispatchers.IO) {
        outputDir.mkdirs()
        val files = mutableListOf<File>()
        val scale = (dpi / 72f).coerceIn(1f, 4.2f)
        ParcelFileDescriptor.open(inputFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val targets = pageIndices1Based?.filter { it in 1..renderer.pageCount }
                    ?: (1..renderer.pageCount).toList()
                targets.forEach { oneBased ->
                    renderer.openPage(oneBased - 1).use { page ->
                        val w = (page.width * scale).roundToInt().coerceIn(200, 3200)
                        val h = (page.height * scale).roundToInt().coerceIn(200, 4200)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        Canvas(bmp).drawColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        val ext = if (asPng) "png" else "jpg"
                        val out = File(outputDir, "page_${oneBased}_${System.currentTimeMillis()}.$ext")
                        FileOutputStream(out).use { fos ->
                            bmp.compress(
                                if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG,
                                96,
                                fos
                            )
                        }
                        bmp.recycle()
                        files.add(out)
                    }
                }
            }
        }
        files
    }

    suspend fun inspectPdf(inputFile: File, password: String = ""): PdfInspectionInfo =
        withContext(Dispatchers.IO) {
            PDDocument.load(inputFile, password).use { doc ->
                val text = runCatching { PDFTextStripper().getText(doc) }.getOrDefault("")
                PdfInspectionInfo(
                    pageCount = doc.numberOfPages,
                    isEncrypted = doc.isEncrypted,
                    extractedText = text
                )
            }
        }

    // Verifies that no involuntary app-branding watermark string was injected into generated PDFs.
    suspend fun verifyZeroAppWatermark(pdfFile: File, password: String = ""): Boolean =
        withContext(Dispatchers.IO) {
            val info = inspectPdf(pdfFile, password)
            val forbidden = listOf(
                "Scanned with CamScanner",
                "Scanned by OpenDoc",
                "Created with CamScanner",
                "CamScanner"
            )
            forbidden.none { info.extractedText.contains(it, ignoreCase = true) }
        }

    private fun resolvePageRectangle(config: PdfExportConfig, imgW: Int, imgH: Int): PDRectangle {
        if (config.pageSize == PdfPageSize.AUTO_FIT) {
            val scale = 595.28f / max(1, imgW)
            return PDRectangle(595.28f, (imgH * scale).coerceIn(144f, 2400f))
        }
        var w = if (config.pageSize == PdfPageSize.CUSTOM) config.customWidthPt else config.pageSize.widthPt
        var h = if (config.pageSize == PdfPageSize.CUSTOM) config.customHeightPt else config.pageSize.heightPt
        val isLandscapeImg = imgW > imgH
        val wantLandscape = when (config.orientation) {
            PageOrientation.AUTO -> isLandscapeImg
            PageOrientation.LANDSCAPE -> true
            PageOrientation.PORTRAIT -> false
        }
        if (wantLandscape && h > w) {
            val tmp = w; w = h; h = tmp
        } else if (!wantLandscape && w > h) {
            val tmp = w; w = h; h = tmp
        }
        return PDRectangle(w.coerceIn(72f, 2400f), h.coerceIn(72f, 2400f))
    }

    private fun embedSearchableTextLayer(
        stream: PDPageContentStream,
        page: PdfSourcePage,
        drawX: Float,
        drawY: Float,
        drawW: Float,
        drawH: Float
    ) {
        stream.beginText()
        stream.setRenderingMode(RenderingMode.NEITHER)
        if (page.ocrBoxes.isNotEmpty()) {
            page.ocrBoxes.forEach { box ->
                val clean = sanitizePdfAscii(box.text)
                if (clean.isBlank()) return@forEach
                val bx = drawX + box.left * drawW
                val by = drawY + (1f - box.bottom) * drawH
                val fontSize = ((box.bottom - box.top) * drawH).coerceIn(6f, 36f)
                stream.setFont(PDType1Font.HELVETICA, fontSize)
                stream.setTextMatrix(Matrix.getTranslateInstance(bx, by))
                runCatching { stream.showText(clean) }
            }
        } else {
            val lines = page.ocrText.lines().filter { it.isNotBlank() }.take(80)
            val lineStep = (drawH / max(lines.size, 1)).coerceIn(8f, 18f)
            stream.setFont(PDType1Font.HELVETICA, 9f)
            lines.forEachIndexed { idx, line ->
                val clean = sanitizePdfAscii(line).take(140)
                if (clean.isNotBlank()) {
                    stream.setTextMatrix(Matrix.getTranslateInstance(drawX + 6f, drawY + drawH - (idx + 1) * lineStep))
                    runCatching { stream.showText(clean) }
                }
            }
        }
        stream.endText()
    }

    private fun drawHeaderFooterText(
        stream: PDPageContentStream,
        text: String,
        x: Float,
        y: Float,
        fontSize: Float
    ) {
        if (text.isBlank()) return
        stream.beginText()
        stream.setNonStrokingColor(95, 102, 118)
        stream.setFont(PDType1Font.HELVETICA, fontSize)
        stream.newLineAtOffset(x, y)
        runCatching { stream.showText(text) }
        stream.endText()
    }

    private fun drawUserWatermarkPdf(
        stream: PDPageContentStream,
        rect: PDRectangle,
        config: UserWatermarkConfig
    ) {
        val clean = sanitizePdfAscii(config.text)
        if (clean.isBlank()) return
        val gs = PDExtendedGraphicsState().apply {
            nonStrokingAlphaConstant = 0.22f
        }
        stream.saveGraphicsState()
        stream.setGraphicsStateParameters(gs)
        stream.setNonStrokingColor(59, 79, 140)
        val rad = Math.toRadians(config.angleDeg.toDouble())
        val size = config.fontSizePt.coerceIn(12f, 64f)

        if (config.tiled) {
            var y = 60f
            while (y < rect.height) {
                var x = 60f
                while (x < rect.width) {
                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA_BOLD, size)
                    stream.setTextMatrix(Matrix.getRotateInstance(rad, x, y))
                    runCatching { stream.showText(clean) }
                    stream.endText()
                    x += 230f
                }
                y += 180f
            }
        } else {
            stream.beginText()
            stream.setFont(PDType1Font.HELVETICA_BOLD, size)
            stream.setTextMatrix(Matrix.getRotateInstance(rad, rect.width * 0.25f, rect.height * 0.45f))
            runCatching { stream.showText(clean) }
            stream.endText()
        }
        stream.restoreGraphicsState()
    }

    private fun decodeScaledBitmap(path: String, maxDim: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        var sample = 1
        while (opts.outWidth / sample > maxDim * 2 || opts.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val bmp = BitmapFactory.decodeFile(
            path,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        ) ?: return null
        val scale = min(1f, maxDim.toFloat() / max(bmp.width, bmp.height).coerceAtLeast(1))
        if (scale >= 0.98f) return bmp
        val scaled = Bitmap.createScaledBitmap(
            bmp,
            (bmp.width * scale).roundToInt().coerceAtLeast(1),
            (bmp.height * scale).roundToInt().coerceAtLeast(1),
            true
        )
        bmp.recycle()
        return scaled
    }

    private fun dpiToMaxPixels(dpi: Int): Int = when {
        dpi >= 280 -> 3000
        dpi >= 190 -> 2000
        dpi >= 140 -> 1500
        else -> 1050
    }

    // Standard PDF Type1 Helvetica supports WinAnsi Latin-1 characters cleanly.
    private fun sanitizePdfAscii(input: String): String =
        input.map { ch -> if (ch.code in 32..126) ch else ' ' }.joinToString("").trim()
}
