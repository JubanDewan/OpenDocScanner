package com.opendoc.scanner.core.cv

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import com.opendoc.scanner.core.model.FilterType
import com.opendoc.scanner.core.model.IdPhotoPreset
import com.opendoc.scanner.core.model.Point2D
import com.opendoc.scanner.core.model.QuadPoints
import com.opendoc.scanner.core.model.UserWatermarkConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class QuadDetectionResult(
    val quad: QuadPoints,
    val confidence: Float
)

data class TableGridDetection(
    val rowSplits: List<Float>,
    val colSplits: List<Float>
)

class OpenDocCvProcessor {
    private fun ensureArgb8888(bitmap: Bitmap): Bitmap =
        if (bitmap.config == Bitmap.Config.ARGB_8888) bitmap
        else bitmap.copy(Bitmap.Config.ARGB_8888, false)

    suspend fun detectDocumentQuad(bitmap: Bitmap): QuadDetectionResult = withContext(Dispatchers.Default) {
        val safe = ensureArgb8888(bitmap)
        val raw = NativeCvEngine.nativeDetectQuad(safe)
        if (safe !== bitmap) safe.recycle()
        QuadDetectionResult(
            quad = QuadPoints.fromFloatArray(raw),
            confidence = raw.getOrElse(8) { 0f }
        )
    }

    suspend fun perspectiveWarp(
        source: Bitmap,
        quad: QuadPoints,
        rotationDeg: Int = 0,
        fineAngleDeg: Float = 0f,
        maxOutputDim: Int = 2800
    ): Bitmap = withContext(Dispatchers.Default) {
        val safe = ensureArgb8888(source)
        val w = safe.width.toFloat()
        val h = safe.height.toFloat()

        val topW = hypot((quad.topRight.x - quad.topLeft.x) * w, (quad.topRight.y - quad.topLeft.y) * h)
        val botW = hypot((quad.bottomRight.x - quad.bottomLeft.x) * w, (quad.bottomRight.y - quad.bottomLeft.y) * h)
        val leftH = hypot((quad.bottomLeft.x - quad.topLeft.x) * w, (quad.bottomLeft.y - quad.topLeft.y) * h)
        val rightH = hypot((quad.bottomRight.x - quad.topRight.x) * w, (quad.bottomRight.y - quad.topRight.y) * h)

        var outW = max(topW, botW).roundToInt().coerceAtLeast(64)
        var outH = max(leftH, rightH).roundToInt().coerceAtLeast(64)
        val scale = min(1f, maxOutputDim.toFloat() / max(outW, outH))
        outW = (outW * scale).roundToInt().coerceAtLeast(64)
        outH = (outH * scale).roundToInt().coerceAtLeast(64)

        val warped = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        NativeCvEngine.nativePerspectiveWarp(safe, warped, quad.toFloatArray(), fineAngleDeg)
        if (safe !== source) safe.recycle()

        val normRot = ((rotationDeg % 360) + 360) % 360
        if (normRot == 0) {
            warped
        } else {
            val matrix = Matrix().apply { postRotate(normRot.toFloat()) }
            val rotated = Bitmap.createBitmap(warped, 0, 0, warped.width, warped.height, matrix, true)
            warped.recycle()
            rotated
        }
    }

    suspend fun applyFilter(
        source: Bitmap,
        filterType: FilterType,
        brightness: Float = 0f,
        contrast: Float = 1f,
        sharpness: Float = 0f
    ): Bitmap = withContext(Dispatchers.Default) {
        val safe = ensureArgb8888(source)
        val dst = Bitmap.createBitmap(safe.width, safe.height, Bitmap.Config.ARGB_8888)
        NativeCvEngine.nativeApplyFilter(
            safe,
            dst,
            filterType.ordinal,
            brightness.coerceIn(-1f, 1f),
            contrast.coerceIn(0.3f, 2.2f),
            sharpness.coerceIn(0f, 2f)
        )
        if (safe !== source) safe.recycle()
        dst
    }

