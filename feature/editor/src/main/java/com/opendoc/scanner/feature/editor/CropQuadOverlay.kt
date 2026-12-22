package com.opendoc.scanner.feature.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.opendoc.scanner.core.designsystem.components.OpenDocPrimaryButton
import com.opendoc.scanner.core.designsystem.components.OpenDocSecondaryButton
import com.opendoc.scanner.core.designsystem.theme.OpenDocMonoDataStyle
import com.opendoc.scanner.core.designsystem.theme.OpenDocTheme
import com.opendoc.scanner.core.model.Point2D
import com.opendoc.scanner.core.model.QuadPoints
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun CropQuadPanel(
    rawBitmap: Bitmap,
    initialQuad: QuadPoints,
    initialRotation: Int,
    initialFineAngle: Float,
    onAutoDetect: () -> Unit,
    onApplyCrop: (QuadPoints, Int, Float) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens

    var quad by remember(initialQuad) { mutableStateOf(initialQuad) }
    var rotation by remember(initialRotation) { mutableIntStateOf(initialRotation) }
    var fineAngle by remember(initialFineAngle) { mutableStateOf(initialFineAngle) }
    var activeHandle by remember { mutableIntStateOf(-1) }
    val imageBitmap = remember(rawBitmap) { rawBitmap.asImageBitmap() }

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
            val scale = min(maxW / rawBitmap.width, maxH / rawBitmap.height)
            val drawW = rawBitmap.width * scale
            val drawH = rawBitmap.height * scale
            val offsetX = (maxW - drawW) / 2f
            val offsetY = (maxH - drawH) / 2f

            fun toScreen(pt: Point2D): Offset = Offset(
                offsetX + pt.x * drawW,
                offsetY + pt.y * drawH
            )

            fun toNorm(pos: Offset): Point2D = Point2D(
                ((pos.x - offsetX) / drawW).coerceIn(0f, 1f),
                ((pos.y - offsetY) / drawH).coerceIn(0f, 1f)
            )

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(rawBitmap, drawW, drawH) {
                        detectDragGestures(
                            onDragStart = { start ->
                                val corners = listOf(
                                    toScreen(quad.topLeft),
                                    toScreen(quad.topRight),
                                    toScreen(quad.bottomRight),
                                    toScreen(quad.bottomLeft)
                                )
                                var bestIdx = -1
                                var bestDist = 84f
                                corners.forEachIndexed { idx, c ->
                                    val d = hypot(start.x - c.x, start.y - c.y)
                                    if (d < bestDist) {
                                        bestDist = d
                                        bestIdx = idx
                                    }
                                }
                                activeHandle = bestIdx
                            },
                            onDragEnd = { activeHandle = -1 },
                            onDragCancel = { activeHandle = -1 },
                            onDrag = { change, _ ->
                                if (activeHandle in 0..3) {
                                    change.consume()
                                    val p = toNorm(change.position)
                                    quad = when (activeHandle) {
                                        0 -> quad.copy(topLeft = p)
                                        1 -> quad.copy(topRight = p)
                                        2 -> quad.copy(bottomRight = p)
                                        else -> quad.copy(bottomLeft = p)
                                    }
                                }
                            }
                        )
                    }
            ) {
                drawImage(
                    image = imageBitmap,
                    dstOffset = IntOffset(offsetX.roundToInt(), offsetY.roundToInt()),
                    dstSize = IntSize(drawW.roundToInt(), drawH.roundToInt())
                )

                val pts = listOf(
                    toScreen(quad.topLeft),
                    toScreen(quad.topRight),
                    toScreen(quad.bottomRight),
                    toScreen(quad.bottomLeft)
                )

                val poly = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    lineTo(pts[1].x, pts[1].y)
                    lineTo(pts[2].x, pts[2].y)
                    lineTo(pts[3].x, pts[3].y)
                    close()
                }
                drawPath(poly, color = colors.accentFocal.copy(alpha = 0.14f))
                drawPath(poly, color = colors.accentFocal, style = Stroke(width = 4.5f))

                pts.forEachIndexed { idx, pt ->
                    val isDragging = idx == activeHandle
                    drawCircle(
                        color = if (isDragging) colors.accentFocal else Color.White,
                        radius = if (isDragging) 18f else 14f,
                        center = pt
                    )
                    drawCircle(
                        color = colors.brandPrimary,
                        radius = if (isDragging) 18f else 14f,
                        center = pt,
                        style = Stroke(width = 3.5f)
                    )
                }

                // Live 2.2x Magnifier Loupe in top-left/top-right while dragging a corner handle.
                if (activeHandle in 0..3) {
                    val normPt = when (activeHandle) {
                        0 -> quad.topLeft
                        1 -> quad.topRight
                        2 -> quad.bottomRight
                        else -> quad.bottomLeft
                    }
                    val loupeRadius = 68f
                    val loupeCenter = if (normPt.x < 0.5f) {
                        Offset(size.width - loupeRadius - 20f, loupeRadius + 20f)
                    } else {
                        Offset(loupeRadius + 20f, loupeRadius + 20f)
                    }
                    val srcRadiusPx = (min(rawBitmap.width, rawBitmap.height) * 0.08f).roundToInt().coerceAtLeast(24)
                    val srcCx = (normPt.x * rawBitmap.width).roundToInt()
                    val srcCy = (normPt.y * rawBitmap.height).roundToInt()
                    val srcL = (srcCx - srcRadiusPx).coerceIn(0, (rawBitmap.width - 2).coerceAtLeast(0))
                    val srcT = (srcCy - srcRadiusPx).coerceIn(0, (rawBitmap.height - 2).coerceAtLeast(0))
                    val srcW = (srcRadiusPx * 2).coerceAtMost(rawBitmap.width - srcL).coerceAtLeast(1)
                    val srcH = (srcRadiusPx * 2).coerceAtMost(rawBitmap.height - srcT).coerceAtLeast(1)

                    val circleClip = Path().apply {
                        addOval(
                            androidx.compose.ui.geometry.Rect(
                                loupeCenter.x - loupeRadius,
                                loupeCenter.y - loupeRadius,
                                loupeCenter.x + loupeRadius,
                                loupeCenter.y + loupeRadius
                            )
                        )
                    }
                    clipPath(circleClip) {
                        drawImage(
                            image = imageBitmap,
                            srcOffset = IntOffset(srcL, srcT),
                            srcSize = IntSize(srcW, srcH),
                            dstOffset = IntOffset(
                                (loupeCenter.x - loupeRadius).roundToInt(),
                                (loupeCenter.y - loupeRadius).roundToInt()
                            ),
                            dstSize = IntSize((loupeRadius * 2).roundToInt(), (loupeRadius * 2).roundToInt())
                        )
                        drawLine(
                            color = colors.accentFocal,
                            start = Offset(loupeCenter.x - 16f, loupeCenter.y),
                            end = Offset(loupeCenter.x + 16f, loupeCenter.y),
                            strokeWidth = 2.5f
                        )
                        drawLine(
                            color = colors.accentFocal,
                            start = Offset(loupeCenter.x, loupeCenter.y - 16f),
                            end = Offset(loupeCenter.x, loupeCenter.y + 16f),
                            strokeWidth = 2.5f
                        )
                    }
                    drawCircle(
                        color = Color.White,
                        radius = loupeRadius,
                        center = loupeCenter,
                        style = Stroke(width = 4f)
                    )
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
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onAutoDetect) { Text("Auto Detect") }
                TextButton(onClick = { quad = QuadPoints.FULL_FRAME }) { Text("Full Frame") }
                TextButton(onClick = { rotation = (rotation + 90) % 360 }) { Text("Rotate ${rotation} deg") }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Deskew",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurface
                )
                Slider(
                    value = fineAngle,
                    onValueChange = { fineAngle = it },
                    valueRange = -45f..45f,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = dimens.spaceSm)
                )
                Text(
                    text = "${fineAngle.roundToInt()}°",
                    style = OpenDocMonoDataStyle,
                    color = colors.onSurfaceMuted
                )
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
                    label = "Apply Crop",
                    onClick = { onApplyCrop(quad, rotation, fineAngle) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
