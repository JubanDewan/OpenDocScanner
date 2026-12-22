package com.opendoc.scanner.feature.editor

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.opendoc.scanner.core.cv.OpenDocCvProcessor
import com.opendoc.scanner.core.database.OpenDocRepository
import com.opendoc.scanner.core.designsystem.components.OpenDocEmptyState
import com.opendoc.scanner.core.designsystem.components.OpenDocIconAction
import com.opendoc.scanner.core.designsystem.components.OpenDocPrimaryButton
import com.opendoc.scanner.core.designsystem.components.OpenDocSecondaryButton
import com.opendoc.scanner.core.designsystem.components.OpenDocTopBar
import com.opendoc.scanner.core.designsystem.icons.OpenDocIcons
import com.opendoc.scanner.core.designsystem.icons.OpenDocToolIcons
import com.opendoc.scanner.core.designsystem.theme.OpenDocMonoDataStyle
import com.opendoc.scanner.core.designsystem.theme.OpenDocTheme
import com.opendoc.scanner.core.model.FilterType
import com.opendoc.scanner.core.model.QuadPoints
import com.opendoc.scanner.core.model.ScanPage
import com.opendoc.scanner.core.model.SignatureAsset
import com.opendoc.scanner.core.model.SignatureAssetKind
import com.opendoc.scanner.core.storage.LocalFileVault
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

private enum class EditorTab(val label: String) {
    FILTERS("11 Filters"),
    CROP("Crop"),
    ERASE("Smart Erase"),
    MARKUP("Sign & Markup"),
    PAGES("Pages")
}