    suspend fun processPagePipeline(
        rawSource: Bitmap,
        quad: QuadPoints,
        rotationDeg: Int,
        fineAngleDeg: Float,
        filterType: FilterType,
        brightness: Float,
        contrast: Float,
        sharpness: Float
    ): Bitmap {
        val warped = perspectiveWarp(rawSource, quad, rotationDeg, fineAngleDeg)
        val filtered = applyFilter(warped, filterType, brightness, contrast, sharpness)
        warped.recycle()
        return filtered
    }

    suspend fun smartErase(source: Bitmap, mask: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val safeSrc = ensureArgb8888(source)
        val safeMask = if (mask.width == safeSrc.width && mask.height == safeSrc.height) {
            ensureArgb8888(mask)
        } else {
            Bitmap.createScaledBitmap(ensureArgb8888(mask), safeSrc.width, safeSrc.height, false)
        }
        val dst = Bitmap.createBitmap(safeSrc.width, safeSrc.height, Bitmap.Config.ARGB_8888)
        NativeCvEngine.nativeSmartErase(safeSrc, safeMask, dst)
        if (safeSrc !== source) safeSrc.recycle()
        if (safeMask !== mask) safeMask.recycle()
        dst
    }

    suspend fun extractSignaturePng(source: Bitmap, inkColorRgb: Int = -1): Bitmap = withContext(Dispatchers.Default) {
        val safe = ensureArgb8888(source)
        val dst = Bitmap.createBitmap(safe.width, safe.height, Bitmap.Config.ARGB_8888)
        NativeCvEngine.nativeExtractSignature(safe, dst, inkColorRgb)
        if (safe !== source) safe.recycle()
        trimTransparentBounds(dst)
    }

