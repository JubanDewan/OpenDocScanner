package com.opendoc.scanner.feature.pdftools

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import com.opendoc.scanner.core.model.PdfExportConfig
import com.opendoc.scanner.core.pdf.OpenDocPdfEngine
import com.opendoc.scanner.core.pdf.PdfSourcePage
import com.opendoc.scanner.core.storage.LocalFileVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun PdfToolkitWorkbenchScreen(
    utilityId: String,
    repository: OpenDocRepository,
    vault: LocalFileVault,
    cvProcessor: OpenDocCvProcessor,
    pdfEngine: OpenDocPdfEngine,
    onOpenDocumentInEditor: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens
    val scope = rememberCoroutineScope()

    val libraryDocs by repository.observeDocuments(null, includeAllFolders = true)
        .collectAsState(initial = emptyList())

    var pickedPdfFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var selectedDocIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var pageRangeInput by remember { mutableStateOf("1") }
    var passwordInput by remember { mutableStateOf("") }
    var decryptMode by remember { mutableStateOf(false) }
    var compressionPreset by remember { mutableStateOf(CompressionPreset.MEDIUM) }
    var exportAsPng by remember { mutableStateOf(false) }
    var collageCols by remember { mutableIntStateOf(2) }

    var viewerPageIndex by remember { mutableIntStateOf(0) }
    var viewerPageCount by remember { mutableIntStateOf(0) }
    var viewerBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var isBusy by remember { mutableStateOf(false) }
    var statusResult by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var outputFile by remember { mutableStateOf<File?>(null) }

    DisposableEffect(Unit) {
        onDispose { viewerBitmap?.recycle() }
    }

    suspend fun renderViewerPage(pdf: File, pageIdx: Int) = withContext(Dispatchers.IO) {
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val count = renderer.pageCount
                val idx = pageIdx.coerceIn(0, (count - 1).coerceAtLeast(0))
                val bmp = if (count > 0) {
                    renderer.openPage(idx).use { page ->
                        val w = (page.width * 2).coerceIn(300, 1800)
                        val h = (page.height * 2).coerceIn(300, 2400)
                        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                            Canvas(it).drawColor(Color.WHITE)
                            page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    }
                } else null
                viewerPageCount = count
                viewerPageIndex = idx
                viewerBitmap?.recycle()
                viewerBitmap = bmp
            }
        }
    }

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val staged = uris.mapIndexedNotNull { idx, u ->
                    vault.copyUriToExportStaging(u, "picked_${idx}_${System.currentTimeMillis()}.pdf")
                }
                pickedPdfFiles = staged
                if (utilityId == "viewer" && staged.isNotEmpty()) {
                    runCatching { renderViewerPage(staged.first(), 0) }
                        .onFailure { errorMsg = it.message }
                }
            }
        }
    }

    val title = when (utilityId) {
        "viewer" -> "PDF Viewer"
        "merge" -> "Merge PDFs & Documents"
        "split" -> "Split & Extract Pages"
        "compress" -> "Compress PDF"
        "encrypt" -> "PDF Password & Decrypt"
        "pdf_to_img" -> "PDF to Images"
        "long_image" -> "PDF / Doc to Long Image"
        "collage" -> "Multi-Page Collage"
        "sign", "watermark" -> "Select Document to Edit"
        else -> "PDF Toolkit"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceCanvas)
    ) {
        OpenDocTopBar(
            title = title,
            subtitle = "100% local Apache PDFBox engine",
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
                item {
                    OpenDocErrorBanner(
                        message = errorMsg!!,
                        recoveryLabel = "Dismiss",
                        onRecover = { errorMsg = null }
                    )
                }
            }

            if (!statusResult.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(dimens.radiusCard),
                        color = colors.statusSuccessContainer,
                        border = BorderStroke(dimens.hairlineBorder, colors.statusSuccess.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(dimens.spaceMd)) {
                            Text(statusResult!!, style = MaterialTheme.typography.bodyMedium, color = colors.statusSuccess)
                            outputFile?.let { file ->
                                Spacer(Modifier.height(8.dp))
                                OpenDocSecondaryButton(
                                    label = "Share ${file.name}",
                                    icon = OpenDocIcons.Share,
                                    onClick = {
                                        val mime = if (file.extension.equals("pdf", true)) "application/pdf" else "image/jpeg"
                                        val intent = vault.createShareIntent(file, mime, title)
                                        context.startActivity(android.content.Intent.createChooser(intent, "Share output"))
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Source picker (external PDF files OR existing library docs).
            item {
                OpenDocSecondaryButton(
                    label = if (pickedPdfFiles.isEmpty()) "Pick PDF file(s) from storage" else "${pickedPdfFiles.size} external PDF(s) selected",
                    onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (libraryDocs.isNotEmpty()) {
                item {
                    OpenDocSectionHeader(
                        title = if (utilityId == "merge") "Or select 2+ library documents" else "Or select a library document"
                    )
                }
                items(libraryDocs, key = { it.id }) { doc ->
                    val chosen = doc.id in selectedDocIds
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (utilityId == "sign" || utilityId == "watermark") {
                                    onOpenDocumentInEditor(doc.id)
                                    return@clickable
                                }
                                selectedDocIds = if (utilityId == "merge") {
                                    if (chosen) selectedDocIds - doc.id else selectedDocIds + doc.id
                                } else {
                                    listOf(doc.id)
                                }
                                if (utilityId == "viewer") {
                                    scope.launch {
                                        isBusy = true
                                        runCatching {
                                            val pages = repository.getPages(doc.id)
                                            val tmp = pdfEngine.createCleanPdf(
                                                pages = pages.map { PdfSourcePage(it.processedImagePath, it.ocrText, it.ocrBoxes) },
                                                config = PdfExportConfig(),
                                                outputFile = vault.newExportFile(doc.title, "pdf")
                                            )
                                            pickedPdfFiles = listOf(tmp)
                                            renderViewerPage(tmp, 0)
                                        }.onFailure { errorMsg = it.message }
                                        isBusy = false
                                    }
                                }
                            },
                        shape = RoundedCornerShape(dimens.radiusCard),
                        color = if (chosen) colors.brandContainer else colors.surfaceCard,
                        border = BorderStroke(
                            dimens.hairlineBorder,
                            if (chosen) colors.brandPrimary else colors.outlineSubtle
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(dimens.spaceMd),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(doc.title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                            Text("${doc.pageCount} pg", style = OpenDocMonoDataStyle, color = colors.onSurfaceMuted)
                        }
                    }
                }
            }

            // Utility-specific controls.
            when (utilityId) {
                "viewer" -> {
                    item {
                        val bmp = viewerBitmap
                        if (bmp != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "PDF page preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(bmp.width.toFloat() / bmp.height.coerceAtLeast(1))
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OpenDocSecondaryButton(
                                        label = "Prev",
                                        enabled = viewerPageIndex > 0,
                                        onClick = {
                                            pickedPdfFiles.firstOrNull()?.let { pdf ->
                                                scope.launch { renderViewerPage(pdf, viewerPageIndex - 1) }
                                            }
                                        }
                                    )
                                    Text(
                                        text = "Page ${viewerPageIndex + 1} / $viewerPageCount",
                                        style = OpenDocMonoDataStyle,
                                        color = colors.onSurface
                                    )
                                    OpenDocSecondaryButton(
                                        label = "Next",
                                        enabled = viewerPageIndex < viewerPageCount - 1,
                                        onClick = {
                                            pickedPdfFiles.firstOrNull()?.let { pdf ->
                                                scope.launch { renderViewerPage(pdf, viewerPageIndex + 1) }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                "split" -> {
                    item {
                        OutlinedTextField(
                            value = pageRangeInput,
                            onValueChange = { pageRangeInput = it },
                            label = { Text("Pages to extract (e.g. 1-3, 5)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                "compress" -> {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(CompressionPreset.HIGH, CompressionPreset.MEDIUM, CompressionPreset.COMPACT).forEach { cp ->
                                FilterChip(
                                    selected = cp == compressionPreset,
                                    onClick = { compressionPreset = cp },
                                    label = { Text("${cp.maxDpi} DPI") }
                                )
                            }
                        }
                    }
                }

                "encrypt" -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !decryptMode,
                                    onClick = { decryptMode = false },
                                    label = { Text("Encrypt PDF") }
                                )
                                FilterChip(
                                    selected = decryptMode,
                                    onClick = { decryptMode = true },
                                    label = { Text("Remove Password") }
                                )
                            }
                            OutlinedTextField(
                                value = passwordInput,
                                onValueChange = { passwordInput = it },
                                label = { Text(if (decryptMode) "Current PDF password" else "New PDF access password") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                "pdf_to_img" -> {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = !exportAsPng, onClick = { exportAsPng = false }, label = { Text("JPEG 96%") })
                            FilterChip(selected = exportAsPng, onClick = { exportAsPng = true }, label = { Text("PNG Lossless") })
                        }
                    }
                }

                "collage" -> {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1, 2, 3).forEach { c ->
                                FilterChip(
                                    selected = collageCols == c,
                                    onClick = { collageCols = c },
                                    label = { Text("$c columns") }
                                )
                            }
                        }
                    }
                }
            }

            if (utilityId !in setOf("viewer", "sign", "watermark")) {
                item {
                    OpenDocPrimaryButton(
                        label = "Run $title",
                        loading = isBusy,
                        onClick = {
                            scope.launch {
                                isBusy = true
                                errorMsg = null
                                statusResult = null
                                runCatching {
                                    suspend fun resolveSinglePdf(): File {
                                        pickedPdfFiles.firstOrNull()?.let { return it }
                                        val docId = selectedDocIds.firstOrNull()
                                            ?: error("Pick a PDF file or select a library document first.")
                                        val pages = repository.getPages(docId)
                                        return pdfEngine.createCleanPdf(
                                            pages = pages.map { PdfSourcePage(it.processedImagePath, it.ocrText, it.ocrBoxes) },
                                            config = PdfExportConfig(),
                                            outputFile = vault.newExportFile("source_$docId", "pdf")
                                        )
                                    }

                                    when (utilityId) {
                                        "merge" -> {
                                            val sources = buildList {
                                                addAll(pickedPdfFiles)
                                                selectedDocIds.forEach { docId ->
                                                    val pages = repository.getPages(docId)
                                                    if (pages.isNotEmpty()) {
                                                        add(
                                                            pdfEngine.createCleanPdf(
                                                                pages = pages.map { PdfSourcePage(it.processedImagePath, it.ocrText, it.ocrBoxes) },
                                                                config = PdfExportConfig(),
                                                                outputFile = vault.newExportFile("part_$docId", "pdf")
                                                            )
                                                        )
                                                    }
                                                }
                                            }
                                            val merged = pdfEngine.mergePdfs(sources, vault.newExportFile("Merged", "pdf"))
                                            vault.saveFileToDownloads(merged, merged.name, "application/pdf")
                                            outputFile = merged
                                            statusResult = "Merged ${sources.size} PDFs cleanly into Downloads/OpenDocScanner."
                                        }

                                        "split" -> {
                                            val src = resolveSinglePdf()
                                            val indices = parsePageRanges(pageRangeInput)
                                            val out = pdfEngine.extractPdfPages(src, indices, vault.newExportFile("Extracted", "pdf"))
                                            vault.saveFileToDownloads(out, out.name, "application/pdf")
                                            outputFile = out
                                            statusResult = "Extracted ${indices.size} page(s) into ${out.name}."
                                        }

                                        "compress" -> {
                                            val src = resolveSinglePdf()
                                            val rep = pdfEngine.compressPdf(src, compressionPreset, outputFile = vault.newExportFile("Compressed", "pdf"))
                                            vault.saveFileToDownloads(rep.outputFile, rep.outputFile.name, "application/pdf")
                                            outputFile = rep.outputFile
                                            val before = Formatter.formatShortFileSize(context, rep.originalBytes)
                                            val after = Formatter.formatShortFileSize(context, rep.compressedBytes)
                                            statusResult = "Compressed ${rep.pageCount} pages: $before -> $after (saved to Downloads)."
                                        }

                                        "encrypt" -> {
                                            val src = resolveSinglePdf()
                                            val out = if (decryptMode) {
                                                pdfEngine.decryptPdf(src, passwordInput, vault.newExportFile("Unlocked", "pdf"))
                                            } else {
                                                pdfEngine.encryptPdf(src, passwordInput, outputFile = vault.newExportFile("Protected", "pdf"))
                                            }
                                            vault.saveFileToDownloads(out, out.name, "application/pdf")
                                            outputFile = out
                                            statusResult = if (decryptMode) "Removed PDF password and saved unlocked copy." else "Encrypted PDF with AES password protection."
                                        }

                                        "pdf_to_img" -> {
                                            val src = resolveSinglePdf()
                                            val imgs = pdfEngine.renderPdfToImages(src, vault.exportsDir, dpi = 200, asPng = exportAsPng)
                                            imgs.forEachIndexed { idx, file ->
                                                vault.loadBitmap(file.absolutePath)?.let { bmp ->
                                                    vault.saveImageToGallery(bmp, "PDF_Page_${idx + 1}", exportAsPng)
                                                    bmp.recycle()
                                                }
                                            }
                                            outputFile = imgs.firstOrNull()
                                            statusResult = "Rendered ${imgs.size} full-resolution image(s) to Gallery/OpenDocScanner."
                                        }

                                        "long_image" -> {
                                            val docId = selectedDocIds.firstOrNull()
                                            val bmps = if (docId != null) {
                                                repository.getPages(docId).mapNotNull { vault.loadBitmap(it.processedImagePath, 1600) }
                                            } else {
                                                val src = resolveSinglePdf()
                                                pdfEngine.renderPdfToImages(src, vault.exportsDir, 150, false)
                                                    .mapNotNull { vault.loadBitmap(it.absolutePath, 1600) }
                                            }
                                            val stitched = cvProcessor.stitchLongImage(bmps)
                                            bmps.forEach { it.recycle() }
                                            val out = vault.newExportFile("LongImage", "jpg")
                                            vault.saveBitmapJpeg(stitched, out, 95)
                                            vault.saveImageToGallery(stitched, "LongImage", false)
                                            stitched.recycle()
                                            outputFile = out
                                            statusResult = "Created seamless vertical long image in Gallery/OpenDocScanner."
                                        }

                                        "collage" -> {
                                            val docId = selectedDocIds.firstOrNull()
                                                ?: error("Select a library document to build a collage.")
                                            val bmps = repository.getPages(docId).take(9).mapNotNull { vault.loadBitmap(it.processedImagePath, 1400) }
                                            val sheet = cvProcessor.renderCollageSheet(bmps, gridColumns = collageCols)
                                            bmps.forEach { it.recycle() }
                                            val out = vault.newExportFile("Collage", "jpg")
                                            vault.saveBitmapJpeg(sheet, out, 95)
                                            vault.saveImageToGallery(sheet, "Collage", false)
                                            sheet.recycle()
                                            outputFile = out
                                            statusResult = "Saved ${bmps.size}-page A4 collage sheet to Gallery/OpenDocScanner."
                                        }
                                    }
                                }.onFailure { errorMsg = it.message ?: "Operation failed." }
                                isBusy = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

internal fun parsePageRanges(input: String): List<Int> {
    val result = mutableListOf<Int>()
    input.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { token ->
        if ('-' in token) {
            val parts = token.split("-")
            val start = parts.getOrNull(0)?.trim()?.toIntOrNull()
            val end = parts.getOrNull(1)?.trim()?.toIntOrNull()
            if (start != null && end != null && start <= end) {
                for (i in start..end) result.add(i)
            }
        } else {
            token.toIntOrNull()?.let { result.add(it) }
        }
    }
    return result.distinct().filter { it >= 1 }
}