@Composable
fun PageEditorScreen(
    documentId: String,
    repository: OpenDocRepository,
    vault: LocalFileVault,
    cvProcessor: OpenDocCvProcessor,
    onAddPageFromCamera: (String) -> Unit,
    onExportDocument: (String) -> Unit,
    onRunOcr: (String, String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens
    val scope = rememberCoroutineScope()

    val docEntity by repository.observeDocumentById(documentId).collectAsState(initial = null)
    val pages by repository.observePages(documentId).collectAsState(initial = emptyList())
    val savedSignatures by repository.observeSignatureAssets(SignatureAssetKind.SIGNATURE)
        .collectAsState(initial = emptyList())

    var currentPageIdx by remember { mutableIntStateOf(0) }
    var activeTab by remember { mutableStateOf(EditorTab.FILTERS) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var rawBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val safeIndex = currentPageIdx.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    val currentPage: ScanPage? = pages.getOrNull(safeIndex)

    var brightness by remember(currentPage?.id) { mutableFloatStateOf(currentPage?.brightness ?: 0f) }
    var contrast by remember(currentPage?.id) { mutableFloatStateOf(currentPage?.contrast ?: 1f) }
    var sharpness by remember(currentPage?.id) { mutableFloatStateOf(currentPage?.sharpness ?: 0f) }

    val addGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isProcessing = true
                uris.forEach { uri ->
                    val pageId = UUID.randomUUID().toString()
                    val rawFile = vault.newRawFile(pageId)
                    val imported = vault.importImageFromUri(uri, rawFile)
                    if (imported != null) {
                        val detected = cvProcessor.detectDocumentQuad(imported)
                        val processed = cvProcessor.processPagePipeline(
                            rawSource = imported,
                            quad = detected.quad,
                            rotationDeg = 0,
                            fineAngleDeg = 0f,
                            filterType = FilterType.ENHANCE,
                            brightness = 0f,
                            contrast = 1f,
                            sharpness = 0f
                        )
                        val procFile = vault.newProcessedFile(pageId)
                        val thumbFile = vault.newThumbFile(pageId)
                        vault.saveBitmapJpeg(processed, procFile, 95)
                        vault.saveThumbnail(processed, thumbFile)
                        repository.addPageToDocument(
                            documentId,
                            ScanPage(
                                id = pageId,
                                documentId = documentId,
                                pageIndex = pages.size,
                                rawImagePath = rawFile.absolutePath,
                                processedImagePath = procFile.absolutePath,
                                thumbPath = thumbFile.absolutePath,
                                quadPoints = detected.quad,
                                filterType = FilterType.ENHANCE,
                                widthPx = processed.width,
                                heightPx = processed.height,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                        imported.recycle()
                        processed.recycle()
                    }
                }
                isProcessing = false
            }
        }
    }

    LaunchedEffect(currentPage?.id, currentPage?.updatedAt, activeTab) {
        val page = currentPage ?: return@LaunchedEffect
        previewBitmap = vault.loadBitmap(page.processedImagePath, maxDimension = 1800)
        if (activeTab == EditorTab.CROP) {
            rawBitmap = vault.loadBitmap(page.rawImagePath, maxDimension = 1800)
        }
    }

    suspend fun reprocessPage(
        page: ScanPage,
        quad: QuadPoints = page.quadPoints,
        rotationDeg: Int = page.rotationDeg,
        fineAngleDeg: Float = page.fineAngleDeg,
        filter: FilterType = page.filterType,
        b: Float = page.brightness,
        c: Float = page.contrast,
        s: Float = page.sharpness
    ) {
        val srcRaw = vault.loadBitmap(page.rawImagePath, maxDimension = 2600) ?: return
        val result = cvProcessor.processPagePipeline(
            rawSource = srcRaw,
            quad = quad,
            rotationDeg = rotationDeg,
            fineAngleDeg = fineAngleDeg,
            filterType = filter,
            brightness = b,
            contrast = c,
            sharpness = s
        )
        srcRaw.recycle()
        val procFile = File(page.processedImagePath)
        val thumbFile = File(page.thumbPath)
        vault.saveBitmapJpeg(result, procFile, 96)
        vault.saveThumbnail(result, thumbFile)
        repository.updatePage(
            page.copy(
                quadPoints = quad,
                rotationDeg = rotationDeg,
                fineAngleDeg = fineAngleDeg,
                filterType = filter,
                brightness = b,
                contrast = c,
                sharpness = s,
                widthPx = result.width,
                heightPx = result.height
            )
        )
        if (page.id == currentPage?.id) {
            previewBitmap = result
        } else {
            result.recycle()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceCanvas)
    ) {
        OpenDocTopBar(
            title = docEntity?.title ?: "Document Editor",
            subtitle = if (pages.isNotEmpty()) "Page ${safeIndex + 1} of ${pages.size}  |  ${currentPage?.filterType?.displayName ?: ""}" else "No pages",
            navigationIcon = OpenDocIcons.Back,
            navigationDescription = "Back",
            onNavigationClick = onBack,
            actions = {
                if (currentPage != null) {
                    OpenDocIconAction(
                        icon = OpenDocToolIcons.OcrText,
                        contentDescription = "Extract OCR text",
                        onClick = { onRunOcr(documentId, currentPage.id) }
                    )
                    OpenDocIconAction(
                        icon = OpenDocIcons.Share,
                        contentDescription = "Export and share",
                        onClick = { onExportDocument(documentId) }
                    )
                }
            }
        )

        if (currentPage == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(dimens.spaceLg),
                contentAlignment = Alignment.Center
            ) {
                OpenDocEmptyState(
                    icon = OpenDocIcons.Documents,
                    title = "No pages in this document",
                    explanation = "Capture a page with the camera or import images from your gallery.",
                    actionLabel = "Add from gallery",
                    onAction = {
                        addGalleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    secondaryActionLabel = "Back",
                    onSecondaryAction = onBack
                )
            }
            return
        }

        if (!statusBanner.isNullOrBlank()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dimens.spaceMd, vertical = 4.dp),
                shape = RoundedCornerShape(8.dp),
                color = colors.brandContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(statusBanner!!, style = MaterialTheme.typography.bodySmall, color = colors.onBrandContainer)
                    TextButton(onClick = { statusBanner = null }) { Text("OK") }
                }
            }
        }

        // Mode switcher strip.
        LazyRow(
            contentPadding = PaddingValues(horizontal = dimens.spaceMd, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(EditorTab.entries) { tab ->
                FilterChip(
                    selected = tab == activeTab,
                    onClick = { activeTab = tab },
                    label = { Text(tab.label) }
                )
            }
            item {
                FilterChip(
                    selected = false,
                    onClick = { showRenameDialog = true },
                    label = { Text("Rename") }
                )
            }
        }

        when (activeTab) {
            EditorTab.CROP -> {
                val rBmp = rawBitmap
                if (rBmp == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    CropQuadPanel(
                        rawBitmap = rBmp,
                        initialQuad = currentPage.quadPoints,
                        initialRotation = currentPage.rotationDeg,
                        initialFineAngle = currentPage.fineAngleDeg,
                        onAutoDetect = {
                            scope.launch {
                                isProcessing = true
                                val det = cvProcessor.detectDocumentQuad(rBmp)
                                reprocessPage(currentPage, quad = det.quad)
                                isProcessing = false
                            }
                        },
                        onApplyCrop = { newQuad, newRot, newFine ->
                            scope.launch {
                                isProcessing = true
                                reprocessPage(
                                    currentPage,
                                    quad = newQuad,
                                    rotationDeg = newRot,
                                    fineAngleDeg = newFine
                                )
                                isProcessing = false
                                activeTab = EditorTab.FILTERS
                            }
                        },
                        onCancel = { activeTab = EditorTab.FILTERS },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            EditorTab.ERASE -> {
                val pBmp = previewBitmap
                if (pBmp == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    SmartErasePanel(
                        pageBitmap = pBmp,
                        isProcessing = isProcessing,
                        onApplyEraseMask = { mask ->
                            scope.launch {
                                isProcessing = true
                                val fullProc = vault.loadBitmap(currentPage.processedImagePath, maxDimension = 2600)
                                if (fullProc != null) {
                                    val erased = cvProcessor.smartErase(fullProc, mask)
                                    fullProc.recycle()
                                    mask.recycle()
                                    vault.saveBitmapJpeg(erased, File(currentPage.processedImagePath), 96)
                                    vault.saveThumbnail(erased, File(currentPage.thumbPath))
                                    repository.updatePage(currentPage.copy(updatedAt = System.currentTimeMillis()))
                                    previewBitmap = erased
                                    statusBanner = "Smart Erase applied cleanly."
                                }
                                isProcessing = false
                                activeTab = EditorTab.FILTERS
                            }
                        },
                        onCancel = { activeTab = EditorTab.FILTERS },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            EditorTab.MARKUP -> {
                val pBmp = previewBitmap
                if (pBmp == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    MarkupAndSignaturePanel(
                        pageBitmap = pBmp,
                        savedSignatures = savedSignatures,
                        onSaveNewSignature = { sigBmp, label ->
                            scope.launch {
                                val id = UUID.randomUUID().toString()
                                val file = vault.newSignatureFile(id)
                                vault.saveBitmapPng(sigBmp, file)
                                sigBmp.recycle()
                                repository.saveSignatureAsset(
                                    SignatureAsset(
                                        id = id,
                                        kind = SignatureAssetKind.SIGNATURE,
                                        label = label,
                                        pngPath = file.absolutePath,
                                        createdAt = System.currentTimeMillis()
                                    )
                                )
                            }
                        },
                        onApplyBakedBitmap = { baked ->
                            scope.launch {
                                isProcessing = true
                                vault.saveBitmapJpeg(baked, File(currentPage.processedImagePath), 96)
                                vault.saveThumbnail(baked, File(currentPage.thumbPath))
                                repository.updatePage(currentPage.copy(updatedAt = System.currentTimeMillis()))
                                previewBitmap = baked
                                isProcessing = false
                                statusBanner = "Markup saved onto page."
                                activeTab = EditorTab.FILTERS
                            }
                        },
                        onCancel = { activeTab = EditorTab.FILTERS },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            EditorTab.PAGES -> {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = dimens.spaceLg, vertical = dimens.spaceSm),
                        horizontalArrangement = Arrangement.spacedBy(dimens.spaceSm)
                    ) {
                        OpenDocPrimaryButton(
                            label = "Scan Page",
                            icon = OpenDocIcons.Scan,
                            onClick = { onAddPageFromCamera(documentId) },
                            modifier = Modifier.weight(1f)
                        )
                        OpenDocSecondaryButton(
                            label = "Add Gallery",
                            icon = OpenDocToolIcons.ImportImage,
                            onClick = {
                                addGalleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(dimens.spaceLg),
                        horizontalArrangement = Arrangement.spacedBy(dimens.spaceMd),
                        verticalArrangement = Arrangement.spacedBy(dimens.spaceMd),
                        modifier = Modifier.weight(1f)
                    ) {
                        itemsIndexed(pages, key = { _, p -> p.id }) { idx, page ->
                            Surface(
                                shape = RoundedCornerShape(dimens.radiusCard),
                                color = colors.surfaceCard,
                                border = BorderStroke(
                                    dimens.hairlineBorder,
                                    if (idx == safeIndex) colors.brandPrimary else colors.outlineSubtle
                                ),
                                modifier = Modifier.clickable {
                                    currentPageIdx = idx
                                    activeTab = EditorTab.FILTERS
                                }
                            ) {
                                Column {
                                    AsyncImage(
                                        model = File(page.thumbPath),
                                        contentDescription = "Page ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(0.75f)
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("#${idx + 1}", style = OpenDocMonoDataStyle, color = colors.onSurface)
                                        Row {
                                            if (idx > 0) {
                                                TextButton(
                                                    onClick = {
                                                        scope.launch {
                                                            val mutable = pages.map { it.id }.toMutableList()
                                                            val item = mutable.removeAt(idx)
                                                            mutable.add(idx - 1, item)
                                                            repository.reorderPages(documentId, mutable)
                                                        }
                                                    }
                                                ) { Text("Up") }
                                            }
                                            if (pages.size > 1) {
                                                TextButton(
                                                    onClick = {
                                                        scope.launch { repository.deletePage(page) }
                                                    }
                                                ) { Text("Del", color = colors.statusDanger) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            EditorTab.FILTERS -> {
                // Main full-bleed page preview with previous/next page switcher.
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color(0xFF141821))
                        .padding(dimens.spaceMd),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Processed document page",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (isProcessing) {
                        Surface(shape = RoundedCornerShape(12.dp), color = colors.scrim) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                                Spacer(Modifier.width(10.dp))
                                Text("Processing in C++ engine...", color = Color.White, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    if (pages.size > 1) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier.clickable(enabled = safeIndex > 0) { currentPageIdx = safeIndex - 1 }
                            ) {
                                Text(
                                    "Prev",
                                    color = if (safeIndex > 0) Color.White else Color.Gray,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                            Surface(shape = RoundedCornerShape(8.dp), color = Color.Black.copy(alpha = 0.65f)) {
                                Text(
                                    "${safeIndex + 1} / ${pages.size}",
                                    color = Color.White,
                                    style = OpenDocMonoDataStyle,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier.clickable(enabled = safeIndex < pages.lastIndex) { currentPageIdx = safeIndex + 1 }
                            ) {
                                Text(
                                    "Next",
                                    color = if (safeIndex < pages.lastIndex) Color.White else Color.Gray,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Bottom 11-filter strip + tone controls + Apply to All Pages.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surfaceCard)
                        .padding(vertical = dimens.spaceSm)
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = dimens.spaceMd),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(FilterType.entries) { filter ->
                            val selected = filter == currentPage.filterType
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    scope.launch {
                                        isProcessing = true
                                        reprocessPage(
                                            currentPage,
                                            filter = filter,
                                            b = brightness,
                                            c = contrast,
                                            s = sharpness
                                        )
                                        isProcessing = false
                                    }
                                },
                                label = { Text(filter.shortLabel) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = dimens.spaceMd),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Bright", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted, modifier = Modifier.width(44.dp))
                        Slider(
                            value = brightness,
                            onValueChange = { brightness = it },
                            onValueChangeFinished = {
                                scope.launch {
                                    isProcessing = true
                                    reprocessPage(currentPage, b = brightness, c = contrast, s = sharpness)
                                    isProcessing = false
                                }
                            },
                            valueRange = -0.5f..0.5f,
                            modifier = Modifier.weight(1f)
                        )
                        Text("Contr", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted, modifier = Modifier.width(40.dp))
                        Slider(
                            value = contrast,
                            onValueChange = { contrast = it },
                            onValueChangeFinished = {
                                scope.launch {
                                    isProcessing = true
                                    reprocessPage(currentPage, b = brightness, c = contrast, s = sharpness)
                                    isProcessing = false
                                }
                            },
                            valueRange = 0.5f..1.8f,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = dimens.spaceMd),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    isProcessing = true
                                    brightness = 0f
                                    contrast = 1f
                                    sharpness = 0f
                                    reprocessPage(currentPage, filter = FilterType.ORIGINAL, b = 0f, c = 1f, s = 0f)
                                    isProcessing = false
                                }
                            }
                        ) { Text("Reset Raw") }

                        if (pages.size > 1) {
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        isProcessing = true
                                        pages.forEach { p ->
                                            reprocessPage(
                                                p,
                                                filter = currentPage.filterType,
                                                b = brightness,
                                                c = contrast,
                                                s = sharpness
                                            )
                                        }
                                        isProcessing = false
                                        statusBanner = "Applied ${currentPage.filterType.displayName} to all ${pages.size} pages."
                                    }
                                }
                            ) { Text("Apply All (${pages.size})") }
                        }

                        OpenDocPrimaryButton(
                            label = "Export",
                            icon = OpenDocIcons.Share,
                            onClick = { onExportDocument(documentId) }
                        )
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        var title by remember(docEntity?.title) { mutableStateOf(docEntity?.title ?: "") }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename document") },
            text = {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (title.isNotBlank()) {
                            scope.launch { repository.renameDocument(documentId, title) }
                            showRenameDialog = false
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }
}