    suspend fun createIdPhoto(
        source: Bitmap,
        preset: IdPhotoPreset,
        backgroundColorArgb: Int
    ): Bitmap = withContext(Dispatchers.Default) {
        val safe = ensureArgb8888(source)
        val segmented = Bitmap.createBitmap(safe.width, safe.height, Bitmap.Config.ARGB_8888)
        NativeCvEngine.nativeSegmentPortrait(safe, segmented, backgroundColorArgb)
        if (safe !== source) safe.recycle()

        // Center-crop to official aspect ratio and scale to target print DPI dimensions.
        val targetAspect = preset.widthPx.toFloat() / preset.heightPx.toFloat()
        val srcAspect = segmented.width.toFloat() / segmented.height.toFloat()
        val cropRect = if (srcAspect > targetAspect) {
            val cropW = (segmented.height * targetAspect).roundToInt()
            val left = (segmented.width - cropW) / 2
            Rect(left, 0, left + cropW, segmented.height)
        } else {
            val cropH = (segmented.width / targetAspect).roundToInt()
            val top = ((segmented.height - cropH) * 0.25f).roundToInt().coerceAtLeast(0)
            Rect(0, top, segmented.width, (top + cropH).coerceAtMost(segmented.height))
        }
        val out = Bitmap.createBitmap(preset.widthPx, preset.heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(backgroundColorArgb)
        canvas.drawBitmap(segmented, cropRect, Rect(0, 0, out.width, out.height), Paint(Paint.FILTER_BITMAP_FLAG))
        segmented.recycle()
        out
    }

    suspend fun detectObjectsCount(source: Bitmap): List<Point2D> = withContext(Dispatchers.Default) {
        val safe = ensureArgb8888(source)
        val flat = NativeCvEngine.nativeDetectObjects(safe)
        if (safe !== source) safe.recycle()
        val out = ArrayList<Point2D>(flat.size / 2)
        var i = 0
        while (i + 1 < flat.size) {
            out.add(Point2D(flat[i], flat[i + 1]))
            i += 2
        }
        out
    }

    suspend fun detectTableGrid(source: Bitmap): TableGridDetection = withContext(Dispatchers.Default) {
        val safe = ensureArgb8888(source)
        val raw = NativeCvEngine.nativeDetectTableGrid(safe)
        if (safe !== source) safe.recycle()
        if (raw.isEmpty()) return@withContext TableGridDetection(listOf(0f, 1f), listOf(0f, 1f))
        val rowCount = raw[0].toInt().coerceAtLeast(0)
        val rows = (0 until rowCount).mapNotNull { idx -> raw.getOrNull(1 + idx) }
        val colCountIdx = 1 + rowCount
        val colCount = raw.getOrNull(colCountIdx)?.toInt()?.coerceAtLeast(0) ?: 0
        val cols = (0 until colCount).mapNotNull { idx -> raw.getOrNull(colCountIdx + 1 + idx) }
        TableGridDetection(rows, cols)
    }

    suspend fun restorePhoto(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val safe = ensureArgb8888(source)
        val dst = Bitmap.createBitmap(safe.width, safe.height, Bitmap.Config.ARGB_8888)
        NativeCvEngine.nativeRestorePhoto(safe, dst)
        if (safe !== source) safe.recycle()
        dst
    }

    // Book Mode: splits a landscape two-page spread cleanly down the gutter.
    suspend fun splitBookSpread(spread: Bitmap): Pair<Bitmap, Bitmap> = withContext(Dispatchers.Default) {
        val half = spread.width / 2
        val left = Bitmap.createBitmap(spread, 0, 0, half, spread.height)
        val right = Bitmap.createBitmap(spread, half, 0, spread.width - half, spread.height)
        left to right
    }

    // ID Card Mode: places front and back scans at physical 85.6 x 53.98 mm ratio on A4 200 DPI sheet.
    suspend fun composeIdCardA4Sheet(
        front: Bitmap,
        back: Bitmap?,
        userWatermark: UserWatermarkConfig = UserWatermarkConfig()
    ): Bitmap = withContext(Dispatchers.Default) {
        val a4W = 1654
        val a4H = 2339
        val cardW = 674
        val cardH = 425
        val sheet = Bitmap.createBitmap(a4W, a4H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.WHITE)

        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        val borderPaint = Paint().apply {
            color = Color.rgb(210, 210, 210)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }

        val left = (a4W - cardW) / 2f
        val topFront = a4H * 0.22f
        val rectFront = RectF(left, topFront, left + cardW, topFront + cardH)
        canvas.drawBitmap(front, null, rectFront, paint)
        canvas.drawRect(rectFront, borderPaint)

        if (back != null) {
            val topBack = topFront + cardH + 140f
            val rectBack = RectF(left, topBack, left + cardW, topBack + cardH)
            canvas.drawBitmap(back, null, rectBack, paint)
            canvas.drawRect(rectBack, borderPaint)
        }

        if (userWatermark.enabled && userWatermark.text.isNotBlank()) {
            drawUserWatermark(canvas, a4W, a4H, userWatermark)
        }
        sheet
    }

    suspend fun renderTimestampOverlay(
        source: Bitmap,
        timestampLine: String,
        noteLine: String
    ): Bitmap = withContext(Dispatchers.Default) {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val pad = max(24f, out.width * 0.03f)
        val textSize = max(28f, out.width * 0.032f)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            this.textSize = textSize
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setShadowLayer(4f, 1f, 2f, Color.argb(180, 0, 0, 0))
        }
        val bgPaint = Paint().apply {
            color = Color.argb(135, 17, 20, 27)
        }

        val lines = listOfNotNull(
            timestampLine.takeIf { it.isNotBlank() },
            noteLine.takeIf { it.isNotBlank() }
        )
        if (lines.isNotEmpty()) {
            val lineHeight = textSize * 1.35f
            val boxH = lines.size * lineHeight + pad
            val top = out.height - boxH - pad
            canvas.drawRoundRect(
                RectF(pad, top, out.width - pad, out.height - pad),
                16f,
                16f,
                bgPaint
            )
            lines.forEachIndexed { idx, line ->
                canvas.drawText(line, pad * 1.5f, top + pad * 0.65f + (idx + 1) * textSize + idx * (textSize * 0.35f), textPaint)
            }
        }
        out
    }

