package com.opendoc.scanner.feature.pdftools

import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
import com.opendoc.scanner.core.model.CompressionPreset
import com.opendoc.scanner.core.model.ExportFormat
import com.opendoc.scanner.core.model.PageMargin
import com.opendoc.scanner.core.model.PageOrientation
import com.opendoc.scanner.core.model.PdfExportConfig
import com.opendoc.scanner.core.model.PdfPageSize
import com.opendoc.scanner.core.model.UserWatermarkConfig
import com.opendoc.scanner.core.office.OfficeExportEngine
import com.opendoc.scanner.core.office.OfficePageInput
import com.opendoc.scanner.core.pdf.AndroidPrintHelper
import com.opendoc.scanner.core.pdf.OpenDocPdfEngine
import com.opendoc.scanner.core.pdf.PdfSourcePage
import com.opendoc.scanner.core.storage.LocalFileVault
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ExportDocumentScreen(
    documentId: String,
    repository: OpenDocRepository,
    vault: LocalFileVault,
    cvProcessor: OpenDocCvProcessor,
    pdfEngine: OpenDocPdfEngine,
    officeEngine: OfficeExportEngine,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens
    val scope = rememberCoroutineScope()

    val doc by repository.observeDocumentById(documentId).collectAsState(initial = null)
    val pages by repository.observePages(documentId).collectAsState(initial = emptyList())

    var selectedFormat by remember { mutableStateOf(ExportFormat.PDF) }
    var pageSize by remember { mutableStateOf(PdfPageSize.A4) }
    var customWidthMm by remember { mutableStateOf("210") }
    var customHeightMm by remember { mutableStateOf("297") }
    var orientation by remember { mutableStateOf(PageOrientation.AUTO) }
    var margin by remember { mutableStateOf(PageMargin.NONE) }
    var compression by remember { mutableStateOf(CompressionPreset.ORIGINAL) }
    var includePageNumbers by remember { mutableStateOf(false) }
    var embedSearchableOcr by remember { mutableStateOf(true) }
    var headerText by remember { mutableStateOf("") }
    var footerText by remember { mutableStateOf("") }
    var pdfPassword by remember { mutableStateOf("") }
    var userWatermarkText by remember { mutableStateOf("") }
    var docxEmbedImages by remember { mutableStateOf(true) }
    var collageCols by remember { mutableIntStateOf(2) }

    var isExporting by remember { mutableStateOf(false) }
    var lastExportedFile by remember { mutableStateOf<File?>(null) }
    var lastExportedMime by remember { mutableStateOf("application/pdf") }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    suspend fun generateOutputFile(): File {
        val title = doc?.title ?: "OpenDoc"
        require(pages.isNotEmpty()) { "Document contains no pages to export." }
        return when (selectedFormat) {
            ExportFormat.PDF -> {
                val customW = (customWidthMm.toFloatOrNull() ?: 210f) * 2.83465f
                val customH = (customHeightMm.toFloatOrNull() ?: 297f) * 2.83465f
                val cfg = PdfExportConfig(
                    pageSize = pageSize,
                    customWidthPt = customW,
                    customHeightPt = customH,
                    orientation = orientation,
                    margin = margin,
                    compression = compression,
                    includePageNumbers = includePageNumbers,
                    headerText = headerText.trim(),
                    footerText = footerText.trim(),
                    embedSearchableOcr = embedSearchableOcr,
                    password = pdfPassword.takeIf { it.isNotBlank() },
                    userWatermark = UserWatermarkConfig(
                        enabled = userWatermarkText.isNotBlank(),
                        text = userWatermarkText.trim()
                    )
                )
                repository.saveDocumentPdfConfig(documentId, cfg)
                val out = vault.newExportFile(title, "pdf")
                pdfEngine.createCleanPdf(
                    pages = pages.map { PdfSourcePage(it.processedImagePath, it.ocrText, it.ocrBoxes) },
                    config = cfg,
                    outputFile = out
                )
            }

            ExportFormat.JPEG, ExportFormat.PNG -> {
                val isPng = selectedFormat == ExportFormat.PNG
                val first = vault.loadBitmap(pages.first().processedImagePath)
                    ?: error("Failed to load page image.")
                val out = vault.newExportFile(title, if (isPng) "png" else "jpg")
                if (isPng) vault.saveBitmapPng(first, out) else vault.saveBitmapJpeg(first, out, 98)
                pages.forEachIndexed { idx, p ->
                    val b = vault.loadBitmap(p.processedImagePath) ?: return@forEachIndexed
                    vault.saveImageToGallery(b, "${title}_p${idx + 1}", isPng = isPng)
                    b.recycle()
                }
                first.recycle()
                out
            }

            ExportFormat.LONG_IMAGE -> {
                val bitmaps = pages.mapNotNull { vault.loadBitmap(it.processedImagePath, maxDimension = 1800) }
                val stitched = cvProcessor.stitchLongImage(bitmaps)
                bitmaps.forEach { it.recycle() }
                val out = vault.newExportFile("${title}_long", "jpg")
                vault.saveBitmapJpeg(stitched, out, 95)
                vault.saveImageToGallery(stitched, "${title}_long", isPng = false)
                stitched.recycle()
                out
            }

            ExportFormat.DOCX -> {
                val out = vault.newExportFile(title, "docx")
                officeEngine.exportToDocx(
                    documentTitle = title,
                    pages = pages.map {
                        OfficePageInput(
                            title = title,
                            ocrText = it.ocrText,
                            imageFile = File(it.processedImagePath),
                            widthPx = it.widthPx.coerceAtLeast(1000),
                            heightPx = it.heightPx.coerceAtLeast(1400)
                        )
                    },
                    embedImages = docxEmbedImages,
                    outputFile = out
                )
            }

            ExportFormat.XLSX, ExportFormat.CSV -> {
                val rows = buildList {
                    add(listOf("Page", "Extracted Content"))
                    pages.forEachIndexed { idx, p ->
                        val lines = p.ocrText.lines().filter { it.isNotBlank() }
                        if (lines.isEmpty()) {
                            add(listOf("${idx + 1}", "(No OCR text yet - run OCR first)"))
                        } else {
                            lines.forEach { ln ->
                                val cells = ln.split(Regex("\\s{2,}|\\t"))
                                add(listOf("${idx + 1}") + cells)
                            }
                        }
                    }
                }
                if (selectedFormat == ExportFormat.XLSX) {
                    officeEngine.exportToXlsx(title, rows, vault.newExportFile(title, "xlsx"))
                } else {
                    officeEngine.exportToCsv(rows, vault.newExportFile(title, "csv"))
                }
            }

            ExportFormat.PPTX -> {
                val out = vault.newExportFile(title, "pptx")
                officeEngine.exportToPptx(
                    title = title,
                    pages = pages.map {
                        OfficePageInput(
                            title = title,
                            ocrText = it.ocrText,
                            imageFile = File(it.processedImagePath),
                            widthPx = it.widthPx.coerceAtLeast(1200),
                            heightPx = it.heightPx.coerceAtLeast(900)
                        )
                    },
                    outputFile = out
                )
            }

            ExportFormat.TXT, ExportFormat.MARKDOWN -> {
                val asMd = selectedFormat == ExportFormat.MARKDOWN
                val out = vault.newExportFile(title, if (asMd) "md" else "txt")
                officeEngine.exportToText(title, pages.map { it.ocrText }, asMd, out)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceCanvas)
    ) {
        OpenDocTopBar(
            title = "Clean Export",
            subtitle = "${doc?.title ?: "Document"}  |  ${pages.size} pages  |  Zero watermark",
            navigationIcon = OpenDocIcons.Back,
            navigationDescription = "Back",
            onNavigationClick = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(dimens.spaceLg),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceMd)
        ) {
            if (!errorMessage.isNullOrBlank()) {
                item {
                    OpenDocErrorBanner(
                        message = errorMessage!!,
                        recoveryLabel = "Dismiss",
                        onRecover = { errorMessage = null }
                    )
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(dimens.radiusCard),
                        color = colors.statusSuccessContainer,
                        border = BorderStroke(dimens.hairlineBorder, colors.statusSuccess.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(dimens.spaceMd)) {
                            Text(statusMessage!!, style = MaterialTheme.typography.bodyMedium, color = colors.statusSuccess)
                            lastExportedFile?.let { file ->
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${file.name} (${Formatter.formatShortFileSize(context, file.length())})",
                                    style = OpenDocMonoDataStyle,
                                    color = colors.onSurface
                                )
                            }
                        }
                    }
                }
            }

            item { OpenDocSectionHeader(title = "Output Format (Full Quality, Unlocked)") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ExportFormat.entries) { fmt ->
                        FilterChip(
                            selected = fmt == selectedFormat,
                            onClick = { selectedFormat = fmt },
                            label = { Text(fmt.displayName) }
                        )
                    }
                }
            }

            if (selectedFormat == ExportFormat.PDF) {
                item { OpenDocSectionHeader(title = "PDF Page Layout & Compression") }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceSm)) {
                        Text("Page size", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceMuted)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(PdfPageSize.entries) { sz ->
                                FilterChip(
                                    selected = sz == pageSize,
                                    onClick = { pageSize = sz },
                                    label = { Text(sz.displayName) }
                                )
                            }
                        }

                        if (pageSize == PdfPageSize.CUSTOM) {
                            Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSm)) {
                                OutlinedTextField(
                                    value = customWidthMm,
                                    onValueChange = { customWidthMm = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text("Width (mm)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = customHeightMm,
                                    onValueChange = { customHeightMm = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text("Height (mm)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Text("Orientation", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PageOrientation.entries.forEach { ori ->
                                FilterChip(
                                    selected = ori == orientation,
                                    onClick = { orientation = ori },
                                    label = { Text(ori.displayName) }
                                )
                            }
                        }

                        Text("Margins", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PageMargin.entries.forEach { m ->
                                FilterChip(
                                    selected = m == margin,
                                    onClick = { margin = m },
                                    label = { Text(m.displayName) }
                                )
                            }
                        }

                        Text("Quality & Resolution", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceMuted)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(CompressionPreset.entries) { cp ->
                                FilterChip(
                                    selected = cp == compression,
                                    onClick = { compression = cp },
                                    label = { Text(cp.displayName) }
                                )
                            }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(dimens.radiusCard),
                        color = colors.surfaceCard,
                        border = BorderStroke(dimens.hairlineBorder, colors.outlineSubtle)
                    ) {
                        Column(
                            modifier = Modifier.padding(dimens.spaceMd),
                            verticalArrangement = Arrangement.spacedBy(dimens.spaceSm)
                        ) {
                            ToggleRow("Embed Searchable OCR text layer", embedSearchableOcr) { embedSearchableOcr = it }
                            ToggleRow("Include page numbers", includePageNumbers) { includePageNumbers = it }
                            OutlinedTextField(
                                value = headerText,
                                onValueChange = { headerText = it },
                                label = { Text("Optional header text") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = footerText,
                                onValueChange = { footerText = it },
                                label = { Text("Optional footer text") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = pdfPassword,
                                onValueChange = { pdfPassword = it },
                                label = { Text("Optional PDF password (AES encryption)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = userWatermarkText,
                                onValueChange = { userWatermarkText = it },
                                label = { Text("Optional personal watermark (leave blank for clean PDF)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            } else if (selectedFormat == ExportFormat.DOCX) {
                item {
                    Surface(
                        shape = RoundedCornerShape(dimens.radiusCard),
                        color = colors.surfaceCard,
                        border = BorderStroke(dimens.hairlineBorder, colors.outlineSubtle)
                    ) {
                        Column(modifier = Modifier.padding(dimens.spaceMd)) {
                            ToggleRow(
                                label = "Embed high-resolution page images inside Word document",
                                checked = docxEmbedImages,
                                onCheckedChange = { docxEmbedImages = it }
                            )
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceSm)) {
                    OpenDocPrimaryButton(
                        label = "Save to Downloads (${selectedFormat.extension.uppercase()})",
                        loading = isExporting,
                        onClick = {
                            scope.launch {
                                isExporting = true
                                errorMessage = null
                                runCatching {
                                    val file = generateOutputFile()
                                    val savedUri = vault.saveFileToDownloads(file, file.name, selectedFormat.mimeType)
                                    lastExportedFile = file
                                    lastExportedMime = selectedFormat.mimeType
                                    if (selectedFormat == ExportFormat.PDF && userWatermarkText.isBlank()) {
                                        val cleanOk = pdfEngine.verifyZeroAppWatermark(file, pdfPassword)
                                        statusMessage = if (cleanOk && savedUri != null) {
                                            "Saved clean zero-watermark PDF to Downloads/OpenDocScanner."
                                        } else {
                                            "Saved PDF to Downloads/OpenDocScanner."
                                        }
                                    } else {
                                        statusMessage = "Exported ${selectedFormat.displayName} cleanly to Downloads/OpenDocScanner."
                                    }
                                }.onFailure { errorMessage = it.message ?: "Export failed." }
                                isExporting = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(dimens.spaceSm)
                    ) {
                        OpenDocSecondaryButton(
                            label = "Share",
                            icon = OpenDocIcons.Share,
                            enabled = !isExporting,
                            onClick = {
                                scope.launch {
                                    isExporting = true
                                    errorMessage = null
                                    runCatching {
                                        val file = lastExportedFile?.takeIf { it.exists() } ?: generateOutputFile()
                                        lastExportedFile = file
                                        lastExportedMime = selectedFormat.mimeType
                                        val intent = vault.createShareIntent(file, selectedFormat.mimeType, doc?.title ?: "OpenDoc")
                                        context.startActivity(android.content.Intent.createChooser(intent, "Share ${selectedFormat.displayName}"))
                                    }.onFailure { errorMessage = it.message ?: "Share failed." }
                                    isExporting = false
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )

                        OpenDocSecondaryButton(
                            label = "Print",
                            icon = OpenDocIcons.Print,
                            enabled = !isExporting,
                            onClick = {
                                scope.launch {
                                    isExporting = true
                                    errorMessage = null
                                    runCatching {
                                        val pdfFile = if (selectedFormat == ExportFormat.PDF && lastExportedFile?.exists() == true) {
                                            lastExportedFile!!
                                        } else {
                                            val out = vault.newExportFile(doc?.title ?: "Print", "pdf")
                                            pdfEngine.createCleanPdf(
                                                pages = pages.map { PdfSourcePage(it.processedImagePath, it.ocrText, it.ocrBoxes) },
                                                config = PdfExportConfig(),
                                                outputFile = out
                                            )
                                        }
                                        AndroidPrintHelper.printPdfFile(context, pdfFile, doc?.title ?: "OpenDoc")
                                    }.onFailure { errorMessage = it.message ?: "Print failed." }
                                    isExporting = false
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Collage quick export action for multi-page documents.
                    if (pages.size >= 2) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(2, 3).forEach { cols ->
                                    FilterChip(
                                        selected = collageCols == cols,
                                        onClick = { collageCols = cols },
                                        label = { Text("${cols}-col grid") }
                                    )
                                }
                            }
                            OpenDocSecondaryButton(
                                label = "Save Collage Sheet",
                                onClick = {
                                    scope.launch {
                                        isExporting = true
                                        runCatching {
                                            val bmps = pages.take(9).mapNotNull { vault.loadBitmap(it.processedImagePath, 1400) }
                                            val sheet = cvProcessor.renderCollageSheet(bmps, gridColumns = collageCols)
                                            bmps.forEach { it.recycle() }
                                            val out = vault.newExportFile("${doc?.title ?: "Doc"}_collage", "jpg")
                                            vault.saveBitmapJpeg(sheet, out, 95)
                                            vault.saveImageToGallery(sheet, "${doc?.title ?: "Doc"}_collage", false)
                                            sheet.recycle()
                                            lastExportedFile = out
                                            statusMessage = "Saved ${pages.size.coerceAtMost(9)}-page A4 collage to Gallery."
                                        }.onFailure { errorMessage = it.message }
                                        isExporting = false
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = OpenDocTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
