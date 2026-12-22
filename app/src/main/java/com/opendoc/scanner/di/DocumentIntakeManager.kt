package com.opendoc.scanner.di

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.opendoc.scanner.core.cv.OpenDocCvProcessor
import com.opendoc.scanner.core.database.OpenDocRepository
import com.opendoc.scanner.core.model.CaptureMode
import com.opendoc.scanner.core.model.DocumentSourceType
import com.opendoc.scanner.core.model.FilterType
import com.opendoc.scanner.core.model.IdPhotoPreset
import com.opendoc.scanner.core.model.QuadPoints
import com.opendoc.scanner.core.model.ScanPage
import com.opendoc.scanner.core.storage.LocalFileVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

class DocumentIntakeManager(
    private val context: Context,
    private val repository: OpenDocRepository,
    private val vault: LocalFileVault,
    private val cvProcessor: OpenDocCvProcessor
) {
    suspend fun ingestCapturedBitmaps(
        mode: CaptureMode,
        bitmaps: List<Bitmap>,
        folderId: String?,
        appendToDocumentId: String?,
        timestampNote: String = "",
        defaultFilter: FilterType = FilterType.ENHANCE
    ): Result<String> = runCatching {
        require(bitmaps.isNotEmpty()) { "No captured frames to save." }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
        val effectiveFilter = when (mode) {
            CaptureMode.EXAM_PAPER -> FilterType.NO_HANDWRITING
            CaptureMode.WHITEBOARD -> FilterType.UHD_PRO
            CaptureMode.SLIDES -> FilterType.ENHANCE
            CaptureMode.ID_PHOTO, CaptureMode.RESTORE_PHOTO, CaptureMode.TIMESTAMP -> FilterType.ORIGINAL
            else -> defaultFilter
        }

        val expandedBitmaps: List<Bitmap> = when (mode) {
            CaptureMode.BOOK -> {
                bitmaps.flatMap { spread ->
                    val (left, right) = cvProcessor.splitBookSpread(spread)
                    spread.recycle()
                    listOf(left, right)
                }
            }
            CaptureMode.ID_CARD -> {
                val front = bitmaps.first()
                val back = bitmaps.getOrNull(1)
                val frontQuad = cvProcessor.detectDocumentQuad(front)
                val frontWarp = cvProcessor.perspectiveWarp(front, frontQuad.quad)
                front.recycle()
                val backWarp = back?.let {
                    val bq = cvProcessor.detectDocumentQuad(it)
                    val bw = cvProcessor.perspectiveWarp(it, bq.quad)
                    it.recycle()
                    bw
                }
                val sheet = cvProcessor.composeIdCardA4Sheet(frontWarp, backWarp)
                frontWarp.recycle()
                backWarp?.recycle()
                listOf(sheet)
            }
            CaptureMode.ID_PHOTO -> {
                bitmaps.map { src ->
                    val photo = cvProcessor.createIdPhoto(
                        src,
                        IdPhotoPreset.STANDARD_PRESETS[1],
                        Color.WHITE
                    )
                    src.recycle()
                    photo
                }
            }
            CaptureMode.RESTORE_PHOTO -> {
                bitmaps.map { src ->
                    val restored = cvProcessor.restorePhoto(src)
                    src.recycle()
                    restored
                }
            }
            CaptureMode.TIMESTAMP -> {
                val timeStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                bitmaps.map { src ->
                    val stamped = cvProcessor.renderTimestampOverlay(src, timeStr, timestampNote)
                    src.recycle()
                    stamped
                }
            }
            else -> bitmaps
        }

        val skipWarpModes = setOf(
            CaptureMode.ID_CARD,
            CaptureMode.ID_PHOTO,
            CaptureMode.RESTORE_PHOTO,
            CaptureMode.TIMESTAMP,
            CaptureMode.BOOK
        )

        val builtPages = mutableListOf<ScanPage>()
        expandedBitmaps.forEachIndexed { idx, rawBmp ->
            val pageId = UUID.randomUUID().toString()
            val rawFile = vault.newRawFile(pageId)
            val procFile = vault.newProcessedFile(pageId)
            val thumbFile = vault.newThumbFile(pageId)
            vault.saveBitmapJpeg(rawBmp, rawFile, 96)

            val quad = if (mode in skipWarpModes) {
                QuadPoints.FULL_FRAME
            } else {
                cvProcessor.detectDocumentQuad(rawBmp).quad
            }

            val processed = if (mode in skipWarpModes) {
                cvProcessor.applyFilter(rawBmp, effectiveFilter)
            } else {
                cvProcessor.processPagePipeline(
                    rawSource = rawBmp,
                    quad = quad,
                    rotationDeg = 0,
                    fineAngleDeg = 0f,
                    filterType = effectiveFilter,
                    brightness = 0f,
                    contrast = 1f,
                    sharpness = 0f
                )
            }

            vault.saveBitmapJpeg(processed, procFile, 96)
            vault.saveThumbnail(processed, thumbFile)
            builtPages.add(
                ScanPage(
                    id = pageId,
                    documentId = appendToDocumentId ?: "",
                    pageIndex = idx,
                    rawImagePath = rawFile.absolutePath,
                    processedImagePath = procFile.absolutePath,
                    thumbPath = thumbFile.absolutePath,
                    quadPoints = quad,
                    filterType = effectiveFilter,
                    widthPx = processed.width,
                    heightPx = processed.height,
                    updatedAt = System.currentTimeMillis()
                )
            )
            rawBmp.recycle()
            processed.recycle()
        }

        if (appendToDocumentId != null) {
            builtPages.forEach { repository.addPageToDocument(appendToDocumentId, it) }
            appendToDocumentId
        } else {
            val title = "${mode.displayName} $stamp"
            repository.createDocument(
                title = title,
                folderId = folderId,
                sourceType = DocumentSourceType.CAMERA_SCAN,
                initialPages = builtPages
            )
        }
    }

    suspend fun importImages(
        uris: List<Uri>,
        folderId: String?,
        defaultFilter: FilterType = FilterType.ENHANCE
    ): Result<String> = runCatching {
        require(uris.isNotEmpty()) { "No images selected." }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
        val pages = mutableListOf<ScanPage>()

        uris.forEachIndexed { idx, uri ->
            val pageId = UUID.randomUUID().toString()
            val rawFile = vault.newRawFile(pageId)
            val imported = vault.importImageFromUri(uri, rawFile) ?: return@forEachIndexed
            val detected = cvProcessor.detectDocumentQuad(imported)
            val processed = cvProcessor.processPagePipeline(
                rawSource = imported,
                quad = detected.quad,
                rotationDeg = 0,
                fineAngleDeg = 0f,
                filterType = defaultFilter,
                brightness = 0f,
                contrast = 1f,
                sharpness = 0f
            )
            val procFile = vault.newProcessedFile(pageId)
            val thumbFile = vault.newThumbFile(pageId)
            vault.saveBitmapJpeg(processed, procFile, 96)
            vault.saveThumbnail(processed, thumbFile)
            pages.add(
                ScanPage(
                    id = pageId,
                    documentId = "",
                    pageIndex = idx,
                    rawImagePath = rawFile.absolutePath,
                    processedImagePath = procFile.absolutePath,
                    thumbPath = thumbFile.absolutePath,
                    quadPoints = detected.quad,
                    filterType = defaultFilter,
                    widthPx = processed.width,
                    heightPx = processed.height,
                    updatedAt = System.currentTimeMillis()
                )
            )
            imported.recycle()
            processed.recycle()
        }

        require(pages.isNotEmpty()) { "Could not decode any selected image." }
        repository.createDocument(
            title = "Import $stamp",
            folderId = folderId,
            sourceType = DocumentSourceType.GALLERY_IMPORT,
            initialPages = pages
        )
    }

    suspend fun importFile(uri: Uri, folderId: String?): Result<String> = runCatching {
        val mime = context.contentResolver.getType(uri).orEmpty()
        val fileName = resolveDisplayName(uri)
        val lower = fileName.lowercase(Locale.US)

        when {
            mime == "application/pdf" || lower.endsWith(".pdf") -> importPdfUri(uri, fileName, folderId)
            mime.startsWith("image/") -> importImages(listOf(uri), folderId).getOrThrow()
            mime == "application/zip" || lower.endsWith(".zip") -> importZipUri(uri, fileName, folderId)
            else -> importTextUri(uri, fileName, folderId)
        }
    }

    private suspend fun importPdfUri(uri: Uri, fileName: String, folderId: String?): String =
        withContext(Dispatchers.IO) {
            val tmpPdf = File(context.cacheDir, "import_${UUID.randomUUID()}.pdf")
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tmpPdf).use { output -> input.copyTo(output) }
                } ?: error("Unable to read PDF stream.")

                val pages = mutableListOf<ScanPage>()
                ParcelFileDescriptor.open(tmpPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val total = renderer.pageCount.coerceAtMost(200)
                        for (i in 0 until total) {
                            renderer.openPage(i).use { pdfPage ->
                                val scale = (1654f / pdfPage.width.coerceAtLeast(1)).coerceIn(1f, 3f)
                                val w = (pdfPage.width * scale).toInt().coerceAtLeast(100)
                                val h = (pdfPage.height * scale).toInt().coerceAtLeast(100)
                                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                Canvas(bmp).drawColor(Color.WHITE)
                                pdfPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                                val pageId = UUID.randomUUID().toString()
                                val rawFile = vault.newRawFile(pageId)
                                val procFile = vault.newProcessedFile(pageId)
                                val thumbFile = vault.newThumbFile(pageId)
                                vault.saveBitmapJpeg(bmp, rawFile, 95)
                                vault.saveBitmapJpeg(bmp, procFile, 95)
                                vault.saveThumbnail(bmp, thumbFile)

                                pages.add(
                                    ScanPage(
                                        id = pageId,
                                        documentId = "",
                                        pageIndex = i,
                                        rawImagePath = rawFile.absolutePath,
                                        processedImagePath = procFile.absolutePath,
                                        thumbPath = thumbFile.absolutePath,
                                        quadPoints = QuadPoints.FULL_FRAME,
                                        filterType = FilterType.ORIGINAL,
                                        widthPx = w,
                                        heightPx = h,
                                        updatedAt = System.currentTimeMillis()
                                    )
                                )
                                bmp.recycle()
                            }
                        }
                    }
                }
                require(pages.isNotEmpty()) { "PDF contains no readable pages." }
                repository.createDocument(
                    title = fileName.substringBeforeLast('.'),
                    folderId = folderId,
                    sourceType = DocumentSourceType.PDF_IMPORT,
                    initialPages = pages
                )
            } finally {
                tmpPdf.delete()
            }
        }

    private suspend fun importTextUri(uri: Uri, fileName: String, folderId: String?): String =
        withContext(Dispatchers.IO) {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Unable to read text document.")
            val bmp = renderTextToPaperBitmap(fileName.substringBeforeLast('.'), text)
            val pageId = UUID.randomUUID().toString()
            val rawFile = vault.newRawFile(pageId)
            val procFile = vault.newProcessedFile(pageId)
            val thumbFile = vault.newThumbFile(pageId)
            vault.saveBitmapJpeg(bmp, rawFile, 95)
            vault.saveBitmapJpeg(bmp, procFile, 95)
            vault.saveThumbnail(bmp, thumbFile)
            val page = ScanPage(
                id = pageId,
                documentId = "",
                pageIndex = 0,
                rawImagePath = rawFile.absolutePath,
                processedImagePath = procFile.absolutePath,
                thumbPath = thumbFile.absolutePath,
                quadPoints = QuadPoints.FULL_FRAME,
                filterType = FilterType.ORIGINAL,
                ocrText = text,
                widthPx = bmp.width,
                heightPx = bmp.height,
                updatedAt = System.currentTimeMillis()
            )
            bmp.recycle()
            repository.createDocument(
                title = fileName.substringBeforeLast('.'),
                folderId = folderId,
                sourceType = DocumentSourceType.TEXT_IMPORT,
                initialPages = listOf(page)
            )
        }

    private suspend fun importZipUri(uri: Uri, fileName: String, folderId: String?): String =
        withContext(Dispatchers.IO) {
            val pages = mutableListOf<ScanPage>()
            context.contentResolver.openInputStream(uri)?.use { rawIn ->
                ZipInputStream(BufferedInputStream(rawIn)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null && pages.size < 60) {
                        val lower = entry.name.lowercase(Locale.US)
                        if (!entry.isDirectory && (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp"))) {
                            val pageId = UUID.randomUUID().toString()
                            val tmp = File(context.cacheDir, "zip_$pageId.img")
                            FileOutputStream(tmp).use { zis.copyTo(it) }
                            val bmp = vault.loadBitmap(tmp.absolutePath, maxDimension = 2600)
                            tmp.delete()
                            if (bmp != null) {
                                val rawFile = vault.newRawFile(pageId)
                                val procFile = vault.newProcessedFile(pageId)
                                val thumbFile = vault.newThumbFile(pageId)
                                vault.saveBitmapJpeg(bmp, rawFile, 95)
                                vault.saveBitmapJpeg(bmp, procFile, 95)
                                vault.saveThumbnail(bmp, thumbFile)
                                pages.add(
                                    ScanPage(
                                        id = pageId,
                                        documentId = "",
                                        pageIndex = pages.size,
                                        rawImagePath = rawFile.absolutePath,
                                        processedImagePath = procFile.absolutePath,
                                        thumbPath = thumbFile.absolutePath,
                                        quadPoints = QuadPoints.FULL_FRAME,
                                        filterType = FilterType.ORIGINAL,
                                        widthPx = bmp.width,
                                        heightPx = bmp.height,
                                        updatedAt = System.currentTimeMillis()
                                    )
                                )
                                bmp.recycle()
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
            require(pages.isNotEmpty()) { "Archive contained no supported images." }
            repository.createDocument(
                title = fileName.substringBeforeLast('.'),
                folderId = folderId,
                sourceType = DocumentSourceType.GALLERY_IMPORT,
                initialPages = pages
            )
        }

    private fun renderTextToPaperBitmap(title: String, body: String): Bitmap {
        val w = 1240
        val h = 1754
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(22, 25, 34)
            textSize = 42f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(42, 47, 58)
            textSize = 26f
            typeface = Typeface.SANS_SERIF
        }

        val pad = 96f
        canvas.drawText(title.take(48), pad, 130f, titlePaint)
        var y = 195f
        val maxLineChars = 72
        body.lines().forEach { rawLine ->
            val chunks = if (rawLine.isEmpty()) listOf("") else rawLine.chunked(maxLineChars)
            for (chunk in chunks) {
                if (y > h - pad) break
                canvas.drawText(chunk, pad, y, bodyPaint)
                y += 38f
            }
        }
        return bmp
    }

    private fun resolveDisplayName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return c.getString(idx)
            }
        }
        return "Document_${System.currentTimeMillis()}"
    }
}