    suspend fun stitchLongImage(
        pages: List<Bitmap>,
        targetWidth: Int = 1400,
        dividerHeightPx: Int = 12
    ): Bitmap = withContext(Dispatchers.Default) {
        require(pages.isNotEmpty()) { "At least one page is required for Long Image." }
        val scaledHeights = pages.map { p ->
            ((p.height.toFloat() / p.width.coerceAtLeast(1)) * targetWidth).roundToInt().coerceAtLeast(1)
        }
        val totalHeight = (scaledHeights.sum() + dividerHeightPx * (pages.size - 1)).coerceAtMost(24000)
        val out = Bitmap.createBitmap(targetWidth, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.rgb(239, 236, 229))

        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        var cursorY = 0
        pages.forEachIndexed { idx, page ->
            val h = scaledHeights[idx]
            if (cursorY + h <= totalHeight) {
                canvas.drawBitmap(page, null, Rect(0, cursorY, targetWidth, cursorY + h), paint)
            }
            cursorY += h + dividerHeightPx
        }
        out
    }

    suspend fun renderCollageSheet(
        pages: List<Bitmap>,
        gridColumns: Int = 2,
        sheetWidth: Int = 1654,
        sheetHeight: Int = 2339,
        gapPx: Int = 36
    ): Bitmap = withContext(Dispatchers.Default) {
        require(pages.isNotEmpty()) { "At least one page is required for Collage." }
        val cols = gridColumns.coerceIn(1, 3)
        val rows = ceil(pages.size.toFloat() / cols).toInt().coerceAtLeast(1)
        val out = Bitmap.createBitmap(sheetWidth, sheetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)

        val cellW = (sheetWidth - gapPx * (cols + 1)) / cols.toFloat()
        val cellH = (sheetHeight - gapPx * (rows + 1)) / rows.toFloat()
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)

        pages.forEachIndexed { idx, bmp ->
            val r = idx / cols
            val c = idx % cols
            val boxL = gapPx + c * (cellW + gapPx)
            val boxT = gapPx + r * (cellH + gapPx)
            val scale = min(cellW / bmp.width, cellH / bmp.height)
            val drawW = bmp.width * scale
            val drawH = bmp.height * scale
            val left = boxL + (cellW - drawW) / 2f
            val top = boxT + (cellH - drawH) / 2f
            canvas.drawBitmap(bmp, null, RectF(left, top, left + drawW, top + drawH), paint)
        }
        out
    }

    fun drawUserWatermark(
        canvas: Canvas,
        width: Int,
        height: Int,
        config: UserWatermarkConfig
    ) {
        if (!config.enabled || config.text.isBlank()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = config.colorArgb.toInt()
            textSize = config.fontSizePt * (width / 595f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.save()
        if (config.tiled) {
            val stepX = max(240f, paint.measureText(config.text) * 1.45f)
            val stepY = max(200f, paint.textSize * 4.2f)
            var y = -height * 0.25f
            while (y < height * 1.25f) {
                var x = -width * 0.25f
                while (x < width * 1.25f) {
                    canvas.save()
                    canvas.translate(x, y)
                    canvas.rotate(config.angleDeg)
                    canvas.drawText(config.text, 0f, 0f, paint)
                    canvas.restore()
                    x += stepX
                }
                y += stepY
            }
        } else {
            canvas.translate(width * 0.5f, height * 0.5f)
            canvas.rotate(config.angleDeg)
            canvas.drawText(config.text, 0f, 0f, paint)
        }
        canvas.restore()
    }

    private fun trimTransparentBounds(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (((pixels[y * w + x] ushr 24) and 0xFF) > 12) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX <= minX || maxY <= minY) return src
        val pad = 8
        val left = (minX - pad).coerceAtLeast(0)
        val top = (minY - pad).coerceAtLeast(0)
        val right = (maxX + pad).coerceAtMost(w - 1)
        val bottom = (maxY + pad).coerceAtMost(h - 1)
        val cropped = Bitmap.createBitmap(src, left, top, right - left + 1, bottom - top + 1)
        if (cropped !== src) src.recycle()
        return cropped
    }
}
