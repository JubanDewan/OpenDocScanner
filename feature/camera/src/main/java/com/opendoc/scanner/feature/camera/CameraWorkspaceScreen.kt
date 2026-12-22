package com.opendoc.scanner.feature.camera

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.opendoc.scanner.core.cv.OpenDocCvProcessor
import com.opendoc.scanner.core.designsystem.components.OpenDocEmptyState
import com.opendoc.scanner.core.designsystem.components.OpenDocIconAction
import com.opendoc.scanner.core.designsystem.components.OpenDocPrimaryButton
import com.opendoc.scanner.core.designsystem.icons.OpenDocIcons
import com.opendoc.scanner.core.designsystem.theme.OpenDocMonoDataStyle
import com.opendoc.scanner.core.designsystem.theme.OpenDocTheme
import com.opendoc.scanner.core.model.CaptureMode
import com.opendoc.scanner.core.model.QuadPoints
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

@Composable
fun CameraWorkspaceScreen(
    initialMode: CaptureMode,
    cvProcessor: OpenDocCvProcessor,
    onCapturedBitmapsReady: suspend (CaptureMode, List<Bitmap>, String) -> Result<String>,
    onQrScanned: (format: String, value: String) -> Unit,
    onBack: () -> Unit,
    onOpenDocument: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens
    val scope = rememberCoroutineScope()

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    var activeMode by rememberSaveable { mutableStateOf(initialMode) }
    var flashOn by rememberSaveable { mutableStateOf(false) }
    var showGrid by rememberSaveable { mutableStateOf(true) }
    var autoCapture by rememberSaveable { mutableStateOf(false) }
    var liveQuad by remember { mutableStateOf<QuadPoints?>(null) }
    var quadConfidence by remember { mutableStateOf(0f) }
    var stableFrameStreak by remember { mutableIntStateOf(0) }
    var isCapturing by remember { mutableStateOf(false) }
    var capturedPages by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var timestampNote by rememberSaveable { mutableStateOf("") }
    var qrResult by remember { mutableStateOf<Pair<String, String>?>(null) }
    var captureError by remember { mutableStateOf<String?>(null) }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
    }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val zxingReader = remember { MultiFormatReader() }

    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    LaunchedEffect(flashOn, boundCamera) {
        boundCamera?.cameraControl?.enableTorch(flashOn)
    }

    val performCapture: () -> Unit = {
        if (!isCapturing) {
            isCapturing = true
            captureError = null
            val tmpFile = File(context.cacheDir, "cam_${System.currentTimeMillis()}.jpg")
            val outOpts = ImageCapture.OutputFileOptions.Builder(tmpFile).build()
            imageCapture.takePicture(
                outOpts,
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        scope.launch {
                            val bmp = withContext(Dispatchers.IO) {
                                decodeCapturedWithExif(tmpFile)
                            }
                            tmpFile.delete()
                            if (bmp == null) {
                                captureError = "Failed to decode camera frame."
                                isCapturing = false
                                return@launch
                            }
                            when (activeMode) {
                                CaptureMode.BATCH_DOC -> {
                                    capturedPages = capturedPages + bmp
                                    isCapturing = false
                                }
                                CaptureMode.ID_CARD -> {
                                    val updated = capturedPages + bmp
                                    if (updated.size >= 2) {
                                        val res = onCapturedBitmapsReady(activeMode, updated, timestampNote)
                                        isCapturing = false
                                        res.onSuccess(onOpenDocument)
                                            .onFailure { captureError = it.message }
                                    } else {
                                        capturedPages = updated
                                        isCapturing = false
                                    }
                                }
                                else -> {
                                    val res = onCapturedBitmapsReady(activeMode, listOf(bmp), timestampNote)
                                    isCapturing = false
                                    res.onSuccess(onOpenDocument)
                                        .onFailure { captureError = it.message }
                                }
                            }
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        tmpFile.delete()
                        captureError = exception.message ?: "Capture failed."
                        isCapturing = false
                    }
                }
            )
        }
    }

    if (!hasPermission) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(colors.surfaceCanvas)
                .statusBarsPadding()
                .padding(dimens.spaceLg),
            verticalArrangement = Arrangement.Center
        ) {
            OpenDocEmptyState(
                icon = OpenDocIcons.Scan,
                title = "Camera access required",
                explanation = "OpenDoc Scanner uses your device camera locally to detect page borders and capture full-resolution scans.",
                actionLabel = "Grant camera access",
                onAction = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                secondaryActionLabel = "Go back",
                onSecondaryAction = onBack
            )
        }
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    val provider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    @Suppress("DEPRECATION")
                    val analysis = ImageAnalysis.Builder()
                        .setTargetResolution(Size(640, 480))
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()

                    var lastAnalyzedMs = 0L
                    var previousQuad: QuadPoints? = null

                    analysis.setAnalyzer(analysisExecutor) { proxy ->
                        val now = System.currentTimeMillis()
                        if (now - lastAnalyzedMs < 180L) {
                            proxy.close()
                            return@setAnalyzer
                        }
                        lastAnalyzedMs = now

                        if (activeMode == CaptureMode.QR_BARCODE) {
                            decodeBarcodeFromProxy(proxy, zxingReader)?.let { (fmt, raw) ->
                                qrResult = fmt to raw
                                onQrScanned(fmt, raw)
                            }
                        } else {
                            val bmp = imageProxyToSmallBitmap(proxy)
                            if (bmp != null) {
                                val res = runCatching {
                                    val arr = com.opendoc.scanner.core.cv.NativeCvEngine.nativeDetectQuad(bmp)
                                    QuadPoints.fromFloatArray(arr) to arr.getOrElse(8) { 0f }
                                }.getOrNull()
                                bmp.recycle()
                                if (res != null) {
                                    val (q, conf) = res
                                    liveQuad = if (conf > 0.15f) q else null
                                    quadConfidence = conf
                                    if (autoCapture && conf > 0.25f && previousQuad != null && isQuadStable(previousQuad!!, q)) {
                                        stableFrameStreak++
                                        if (stableFrameStreak >= 4 && !isCapturing) {
                                            stableFrameStreak = 0
                                            ContextCompat.getMainExecutor(ctx).execute { performCapture() }
                                        }
                                    } else {
                                        stableFrameStreak = 0
                                    }
                                    previousQuad = q
                                }
                            }
                        }
                        proxy.close()
                    }

                    runCatching {
                        provider.unbindAll()
                        boundCamera = provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageCapture,
                            analysis
                        )
                    }.onFailure { err ->
                        captureError = err.message ?: "Camera unavailable on this device."
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            }
        )

        // Live optical guide overlay (rule-of-thirds grid, book spine, ID card frame, or real-time 4-corner quad).
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (showGrid) {
                val gColor = Color.White.copy(alpha = 0.26f)
                drawLine(gColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), 1.5f)
                drawLine(gColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), 1.5f)
                drawLine(gColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), 1.5f)
                drawLine(gColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), 1.5f)
            }

            when (activeMode) {
                CaptureMode.BOOK -> {
                    drawLine(
                        color = colors.accentFocal,
                        start = Offset(size.width / 2f, size.height * 0.14f),
                        end = Offset(size.width / 2f, size.height * 0.80f),
                        strokeWidth = 4f
                    )
                }
                CaptureMode.ID_CARD -> {
                    val cardW = size.width * 0.84f
                    val cardH = cardW / 1.586f
                    val l = (size.width - cardW) / 2f
                    val t = (size.height - cardH) / 2.2f
                    drawRect(
                        color = colors.accentFocal,
                        topLeft = Offset(l, t),
                        size = androidx.compose.ui.geometry.Size(cardW, cardH),
                        style = Stroke(width = 4f)
                    )
                }
                CaptureMode.QR_BARCODE -> {
                    val box = size.width * 0.66f
                    val l = (size.width - box) / 2f
                    val t = (size.height - box) / 2.3f
                    drawRect(
                        color = colors.statusSuccess,
                        topLeft = Offset(l, t),
                        size = androidx.compose.ui.geometry.Size(box, box),
                        style = Stroke(width = 4f)
                    )
                }
                else -> {
                    liveQuad?.let { q ->
                        val p0 = Offset(q.topLeft.x * size.width, q.topLeft.y * size.height)
                        val p1 = Offset(q.topRight.x * size.width, q.topRight.y * size.height)
                        val p2 = Offset(q.bottomRight.x * size.width, q.bottomRight.y * size.height)
                        val p3 = Offset(q.bottomLeft.x * size.width, q.bottomLeft.y * size.height)
                        val path = Path().apply {
                            moveTo(p0.x, p0.y)
                            lineTo(p1.x, p1.y)
                            lineTo(p2.x, p2.y)
                            lineTo(p3.x, p3.y)
                            close()
                        }
                        val strokeColor = if (quadConfidence > 0.35f) colors.statusSuccess else colors.accentFocal
                        drawPath(path, color = strokeColor.copy(alpha = 0.16f))
                        drawPath(
                            path,
                            color = strokeColor,
                            style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        listOf(p0, p1, p2, p3).forEach { pt ->
                            drawCircle(color = strokeColor, radius = 10f, center = pt)
                        }
                    }
                }
            }
        }

        // Top floating camera controls.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = dimens.spaceMd, vertical = dimens.spaceSm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                OpenDocIconAction(
                    icon = OpenDocIcons.Close,
                    contentDescription = "Close camera",
                    tint = Color.White,
                    onClick = onBack
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CameraTogglePill(
                    label = if (flashOn) "Flash On" else "Flash Off",
                    active = flashOn,
                    onClick = { flashOn = !flashOn }
                )
                CameraTogglePill(
                    label = if (showGrid) "Grid On" else "Grid Off",
                    active = showGrid,
                    onClick = { showGrid = !showGrid }
                )
                CameraTogglePill(
                    label = if (autoCapture) "Auto On" else "Manual",
                    active = autoCapture,
                    onClick = { autoCapture = !autoCapture }
                )
            }
        }

        // Mode prompt / QR detected banner / Timestamp note input.
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.72f))
                .navigationBarsPadding()
                .padding(bottom = dimens.spaceMd, top = dimens.spaceSm),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!captureError.isNullOrBlank()) {
                Text(
                    text = captureError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.statusDanger,
                    modifier = Modifier.padding(horizontal = dimens.spaceLg, vertical = 4.dp)
                )
            }

            if (activeMode == CaptureMode.ID_CARD) {
                Text(
                    text = if (capturedPages.isEmpty()) "Step 1 of 2: Align FRONT side of ID card" else "Step 2 of 2: Flip and align BACK side",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            } else if (activeMode == CaptureMode.TIMESTAMP) {
                val stamp = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date()) }
                OutlinedTextField(
                    value = timestampNote,
                    onValueChange = { timestampNote = it },
                    placeholder = { Text("Field note (stamp: $stamp)", color = Color.White.copy(alpha = 0.65f)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = dimens.spaceLg, vertical = 4.dp)
                )
            } else if (activeMode == CaptureMode.QR_BARCODE && qrResult != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = dimens.spaceLg, vertical = 6.dp),
                    shape = RoundedCornerShape(dimens.radiusCard),
                    color = colors.surfaceCard
                ) {
                    Column(modifier = Modifier.padding(dimens.spaceMd)) {
                        Text(
                            text = "Detected ${qrResult!!.first}",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.brandPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = qrResult!!.second,
                            style = OpenDocMonoDataStyle,
                            color = colors.onSurface
                        )
                    }
                }
            }

            // Capture mode selector strip.
            LazyRow(
                contentPadding = PaddingValues(horizontal = dimens.spaceLg, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(CaptureMode.entries) { mode ->
                    val selected = mode == activeMode
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(dimens.radiusControl))
                            .clickable(role = Role.Tab) {
                                activeMode = mode
                                capturedPages = emptyList()
                                qrResult = null
                            },
                        shape = RoundedCornerShape(dimens.radiusControl),
                        color = if (selected) colors.accentFocal else Color.White.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = mode.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(dimens.spaceSm))

            // Shutter row + Batch Done control.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dimens.spaceXl),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(modifier = Modifier.width(84.dp), contentAlignment = Alignment.CenterStart) {
                    if (capturedPages.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(dimens.radiusControl),
                            color = Color.White.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "${capturedPages.size} pg",
                                style = OpenDocMonoDataStyle,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .border(4.dp, Color.White, CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(if (isCapturing) Color.Gray else colors.accentFocal)
                        .clickable(enabled = !isCapturing && activeMode != CaptureMode.QR_BARCODE, onClick = performCapture)
                )

                Box(modifier = Modifier.width(84.dp), contentAlignment = Alignment.CenterEnd) {
                    if (activeMode == CaptureMode.BATCH_DOC && capturedPages.isNotEmpty()) {
                        OpenDocPrimaryButton(
                            label = "Done",
                            onClick = {
                                scope.launch {
                                    isCapturing = true
                                    val res = onCapturedBitmapsReady(activeMode, capturedPages, timestampNote)
                                    isCapturing = false
                                    res.onSuccess(onOpenDocument)
                                        .onFailure { captureError = it.message }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraTogglePill(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val colors = OpenDocTheme.colors
    Surface(
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (active) colors.accentFocal else Color.Black.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f))
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
    }
}

private fun isQuadStable(a: QuadPoints, b: QuadPoints): Boolean {
    val eps = 0.025f
    return abs(a.topLeft.x - b.topLeft.x) < eps &&
        abs(a.topLeft.y - b.topLeft.y) < eps &&
        abs(a.bottomRight.x - b.bottomRight.x) < eps &&
        abs(a.bottomRight.y - b.bottomRight.y) < eps
}

private fun decodeCapturedWithExif(file: File): Bitmap? {
    val raw = BitmapFactory.decodeFile(
        file.absolutePath,
        BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
    ) ?: return null
    val exif = runCatching {
        androidx.exifinterface.media.ExifInterface(file.absolutePath)
            .getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, 1)
    }.getOrDefault(1)
    val matrix = Matrix()
    when (exif) {
        androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        else -> return raw
    }
    val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    if (rotated !== raw) raw.recycle()
    return rotated
}

private fun imageProxyToSmallBitmap(proxy: ImageProxy): Bitmap? {
    val yPlane = proxy.planes.firstOrNull() ?: return null
    val w = proxy.width
    val h = proxy.height
    val step = 4
    val outW = (w / step).coerceAtLeast(16)
    val outH = (h / step).coerceAtLeast(16)
    val buf = yPlane.buffer
    val rowStride = yPlane.rowStride
    val pixels = IntArray(outW * outH)
    for (y in 0 until outH) {
        val sy = (y * step).coerceAtMost(h - 1)
        for (x in 0 until outW) {
            val sx = (x * step).coerceAtMost(w - 1)
            val luma = buf.get(sy * rowStride + sx).toInt() and 0xFF
            pixels[y * outW + x] = (0xFF shl 24) or (luma shl 16) or (luma shl 8) or luma
        }
    }
    val bmp = Bitmap.createBitmap(pixels, outW, outH, Bitmap.Config.ARGB_8888)
    val rot = proxy.imageInfo.rotationDegrees
    if (rot == 0) return bmp
    val m = Matrix().apply { postRotate(rot.toFloat()) }
    val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, false)
    bmp.recycle()
    return rotated
}

private fun decodeBarcodeFromProxy(proxy: ImageProxy, reader: MultiFormatReader): Pair<String, String>? {
    val plane = proxy.planes.firstOrNull() ?: return null
    val bytes = ByteArray(plane.buffer.remaining())
    plane.buffer.get(bytes)
    val source = PlanarYUVLuminanceSource(
        bytes,
        plane.rowStride,
        proxy.height,
        0,
        0,
        proxy.width,
        proxy.height,
        false
    )
    return runCatching {
        val result = reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))
        result.barcodeFormat.name to result.text
    }.getOrNull().also { reader.reset() }
}
