package com.opendoc.scanner.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.opendoc.scanner.core.designsystem.components.OpenDocPrimaryButton
import com.opendoc.scanner.core.designsystem.components.OpenDocSecondaryButton
import com.opendoc.scanner.core.designsystem.theme.OpenDocTheme
import com.opendoc.scanner.core.model.SignatureAsset
import com.opendoc.scanner.core.model.UserWatermarkConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

enum class MarkupToolMode(val label: String) {
    PEN("Pen"),
    HIGHLIGHTER("Highlight"),
    MOSAIC("Mosaic Redact"),
    SIGNATURE("Signature"),
    STAMP("Stamp"),
    TEXT("Text"),
    WATERMARK("Watermark")
}

private data class DrawnPath(
    val tool: MarkupToolMode,
    val pointsNorm: List<Offset>,
    val colorArgb: Int,
    val widthFraction: Float
)

private data class PlacedStamp(
    val text: String,
    val colorArgb: Int,
    val normX: Float,
    val normY: Float
)

private data class PlacedSignature(
    val pngPath: String,
    val includeDate: Boolean,
    val normX: Float,
    val normY: Float,
    val normW: Float
)

@Composable
fun MarkupAndSignaturePanel(
    pageBitmap: Bitmap,
    savedSignatures: List<SignatureAsset>,
    onSaveNewSignature: (Bitmap, String) -> Unit,
    onApplyBakedBitmap: (Bitmap) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens
    val imageBitmap = remember(pageBitmap) { pageBitmap.asImageBitmap() }

    var activeTool by remember { mutableStateOf(MarkupToolMode.PEN) }
    var activeInkArgb by remember { mutableIntStateOf(AndroidColor.rgb(22, 25, 34)) }
    var strokes by remember { mutableStateOf<List<DrawnPath>>(emptyList()) }
    var activePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var placedStamps by remember { mutableStateOf<List<PlacedStamp>>(emptyList()) }
    var placedSignatures by remember { mutableStateOf<List<PlacedSignature>>(emptyList()) }
    var customWatermark by remember { mutableStateOf(UserWatermarkConfig()) }
    var showSignaturePad by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }
    var showWatermarkDialog by remember { mutableStateOf(false) }

    val inkSwatches = remember {
        listOf(
            AndroidColor.rgb(22, 25, 34),
            AndroidColor.rgb(37, 78, 165),
            AndroidColor.rgb(184, 50, 50),
            AndroidColor.rgb(30, 122, 86),
            AndroidColor.rgb(232, 185, 49)
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0E1117))
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(dimens.spaceMd),
            contentAlignment = Alignment.Center
        ) {
            val maxW = constraints.maxWidth.toFloat()
            val maxH = constraints.maxHeight.toFloat()
            val scale = min(maxW / pageBitmap.width, maxH / pageBitmap.height)
            val drawW = pageBitmap.width * scale
            val drawH = pageBitmap.height * scale
            val offsetX = (maxW - drawW) / 2f
            val offsetY = (maxH - drawH) / 2f

            fun toNorm(pos: Offset): Offset = Offset(
                ((pos.x - offsetX) / drawW).coerceIn(0f, 1f),
                ((pos.y - offsetY) / drawH).coerceIn(0f, 1f)
            )

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(activeTool, activeInkArgb, drawW, drawH) {
                        detectDragGestures(
                            onDragStart = { start ->
                                if (activeTool in setOf(MarkupToolMode.PEN, MarkupToolMode.HIGHLIGHTER, MarkupToolMode.MOSAIC)) {
                                    activePoints = listOf(toNorm(start))
                                } else if (activeTool == MarkupToolMode.SIGNATURE && placedSignatures.isNotEmpty()) {
                                    val p = toNorm(start)
                                    placedSignatures = placedSignatures.dropLast(1) + placedSignatures.last().copy(normX = p.x, normY = p.y)
                                } else if (activeTool in setOf(MarkupToolMode.STAMP, MarkupToolMode.TEXT) && placedStamps.isNotEmpty()) {
                                    val p = toNorm(start)
                                    placedStamps = placedStamps.dropLast(1) + placedStamps.last().copy(normX = p.x, normY = p.y)
                                }
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val p = toNorm(change.position)
                                when (activeTool) {
                                    MarkupToolMode.PEN, MarkupToolMode.HIGHLIGHTER, MarkupToolMode.MOSAIC -> {
                                        activePoints = activePoints + p
                                    }
                                    MarkupToolMode.SIGNATURE -> {
                                        if (placedSignatures.isNotEmpty()) {
                                            placedSignatures = placedSignatures.dropLast(1) +
                                                placedSignatures.last().copy(normX = p.x, normY = p.y)
                                        }
                                    }
                                    MarkupToolMode.STAMP, MarkupToolMode.TEXT -> {
                                        if (placedStamps.isNotEmpty()) {
                                            placedStamps = placedStamps.dropLast(1) +
                                                placedStamps.last().copy(normX = p.x, normY = p.y)
                                        }
                                    }
                                    MarkupToolMode.WATERMARK -> Unit
                                }
                            },
                            onDragEnd = {
                                if (activePoints.size > 1) {
                                    val widthFrac = when (activeTool) {
                                        MarkupToolMode.HIGHLIGHTER -> 0.036f
                                        MarkupToolMode.MOSAIC -> 0.048f
                                        else -> 0.008f
                                    }
                                    strokes = strokes + DrawnPath(activeTool, activePoints, activeInkArgb, widthFrac)
                                }
                                activePoints = emptyList()
                            },
                            onDragCancel = { activePoints = emptyList() }
                        )
                    }
            ) {
                drawImage(
                    image = imageBitmap,
                    dstOffset = IntOffset(offsetX.roundToInt(), offsetY.roundToInt()),
                    dstSize = IntSize(drawW.roundToInt(), drawH.roundToInt())
                )

                val allStrokes = if (activePoints.size > 1) {
                    val wf = when (activeTool) {
                        MarkupToolMode.HIGHLIGHTER -> 0.036f
                        MarkupToolMode.MOSAIC -> 0.048f
                        else -> 0.008f
                    }
                    strokes + DrawnPath(activeTool, activePoints, activeInkArgb, wf)
                } else {
                    strokes
                }

                allStrokes.forEach { st ->
                    val path = Path().apply {
                        val f = st.pointsNorm.first()
                        moveTo(offsetX + f.x * drawW, offsetY + f.y * drawH)
                        st.pointsNorm.drop(1).forEach { pt ->
                            lineTo(offsetX + pt.x * drawW, offsetY + pt.y * drawH)
                        }
                    }
                    val drawColor = when (st.tool) {
                        MarkupToolMode.HIGHLIGHTER -> Color(st.colorArgb).copy(alpha = 0.36f)
                        MarkupToolMode.MOSAIC -> Color(0xCC222630)
                        else -> Color(st.colorArgb)
                    }
                    drawPath(
                        path = path,
                        color = drawColor,
                        style = Stroke(
                            width = st.widthFraction * drawW,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                placedSignatures.forEach { sig ->
                    val bmp = android.graphics.BitmapFactory.decodeFile(sig.pngPath)
                    if (bmp != null) {
                        val w = (sig.normW * drawW).roundToInt().coerceAtLeast(32)
                        val h = ((bmp.height.toFloat() / bmp.width.coerceAtLeast(1)) * w).roundToInt().coerceAtLeast(16)
                        val cx = offsetX + sig.normX * drawW
                        val cy = offsetY + sig.normY * drawH
                        drawImage(
                            image = bmp.asImageBitmap(),
                            dstOffset = IntOffset((cx - w / 2f).roundToInt(), (cy - h / 2f).roundToInt()),
                            dstSize = IntSize(w, h)
                        )
                        bmp.recycle()
                    }
                }

                placedStamps.forEach { st ->
                    val cx = offsetX + st.normX * drawW
                    val cy = offsetY + st.normY * drawH
                    drawRect(
                        color = Color(st.colorArgb),
                        topLeft = Offset(cx - 72f, cy - 22f),
                        size = androidx.compose.ui.geometry.Size(144f, 44f),
                        style = Stroke(width = 3f)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceCard)
                .padding(dimens.spaceMd),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceSm)
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MarkupToolMode.entries) { tool ->
                    FilterChip(
                        selected = tool == activeTool,
                        onClick = {
                            activeTool = tool
                            when (tool) {
                                MarkupToolMode.TEXT -> showTextDialog = true
                                MarkupToolMode.WATERMARK -> showWatermarkDialog = true
                                else -> Unit
                            }
                        },
                        label = { Text(tool.label) }
                    )
                }
            }

            when (activeTool) {
                MarkupToolMode.SIGNATURE -> {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            OpenDocSecondaryButton(
                                label = "Draw Signature",
                                onClick = { showSignaturePad = true }
                            )
                        }
                        items(savedSignatures, key = { it.id }) { asset ->
                            Surface(
                                modifier = Modifier
                                    .size(width = 96.dp, height = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        placedSignatures = placedSignatures + PlacedSignature(
                                            pngPath = asset.pngPath,
                                            includeDate = true,
                                            normX = 0.65f,
                                            normY = 0.80f,
                                            normW = 0.30f
                                        )
                                    },
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, colors.outlineStrong)
                            ) {
                                AsyncImage(
                                    model = File(asset.pngPath),
                                    contentDescription = asset.label,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.padding(4.dp)
                                )
                            }
                        }
                    }
                }
                MarkupToolMode.STAMP -> {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val presets = listOf("APPROVED", "PAID", "CONFIDENTIAL", "VERIFIED", "COPY")
                        items(presets) { label ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    placedStamps = placedStamps + PlacedStamp(
                                        text = label,
                                        colorArgb = AndroidColor.rgb(184, 50, 50),
                                        normX = 0.5f,
                                        normY = 0.5f
                                    )
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            inkSwatches.forEach { argb ->
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .clickable { activeInkArgb = argb }
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                when {
                                    strokes.isNotEmpty() -> strokes = strokes.dropLast(1)
                                    placedSignatures.isNotEmpty() -> placedSignatures = placedSignatures.dropLast(1)
                                    placedStamps.isNotEmpty() -> placedStamps = placedStamps.dropLast(1)
                                }
                            }
                        ) { Text("Undo") }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceSm)
            ) {
                OpenDocSecondaryButton(
                    label = "Cancel",
                    onClick = onCancel,
                    modifier = Modifier.weight(1f)
                )
                OpenDocPrimaryButton(
                    label = "Apply Markup",
                    onClick = {
                        val baked = bakeAnnotationsToBitmap(
                            source = pageBitmap,
                            strokes = strokes,
                            signatures = placedSignatures,
                            stamps = placedStamps,
                            watermark = customWatermark
                        )
                        onApplyBakedBitmap(baked)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showSignaturePad) {
        SignatureDrawDialog(
            onDismiss = { showSignaturePad = false },
            onSave = { bmp, label ->
                onSaveNewSignature(bmp, label)
                showSignaturePad = false
            }
        )
    }

    if (showTextDialog) {
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text("Add text annotation") },
            text = {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Text overlay") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (note.isNotBlank()) {
                            placedStamps = placedStamps + PlacedStamp(note.trim(), activeInkArgb, 0.5f, 0.5f)
                        }
                        showTextDialog = false
                    }
                ) { Text("Place") }
            },
            dismissButton = {
                TextButton(onClick = { showTextDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showWatermarkDialog) {
        var wmText by remember { mutableStateOf(customWatermark.text) }
        AlertDialog(
            onDismissRequest = { showWatermarkDialog = false },
            title = { Text("Custom user watermark") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Optional verification text authored by you. Leave empty to remove.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = wmText,
                        onValueChange = { wmText = it },
                        label = { Text("Watermark text (e.g. FOR VERIFICATION ONLY)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        customWatermark = customWatermark.copy(
                            enabled = wmText.isNotBlank(),
                            text = wmText.trim()
                        )
                        showWatermarkDialog = false
                    }
                ) { Text("Set") }
            },
            dismissButton = {
                TextButton(onClick = { showWatermarkDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SignatureDrawDialog(
    onDismiss: () -> Unit,
    onSave: (Bitmap, String) -> Unit
) {
    var sigStrokes by remember { mutableStateOf<List<List<Offset>>>(emptyList()) }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var inkColor by remember { mutableStateOf(Color(0xFF161922)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Draw E-Signature") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White)
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { start -> current = listOf(start) },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        current = current + change.position
                                    },
                                    onDragEnd = {
                                        if (current.size > 1) sigStrokes = sigStrokes + listOf(current)
                                        current = emptyList()
                                    },
                                    onDragCancel = { current = emptyList() }
                                )
                            }
                    ) {
                        val all = if (current.size > 1) sigStrokes + listOf(current) else sigStrokes
                        all.forEach { pts ->
                            val path = Path().apply {
                                moveTo(pts.first().x, pts.first().y)
                                for (i in 1 until pts.size) {
                                    val prev = pts[i - 1]
                                    val cur = pts[i]
                                    quadraticTo(prev.x, prev.y, (prev.x + cur.x) / 2f, (prev.y + cur.y) / 2f)
                                }
                            }
                            drawPath(
                                path = path,
                                color = inkColor,
                                style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(Color(0xFF161922), Color(0xFF1D4ED8), Color(0xFFB83232)).forEach { c ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .clickable { inkColor = c }
                            )
                        }
                    }
                    TextButton(onClick = { sigStrokes = emptyList(); current = emptyList() }) {
                        Text("Clear")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = sigStrokes.isNotEmpty(),
                onClick = {
                    val bmp = renderSignaturePadBitmap(sigStrokes, inkColor.toArgb())
                    onSave(bmp, "Signature ${SimpleDateFormat("HHmmss", Locale.getDefault()).format(Date())}")
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun renderSignaturePadBitmap(strokes: List<List<Offset>>, colorArgb: Int): Bitmap {
    val allPts = strokes.flatten()
    val minX = allPts.minOf { it.x } - 16f
    val maxX = allPts.maxOf { it.x } + 16f
    val minY = allPts.minOf { it.y } - 16f
    val maxY = allPts.maxOf { it.y } + 16f
    val w = (maxX - minX).roundToInt().coerceAtLeast(120)
    val h = (maxY - minY).roundToInt().coerceAtLeast(64)

    val out = Bitmap.createBitmap(w * 2, h * 2, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(out)
    canvas.drawColor(AndroidColor.TRANSPARENT)
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = colorArgb
        style = AndroidPaint.Style.STROKE
        strokeWidth = 10f
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
    }
    strokes.forEach { pts ->
        val p = AndroidPath().apply {
            moveTo((pts.first().x - minX) * 2f, (pts.first().y - minY) * 2f)
            for (i in 1 until pts.size) {
                val prev = pts[i - 1]
                val cur = pts[i]
                quadTo(
                    (prev.x - minX) * 2f,
                    (prev.y - minY) * 2f,
                    ((prev.x + cur.x) / 2f - minX) * 2f,
                    ((prev.y + cur.y) / 2f - minY) * 2f
                )
            }
        }
        canvas.drawPath(p, paint)
    }
    return out
}

private fun bakeAnnotationsToBitmap(
    source: Bitmap,
    strokes: List<DrawnPath>,
    signatures: List<PlacedSignature>,
    stamps: List<PlacedStamp>,
    watermark: UserWatermarkConfig
): Bitmap {
    val out = source.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = AndroidCanvas(out)
    val w = out.width
    val h = out.height

    strokes.forEach { st ->
        if (st.tool == MarkupToolMode.MOSAIC) {
            val block = (w / 48).coerceIn(10, 32)
            val brushR = ((st.widthFraction * w) / 2f).roundToInt().coerceAtLeast(12)
            st.pointsNorm.forEach { pt ->
                val cx = (pt.x * w).roundToInt()
                val cy = (pt.y * h).roundToInt()
                val left = (cx - brushR).coerceIn(0, w - 1)
                val right = (cx + brushR).coerceIn(0, w - 1)
                val top = (cy - brushR).coerceIn(0, h - 1)
                val bottom = (cy + brushR).coerceIn(0, h - 1)
                var by = top - (top % block)
                while (by <= bottom) {
                    var bx = left - (left % block)
                    while (bx <= right) {
                        val sx = (bx + block / 2).coerceIn(0, w - 1)
                        val sy = (by + block / 2).coerceIn(0, h - 1)
                        val sampleColor = out.getPixel(sx, sy)
                        val p = AndroidPaint().apply { color = sampleColor }
                        canvas.drawRect(
                            Rect(bx, by, (bx + block).coerceAtMost(w), (by + block).coerceAtMost(h)),
                            p
                        )
                        bx += block
                    }
                    by += block
                }
            }
        } else {
            val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                color = st.colorArgb
                alpha = if (st.tool == MarkupToolMode.HIGHLIGHTER) 96 else 255
                style = AndroidPaint.Style.STROKE
                strokeWidth = (st.widthFraction * w).coerceAtLeast(4f)
                strokeCap = AndroidPaint.Cap.ROUND
                strokeJoin = AndroidPaint.Join.ROUND
            }
            val p = AndroidPath().apply {
                val f = st.pointsNorm.first()
                moveTo(f.x * w, f.y * h)
                st.pointsNorm.drop(1).forEach { pt -> lineTo(pt.x * w, pt.y * h) }
            }
            canvas.drawPath(p, paint)
        }
    }

    signatures.forEach { sig ->
        val bmp = android.graphics.BitmapFactory.decodeFile(sig.pngPath)
        if (bmp != null) {
            val sw = sig.normW * w
            val sh = sw * (bmp.height.toFloat() / bmp.width.coerceAtLeast(1))
            val l = sig.normX * w - sw / 2f
            val t = sig.normY * h - sh / 2f
            canvas.drawBitmap(bmp, null, RectF(l, t, l + sw, t + sh), AndroidPaint(AndroidPaint.FILTER_BITMAP_FLAG))
            if (sig.includeDate) {
                val datePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                    color = AndroidColor.rgb(60, 68, 82)
                    textSize = (w * 0.018f).coerceAtLeast(18f)
                    typeface = Typeface.MONOSPACE
                }
                val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                canvas.drawText(dateStr, l, t + sh + datePaint.textSize * 1.2f, datePaint)
            }
            bmp.recycle()
        }
    }

    stamps.forEach { st ->
        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = st.colorArgb
            textSize = (w * 0.036f).coerceAtLeast(28f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = AndroidPaint.Align.CENTER
        }
        val tw = paint.measureText(st.text)
        val cx = st.normX * w
        val cy = st.normY * h
        val pad = paint.textSize * 0.45f
        val rect = RectF(cx - tw / 2f - pad, cy - paint.textSize - pad * 0.4f, cx + tw / 2f + pad, cy + pad * 0.7f)
        val boxPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = st.colorArgb
            style = AndroidPaint.Style.STROKE
            strokeWidth = (w * 0.005f).coerceAtLeast(4f)
        }
        canvas.drawRoundRect(rect, 10f, 10f, boxPaint)
        canvas.drawText(st.text, cx, cy, paint)
    }

    if (watermark.enabled && watermark.text.isNotBlank()) {
        com.opendoc.scanner.core.cv.OpenDocCvProcessor().drawUserWatermark(canvas, w, h, watermark)
    }
    return out
}
