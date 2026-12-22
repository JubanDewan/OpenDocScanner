package com.opendoc.scanner.feature.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.opendoc.scanner.core.cv.OpenDocCvProcessor
import com.opendoc.scanner.core.database.OpenDocRepository
import com.opendoc.scanner.core.designsystem.components.OpenDocErrorBanner
import com.opendoc.scanner.core.designsystem.components.OpenDocPrimaryButton
import com.opendoc.scanner.core.designsystem.components.OpenDocSecondaryButton
import com.opendoc.scanner.core.designsystem.components.OpenDocSectionHeader
import com.opendoc.scanner.core.designsystem.components.OpenDocTopBar
import com.opendoc.scanner.core.designsystem.icons.OpenDocIcons
import com.opendoc.scanner.core.designsystem.theme.OpenDocMonoDataStyle
import com.opendoc.scanner.core.designsystem.theme.OpenDocTheme
import com.opendoc.scanner.core.model.IdPhotoPreset
import com.opendoc.scanner.core.model.Point2D
import com.opendoc.scanner.core.ocr.OfflineOcrEngine
import com.opendoc.scanner.core.ocr.ParsedReceipt
import com.opendoc.scanner.core.ocr.StructuredDocumentParsers
import com.opendoc.scanner.core.office.OfficeExportEngine
import com.opendoc.scanner.core.pdf.AndroidPrintHelper
import com.opendoc.scanner.core.pdf.PdfTemplateGenerator
import com.opendoc.scanner.core.pdf.PrintableTemplateKind
import com.opendoc.scanner.core.storage.LocalFileVault
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun SpecializedToolScreen(
    toolId: String,
    repository: OpenDocRepository,
    vault: LocalFileVault,
    cvProcessor: OpenDocCvProcessor,
    ocrEngine: OfflineOcrEngine,
    officeEngine: OfficeExportEngine,
    templateGenerator: PdfTemplateGenerator,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var outputBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Tool-specific states
    var idPreset by remember { mutableStateOf(IdPhotoPreset.STANDARD_PRESETS[1]) }
    var idBgColor by remember { mutableIntStateOf(AndroidColor.WHITE) }
    var countPoints by remember { mutableStateOf<List<Point2D>>(emptyList()) }
    var tableRows by remember { mutableStateOf<List<List<String>>>(emptyList()) }
    var parsedReceipt by remember { mutableStateOf<ParsedReceipt?>(null) }
    var formulaLatex by remember { mutableStateOf("") }
    var showOriginalCompare by remember { mutableStateOf(false) }

    // QR Generator & history
    val qrHistory by repository.observeQrHistory().collectAsState(initial = emptyList())
    var qrInputText by remember { mutableStateOf("") }
    var qrPreviewBmp by remember { mutableStateOf<Bitmap?>(null) }

    // Templates
    var templateKind by remember { mutableStateOf(PrintableTemplateKind.RESUME_MINIMAL) }
    var tplHeading by remember { mutableStateOf("") }
    var tplSubheading by remember { mutableStateOf("") }
    var tplBody by remember { mutableStateOf("") }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isBusy = true
                errorMsg = null
                statusMsg = null
                runCatching {
                    val tmp = vault.newExportFile("tool_src", "jpg")
                    val bmp = vault.importImageFromUri(uri, tmp, 1800) ?: error("Could not decode image.")
                    tmp.delete()
                    sourceBitmap = bmp
                    when (toolId) {
                        "id_photo" -> {
                            outputBitmap = cvProcessor.createIdPhoto(bmp, idPreset, idBgColor)
                            statusMsg = "Generated ${idPreset.label} portrait locally."
                        }
                        "count" -> {
                            countPoints = cvProcessor.detectObjectsCount(bmp)
                            statusMsg = "Detected ${countPoints.size} items. Tap image to add or remove markers."
                        }
                        "to_excel", "table" -> {
                            val grid = cvProcessor.detectTableGrid(bmp)
                            tableRows = ocrEngine.recognizeTableCells(bmp, grid.rowSplits, grid.colSplits)
                            statusMsg = "Detected ${tableRows.size} rows via local grid + Tesseract OCR."
                        }
                        "receipt" -> {
                            val ocr = ocrEngine.recognizeBitmap(bmp)
                            parsedReceipt = StructuredDocumentParsers.parseReceipt(ocr.fullText)
                            statusMsg = "Parsed receipt locally (${parsedReceipt?.items?.size ?: 0} items)."
                        }
                        "formula" -> {
                            val ocr = ocrEngine.recognizeBitmap(bmp, "eng")
                            formulaLatex = StructuredDocumentParsers.normalizeFormulaToLatex(ocr.fullText)
                            statusMsg = "Extracted math expression into editable LaTeX."
                        }
                        "restore" -> {
                            outputBitmap = cvProcessor.restorePhoto(bmp)
                            statusMsg = "Photo restored locally (speckle repair + bilateral denoise + white balance)."
                        }
                    }
                }.onFailure { errorMsg = it.message ?: "Processing failed." }
                isBusy = false
            }
        }
    }

    val title = when (toolId) {
        "id_photo" -> "ID Photo Maker"
        "count" -> "CountCam Object Counter"
        "to_excel", "table" -> "Scan to Excel (Table)"
        "receipt" -> "Receipt & Invoice Parser"
        "formula" -> "Formula Capture & Editor"
        "restore" -> "Restore Old Photo"
        "qr" -> "QR & Barcode Studio"
        "templates" -> "Printable PDF Templates"
        else -> "Document Utility"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceCanvas)
    ) {
        OpenDocTopBar(
            title = title,
            subtitle = "100% offline, unlimited exports",
            navigationIcon = OpenDocIcons.Back,
            navigationDescription = "Back",
            onNavigationClick = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(dimens.spaceLg),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceMd)
        ) {
            if (!errorMsg.isNullOrBlank()) {
                item { OpenDocErrorBanner(errorMsg!!, "Dismiss", onRecover = { errorMsg = null }) }
            }
            if (!statusMsg.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(dimens.radiusCard),
                        color = colors.statusSuccessContainer
                    ) {
                        Text(
                            statusMsg!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.statusSuccess,
                            modifier = Modifier.padding(dimens.spaceMd)
                        )
                    }
                }
            }

            when (toolId) {
                "qr" -> {
                    item { OpenDocSectionHeader(title = "Generate Offline QR Code") }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceSm)) {
                            OutlinedTextField(
                                value = qrInputText,
                                onValueChange = { qrInputText = it },
                                label = { Text("URL, Wi-Fi string, or text") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OpenDocPrimaryButton(
                                label = "Generate QR Code",
                                enabled = qrInputText.isNotBlank(),
                                onClick = {
                                    qrPreviewBmp = generateQrBitmap(qrInputText.trim(), 720)
                                    scope.launch {
                                        repository.addQrHistory("QR_GENERATED", qrInputText.trim(), "Generated")
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            qrPreviewBmp?.let { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Generated QR code",
                                    modifier = Modifier
                                        .size(220.dp)
                                        .align(Alignment.CenterHorizontally)
                                )
                                OpenDocSecondaryButton(
                                    label = "Save QR PNG to Gallery",
                                    onClick = {
                                        scope.launch {
                                            vault.saveImageToGallery(bmp, "OpenDoc_QR_${System.currentTimeMillis()}", true)
                                            statusMsg = "Saved QR code PNG to Gallery/OpenDocScanner."
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    if (qrHistory.isNotEmpty()) {
                        item { OpenDocSectionHeader(title = "Scan & Generation History") }
                        items(qrHistory, key = { it.id }) { rec ->
                            Surface(
                                shape = RoundedCornerShape(dimens.radiusCard),
                                color = colors.surfaceCard,
                                border = BorderStroke(dimens.hairlineBorder, colors.outlineSubtle)
                            ) {
                                Column(modifier = Modifier.padding(dimens.spaceMd)) {
                                    Text("${rec.format}  |  ${rec.category}", style = OpenDocMonoDataStyle, color = colors.brandPrimary)
                                    Spacer(Modifier.height(4.dp))
                                    Text(rec.rawValue, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                                }
                            }
                        }
                    }
                }

                "templates" -> {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(PrintableTemplateKind.entries) { kind ->
                                FilterChip(
                                    selected = kind == templateKind,
                                    onClick = { templateKind = kind },
                                    label = { Text(kind.displayName) }
                                )
                            }
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceSm)) {
                            OutlinedTextField(
                                value = tplHeading,
                                onValueChange = { tplHeading = it },
                                label = { Text("Heading / Name") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = tplSubheading,
                                onValueChange = { tplSubheading = it },
                                label = { Text("Subtitle / Role / Client") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = tplBody,
                                onValueChange = { tplBody = it },
                                label = { Text("Details / Notes (optional)") },
                                minLines = 4,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSm)) {
                                OpenDocPrimaryButton(
                                    label = "Save Clean PDF",
                                    loading = isBusy,
                                    onClick = {
                                        scope.launch {
                                            isBusy = true
                                            runCatching {
                                                val file = templateGenerator.generateTemplatePdf(
                                                    kind = templateKind,
                                                    heading = tplHeading,
                                                    subheading = tplSubheading,
                                                    bodyNotes = tplBody,
                                                    outputFile = vault.newExportFile(templateKind.name, "pdf")
                                                )
                                                vault.saveFileToDownloads(file, file.name, "application/pdf")
                                                statusMsg = "Saved printable PDF ${file.name} to Downloads."
                                            }.onFailure { errorMsg = it.message }
                                            isBusy = false
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                OpenDocSecondaryButton(
                                    label = "Print",
                                    icon = OpenDocIcons.Print,
                                    onClick = {
                                        scope.launch {
                                            runCatching {
                                                val file = templateGenerator.generateTemplatePdf(
                                                    kind = templateKind,
                                                    heading = tplHeading,
                                                    subheading = tplSubheading,
                                                    bodyNotes = tplBody,
                                                    outputFile = vault.newExportFile(templateKind.name, "pdf")
                                                )
                                                AndroidPrintHelper.printPdfFile(context, file, templateKind.displayName)
                                            }.onFailure { errorMsg = it.message }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                else -> {
                    // Image-driven specialized tools (ID Photo, CountCam, Table, Receipt, Formula, Restore)
                    item {
                        OpenDocPrimaryButton(
                            label = if (sourceBitmap == null) "Select Photo from Gallery" else "Pick Another Photo",
                            loading = isBusy,
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (toolId == "id_photo") {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(IdPhotoPreset.STANDARD_PRESETS) { preset ->
                                        FilterChip(
                                            selected = preset.id == idPreset.id,
                                            onClick = {
                                                idPreset = preset
                                                sourceBitmap?.let { src ->
                                                    scope.launch {
                                                        isBusy = true
                                                        outputBitmap = cvProcessor.createIdPhoto(src, preset, idBgColor)
                                                        isBusy = false
                                                    }
                                                }
                                            },
                                            label = { Text(preset.label) }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(
                                        "White" to AndroidColor.WHITE,
                                        "Blue" to AndroidColor.rgb(44, 117, 212),
                                        "Red" to AndroidColor.rgb(198, 40, 40),
                                        "Gray" to AndroidColor.rgb(225, 228, 232)
                                    ).forEach { (label, argb) ->
                                        FilterChip(
                                            selected = idBgColor == argb,
                                            onClick = {
                                                idBgColor = argb
                                                sourceBitmap?.let { src ->
                                                    scope.launch {
                                                        isBusy = true
                                                        outputBitmap = cvProcessor.createIdPhoto(src, idPreset, argb)
                                                        isBusy = false
                                                    }
                                                }
                                            },
                                            label = { Text(label) }
                                        )
                                    }
                                }
                                outputBitmap?.let { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "ID photo result",
                                        modifier = Modifier
                                            .fillMaxWidth(0.55f)
                                            .aspectRatio(bmp.width.toFloat() / bmp.height.coerceAtLeast(1))
                                            .align(Alignment.CenterHorizontally)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSm)) {
                                        OpenDocPrimaryButton(
                                            label = "Save Single Photo",
                                            onClick = {
                                                scope.launch {
                                                    vault.saveImageToGallery(bmp, "IDPhoto_${idPreset.id}", false)
                                                    statusMsg = "Saved ${idPreset.label} to Gallery/OpenDocScanner."
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        OpenDocSecondaryButton(
                                            label = "Save 6-Up Sheet",
                                            onClick = {
                                                scope.launch {
                                                    val sheet = cvProcessor.renderCollageSheet(List(6) { bmp }, gridColumns = 3)
                                                    vault.saveImageToGallery(sheet, "IDPhoto_Sheet_${idPreset.id}", false)
                                                    sheet.recycle()
                                                    statusMsg = "Saved 6-up printable ID sheet to Gallery."
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (toolId == "count" && sourceBitmap != null) {
                        item {
                            val bmp = sourceBitmap!!
                            val imgBmp = remember(bmp) { bmp.asImageBitmap() }
                            Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceSm)) {
                                Text(
                                    text = "Total Count: ${countPoints.size}  (Tap to add or remove marker)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.brandPrimary
                                )
                                BoxWithConstraints(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(bmp.width.toFloat() / bmp.height.coerceAtLeast(1))
                                ) {
                                    val wPx = constraints.maxWidth.toFloat()
                                    val hPx = constraints.maxHeight.toFloat()
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .pointerInput(countPoints, wPx, hPx) {
                                                detectTapGestures { pos ->
                                                    val nx = (pos.x / wPx).coerceIn(0f, 1f)
                                                    val ny = (pos.y / hPx).coerceIn(0f, 1f)
                                                    val hitIdx = countPoints.indexOfFirst { pt ->
                                                        hypot((pt.x - nx) * wPx, (pt.y - ny) * hPx) < 34f
                                                    }
                                                    countPoints = if (hitIdx >= 0) {
                                                        countPoints.toMutableList().apply { removeAt(hitIdx) }
                                                    } else {
                                                        countPoints + Point2D(nx, ny)
                                                    }
                                                }
                                            }
                                    ) {
                                        drawImage(imgBmp, dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
                                        countPoints.forEach { pt ->
                                            val c = Offset(pt.x * size.width, pt.y * size.height)
                                            drawCircle(color = colors.accentFocal, radius = 14f, center = c)
                                            drawCircle(color = Color.White, radius = 6f, center = c)
                                        }
                                    }
                                }
                                OpenDocSecondaryButton(
                                    label = "Save Annotated Count Image (${countPoints.size})",
                                    onClick = {
                                        scope.launch {
                                            val out = renderAnnotatedCountBitmap(bmp, countPoints)
                                            vault.saveImageToGallery(out, "CountCam_${countPoints.size}", false)
                                            out.recycle()
                                            statusMsg = "Saved annotated CountCam image (${countPoints.size} items) to Gallery."
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    if ((toolId == "to_excel" || toolId == "table") && tableRows.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                tableRows.take(12).forEach { row ->
                                    Text(row.joinToString("  |  "), style = OpenDocMonoDataStyle, color = colors.onSurface)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSm)) {
                                    OpenDocPrimaryButton(
                                        label = "Export .XLSX",
                                        onClick = {
                                            scope.launch {
                                                val file = officeEngine.exportToXlsx("ScannedTable", tableRows, vault.newExportFile("Table", "xlsx"))
                                                vault.saveFileToDownloads(file, file.name, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                                                statusMsg = "Saved ${file.name} to Downloads."
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    OpenDocSecondaryButton(
                                        label = "Export .CSV",
                                        onClick = {
                                            scope.launch {
                                                val file = officeEngine.exportToCsv(tableRows, vault.newExportFile("Table", "csv"))
                                                vault.saveFileToDownloads(file, file.name, "text/csv")
                                                statusMsg = "Saved ${file.name} to Downloads."
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    if (toolId == "receipt" && parsedReceipt != null) {
                        item {
                            val r = parsedReceipt!!
                            Surface(
                                shape = RoundedCornerShape(dimens.radiusCard),
                                color = colors.surfaceCard,
                                border = BorderStroke(dimens.hairlineBorder, colors.outlineSubtle)
                            ) {
                                Column(modifier = Modifier.padding(dimens.spaceMd), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Merchant: ${r.merchant}", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                                    Text("Date: ${r.date}  |  Total: ${r.total}", style = OpenDocMonoDataStyle, color = colors.brandPrimary)
                                    r.items.forEach { item ->
                                        Text("${item.description} .... ${item.amount}", style = OpenDocMonoDataStyle, color = colors.onSurfaceMuted)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    OpenDocPrimaryButton(
                                        label = "Export Receipt to Excel (.xlsx)",
                                        onClick = {
                                            scope.launch {
                                                val file = officeEngine.exportToXlsx("Receipt", r.toTableRows(), vault.newExportFile("Receipt", "xlsx"))
                                                vault.saveFileToDownloads(file, file.name, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                                                statusMsg = "Saved ${file.name} to Downloads."
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }

                    if (toolId == "formula") {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceSm)) {
                                OutlinedTextField(
                                    value = formulaLatex,
                                    onValueChange = { formulaLatex = it },
                                    label = { Text("Editable LaTeX / Math Formula") },
                                    minLines = 4,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OpenDocSecondaryButton(
                                    label = "Copy LaTeX Formula",
                                    enabled = formulaLatex.isNotBlank(),
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Formula", formulaLatex))
                                        statusMsg = "Copied formula to clipboard."
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    if (toolId == "restore" && outputBitmap != null) {
                        item {
                            val activeBmp = if (showOriginalCompare) sourceBitmap!! else outputBitmap!!
                            Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceSm)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(selected = !showOriginalCompare, onClick = { showOriginalCompare = false }, label = { Text("Restored") })
                                    FilterChip(selected = showOriginalCompare, onClick = { showOriginalCompare = true }, label = { Text("Original") })
                                }
                                Image(
                                    bitmap = activeBmp.asImageBitmap(),
                                    contentDescription = "Photo restoration preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(activeBmp.width.toFloat() / activeBmp.height.coerceAtLeast(1))
                                )
                                OpenDocPrimaryButton(
                                    label = "Save Restored Photo to Gallery",
                                    onClick = {
                                        scope.launch {
                                            vault.saveImageToGallery(outputBitmap!!, "Restored_${System.currentTimeMillis()}", false)
                                            statusMsg = "Saved restored photo at full resolution to Gallery."
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun generateQrBitmap(content: String, sizePx: Int): Bitmap {
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
    val pixels = IntArray(sizePx * sizePx)
    for (y in 0 until sizePx) {
        val offset = y * sizePx
        for (x in 0 until sizePx) {
            pixels[offset + x] = if (matrix[x, y]) AndroidColor.rgb(22, 25, 34) else AndroidColor.WHITE
        }
    }
    return Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
    }
}

private fun renderAnnotatedCountBitmap(src: Bitmap, points: List<Point2D>): Bitmap {
    val out = src.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = AndroidCanvas(out)
    val radius = (min(out.width, out.height) * 0.022f).coerceIn(14f, 34f)
    val dotPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(196, 93, 53)
    }
    val txtPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        textSize = radius * 1.15f
        textAlign = AndroidPaint.Align.CENTER
        isFakeBoldText = true
    }
    points.forEachIndexed { idx, pt ->
        val cx = pt.x * out.width
        val cy = pt.y * out.height
        canvas.drawCircle(cx, cy, radius, dotPaint)
        canvas.drawText("${idx + 1}", cx, cy + radius * 0.4f, txtPaint)
    }
    return out
}
