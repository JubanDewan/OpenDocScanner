package com.opendoc.scanner.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.opendoc.scanner.core.designsystem.components.OpenDocPrimaryButton
import com.opendoc.scanner.core.designsystem.components.OpenDocSecondaryButton
import com.opendoc.scanner.core.designsystem.theme.OpenDocMonoDataStyle
import com.opendoc.scanner.core.designsystem.theme.OpenDocTheme
import kotlin.math.min
import kotlin.math.roundToInt

private data class EraseStroke(
    val pointsNorm: List<Offset>,
    val brushFraction: Float
)

@Composable
fun SmartErasePanel(
    pageBitmap: Bitmap,
    isProcessing: Boolean,
    onApplyEraseMask: (Bitmap) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens
    val imageBitmap = remember(pageBitmap) { pageBitmap.asImageBitmap() }

    var strokes by remember(pageBitmap) { mutableStateOf<List<EraseStroke>>(emptyList()) }
    var activePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var brushSizePx by remember { mutableFloatStateOf(36f) }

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
                    .pointerInput(pageBitmap, drawW, drawH, brushSizePx) {
                        detectDragGestures(
                            onDragStart = { start ->
                                activePoints = listOf(toNorm(start))
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                activePoints = activePoints + toNorm(change.position)
                            },
                            onDragEnd = {
                                if (activePoints.isNotEmpty()) {
                                    strokes = strokes + EraseStroke(activePoints, brushSizePx / drawW.coerceAtLeast(1f))
                                    activePoints = emptyList()
                                }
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

                val allStrokes = if (activePoints.isNotEmpty()) {
                    strokes + EraseStroke(activePoints, brushSizePx / drawW.coerceAtLeast(1f))
                } else {
                    strokes
                }

                allStrokes.forEach { stroke ->
                    if (stroke.pointsNorm.size == 1) {
                        val p = stroke.pointsNorm.first()
                        drawCircle(
                            color = colors.accentFocal.copy(alpha = 0.55f),
                            radius = (stroke.brushFraction * drawW) / 2f,
                            center = Offset(offsetX + p.x * drawW, offsetY + p.y * drawH)
                        )
                    } else if (stroke.pointsNorm.size > 1) {
                        val path = Path().apply {
                            val f = stroke.pointsNorm.first()
                            moveTo(offsetX + f.x * drawW, offsetY + f.y * drawH)
                            stroke.pointsNorm.drop(1).forEach { pt ->
                                lineTo(offsetX + pt.x * drawW, offsetY + pt.y * drawH)
                            }
                        }
                        drawPath(
                            path = path,
                            color = colors.accentFocal.copy(alpha = 0.55f),
                            style = Stroke(
                                width = stroke.brushFraction * drawW,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceCard)
                .padding(dimens.spaceMd)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Brush", style = MaterialTheme.typography.labelMedium, color = colors.onSurface)
                Slider(
                    value = brushSizePx,
                    onValueChange = { brushSizePx = it },
                    valueRange = 14f..84f,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = dimens.spaceSm)
                )
                Text("${brushSizePx.roundToInt()}px", style = OpenDocMonoDataStyle, color = colors.onSurfaceMuted)
                TextButton(
                    enabled = strokes.isNotEmpty(),
                    onClick = { strokes = strokes.dropLast(1) }
                ) { Text("Undo") }
                TextButton(
                    enabled = strokes.isNotEmpty(),
                    onClick = { strokes = emptyList() }
                ) { Text("Clear") }
            }

            Spacer(modifier = Modifier.height(dimens.spaceSm))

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
                    label = "Erase Marks",
                    enabled = strokes.isNotEmpty(),
                    loading = isProcessing,
                    onClick = {
                        val mask = renderEraseMaskBitmap(pageBitmap.width, pageBitmap.height, strokes)
                        onApplyEraseMask(mask)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private fun renderEraseMaskBitmap(width: Int, height: Int, strokes: List<EraseStroke>): Bitmap {
    val mask = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(mask)
    canvas.drawColor(AndroidColor.TRANSPARENT)

    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = AndroidPaint.Style.STROKE
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
    }
    strokes.forEach { stroke ->
        paint.strokeWidth = (stroke.brushFraction * width).coerceAtLeast(6f)
        if (stroke.pointsNorm.size == 1) {
            val pt = stroke.pointsNorm.first()
            paint.style = AndroidPaint.Style.FILL
            canvas.drawCircle(pt.x * width, pt.y * height, paint.strokeWidth / 2f, paint)
            paint.style = AndroidPaint.Style.STROKE
        } else if (stroke.pointsNorm.size > 1) {
            val p = AndroidPath().apply {
                val f = stroke.pointsNorm.first()
                moveTo(f.x * width, f.y * height)
                stroke.pointsNorm.drop(1).forEach { pt ->
                    lineTo(pt.x * width, pt.y * height)
                }
            }
            canvas.drawPath(p, paint)
        }
    }
    return mask
}
