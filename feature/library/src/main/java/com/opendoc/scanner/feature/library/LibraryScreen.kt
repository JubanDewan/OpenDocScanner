package com.opendoc.scanner.feature.library

import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.opendoc.scanner.core.database.OpenDocRepository
import com.opendoc.scanner.core.designsystem.components.OpenDocEmptyState
import com.opendoc.scanner.core.designsystem.components.OpenDocErrorBanner
import com.opendoc.scanner.core.designsystem.components.OpenDocIconAction
import com.opendoc.scanner.core.designsystem.components.OpenDocPrimaryButton
import com.opendoc.scanner.core.designsystem.components.OpenDocSearchField
import com.opendoc.scanner.core.designsystem.components.OpenDocSectionHeader
import com.opendoc.scanner.core.designsystem.components.OpenDocTopBar
import com.opendoc.scanner.core.designsystem.icons.OpenDocIcons
import com.opendoc.scanner.core.designsystem.icons.OpenDocToolIcons
import com.opendoc.scanner.core.designsystem.theme.OpenDocMonoDataStyle
import com.opendoc.scanner.core.designsystem.theme.OpenDocTheme
import com.opendoc.scanner.core.model.CaptureMode
import com.opendoc.scanner.core.model.DocumentItem
import com.opendoc.scanner.core.model.Folder
import com.opendoc.scanner.core.model.SortOption
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class QuickActionItem(
    val id: String,
    val label: String,
    val icon: ImageVector
)

@Composable
fun LibraryScreen(
    repository: OpenDocRepository,
    onImportImages: suspend (List<Uri>, String?) -> Result<String>,
    onImportFile: suspend (Uri, String?) -> Result<String>,
    onOpenCamera: (CaptureMode, String?) -> Unit,
    onOpenDocument: (String) -> Unit,
    onOpenPdfSuite: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenTrash: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentFolderId by rememberSaveable { mutableStateOf<String?>(null) }
    var folderPath by remember { mutableStateOf<List<Folder>>(emptyList()) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isGridView by rememberSaveable { mutableStateOf(false) }
    var sortOption by rememberSaveable { mutableStateOf(SortOption.DATE_MODIFIED_DESC) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<DocumentItem?>(null) }
    var moveTarget by remember { mutableStateOf<DocumentItem?>(null) }
    var lockTarget by remember { mutableStateOf<DocumentItem?>(null) }
    var unlockTarget by remember { mutableStateOf<DocumentItem?>(null) }
    var selectedDocIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var statusError by remember { mutableStateOf<String?>(null) }
    var isImporting by remember { mutableStateOf(false) }

    val folders by repository.observeFolders(currentFolderId).collectAsState(initial = emptyList())
    val allFolders by repository.observeAllActiveFolders().collectAsState(initial = emptyList())
    val documents by remember(currentFolderId, searchQuery, sortOption) {
        if (searchQuery.isNotBlank()) {
            repository.searchDocuments(searchQuery)
        } else {
            repository.observeDocuments(
                folderId = currentFolderId,
                includeAllFolders = false,
                sortOption = sortOption
            )
        }
    }.collectAsState(initial = emptyList())

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isImporting = true
                statusError = null
                val res = onImportImages(uris, currentFolderId)
                isImporting = false
                res.onSuccess { docId -> onOpenDocument(docId) }
                    .onFailure { err -> statusError = err.message ?: "Image import failed." }
            }
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isImporting = true
                statusError = null
                val res = onImportFile(uri, currentFolderId)
                isImporting = false
                res.onSuccess { docId -> onOpenDocument(docId) }
                    .onFailure { err -> statusError = err.message ?: "File import failed." }
            }
        }
    }

    val quickActions = remember {
        listOf(
            QuickActionItem("scan", "Smart Scan", OpenDocIcons.Scan),
            QuickActionItem("pdf", "PDF Tools", OpenDocIcons.PdfSuite),
            QuickActionItem("import_img", "Import Img", OpenDocToolIcons.ImportImage),
            QuickActionItem("import_file", "Import File", OpenDocToolIcons.ImportFile),
            QuickActionItem("id", "ID Cards", OpenDocToolIcons.IdCard),
            QuickActionItem("ocr", "Extract Text", OpenDocToolIcons.OcrText),
            QuickActionItem("qr", "Scan Code", OpenDocToolIcons.QrCode),
            QuickActionItem("all", "All Tools", OpenDocIcons.Tools)
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceCanvas)
    ) {
        val currentFolder = folderPath.lastOrNull()
        OpenDocTopBar(
            title = if (selectedDocIds.isNotEmpty()) "${selectedDocIds.size} selected" else (currentFolder?.name ?: "OpenDoc Scanner"),
            subtitle = if (selectedDocIds.isNotEmpty()) "Batch actions" else if (isImporting) "Importing files locally..." else "${documents.size} documents, ${folders.size} folders",
            navigationIcon = if (selectedDocIds.isNotEmpty()) OpenDocIcons.Close else if (currentFolder != null) OpenDocIcons.Back else null,
            navigationDescription = if (selectedDocIds.isNotEmpty()) "Clear selection" else "Parent folder",
            onNavigationClick = {
                if (selectedDocIds.isNotEmpty()) {
                    selectedDocIds = emptySet()
                } else if (folderPath.isNotEmpty()) {
                    val next = folderPath.dropLast(1)
                    folderPath = next
                    currentFolderId = next.lastOrNull()?.id
                }
            },
            actions = {
                if (selectedDocIds.isNotEmpty()) {
                    OpenDocIconAction(
                        icon = OpenDocIcons.Trash,
                        contentDescription = "Delete selected documents",
                        tint = colors.statusDanger,
                        onClick = {
                            scope.launch {
                                selectedDocIds.forEach { repository.softDeleteDocument(it) }
                                selectedDocIds = emptySet()
                            }
                        }
                    )
                } else {
                    OpenDocIconAction(
                        icon = OpenDocIcons.FolderPlus,
                        contentDescription = "New folder",
                        onClick = { showNewFolderDialog = true }
                    )
                    Box {
                        OpenDocIconAction(
                            icon = OpenDocToolIcons.Filter,
                            contentDescription = "Sort documents",
                            onClick = { showSortMenu = true }
                        )
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            SortOption.entries.forEach { opt ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (opt == sortOption) "${opt.displayName} (Active)" else opt.displayName,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    },
                                    onClick = {
                                        sortOption = opt
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                    OpenDocIconAction(
                        icon = if (isGridView) OpenDocIcons.ListView else OpenDocIcons.GridView,
                        contentDescription = if (isGridView) "Switch to list view" else "Switch to grid view",
                        onClick = { isGridView = !isGridView }
                    )
                    OpenDocIconAction(
                        icon = OpenDocIcons.Trash,
                        contentDescription = "Recycle bin",
                        onClick = onOpenTrash
                    )
                }
            }
        )

        val handleDocumentOpen: (DocumentItem) -> Unit = { doc ->
            if (selectedDocIds.isNotEmpty()) {
                selectedDocIds = if (doc.id in selectedDocIds) selectedDocIds - doc.id else selectedDocIds + doc.id
            } else if (doc.isLocked) {
                unlockTarget = doc
            } else {
                onOpenDocument(doc.id)
            }
        }

        val handleQuickAction: (String) -> Unit = { id ->
            when (id) {
                "scan" -> onOpenCamera(CaptureMode.SINGLE_DOC, currentFolderId)
                "pdf" -> onOpenPdfSuite()
                "import_img" -> imagePickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
                "import_file" -> filePickerLauncher.launch(
                    arrayOf("application/pdf", "image/*", "text/plain", "text/markdown", "application/zip")
                )
                "id" -> onOpenCamera(CaptureMode.ID_CARD, currentFolderId)
                "ocr" -> onOpenCamera(CaptureMode.DIRECT_OCR, currentFolderId)
                "qr" -> onOpenCamera(CaptureMode.QR_BARCODE, currentFolderId)
                else -> onOpenTools()
            }
        }

        if (isGridView && documents.isNotEmpty()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = dimens.spaceLg, vertical = dimens.spaceMd),
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceMd),
                verticalArrangement = Arrangement.spacedBy(dimens.spaceMd)
            ) {
                item(span = { GridItemSpan(2) }) {
                    LibraryTopControls(
                        searchQuery = searchQuery,
                        onSearchChange = { searchQuery = it },
                        quickActions = quickActions,
                        onQuickAction = handleQuickAction,
                        folders = if (searchQuery.isBlank()) folders else emptyList(),
                        onFolderClick = { folder ->
                            folderPath = folderPath + folder
                            currentFolderId = folder.id
                        },
                        statusError = statusError,
                        onDismissError = { statusError = null }
                    )
                }

                items(documents, key = { it.id }) { doc ->
                    DocumentGridCard(
                        doc = doc,
                        selected = doc.id in selectedDocIds,
                        formattedSize = Formatter.formatShortFileSize(context, doc.totalSizeBytes),
                        onClick = { handleDocumentOpen(doc) },
                        onLongClick = { selectedDocIds = selectedDocIds + doc.id },
                        onRename = { renameTarget = doc },
                        onMove = { moveTarget = doc },
                        onTogglePin = { scope.launch { repository.togglePinDocument(doc.id, !doc.isPinned) } },
                        onToggleLock = { lockTarget = doc },
                        onDelete = { scope.launch { repository.softDeleteDocument(doc.id) } }
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = dimens.spaceLg, vertical = dimens.spaceMd),
                verticalArrangement = Arrangement.spacedBy(dimens.spaceSm)
            ) {
                item {
                    LibraryTopControls(
                        searchQuery = searchQuery,
                        onSearchChange = { searchQuery = it },
                        quickActions = quickActions,
                        onQuickAction = handleQuickAction,
                        folders = if (searchQuery.isBlank()) folders else emptyList(),
                        onFolderClick = { folder ->
                            folderPath = folderPath + folder
                            currentFolderId = folder.id
                        },
                        statusError = statusError,
                        onDismissError = { statusError = null }
                    )
                }

                item {
                    OpenDocSectionHeader(
                        title = if (searchQuery.isBlank()) "Documents" else "Search results (${documents.size})",
                        trailingActionLabel = if (documents.isNotEmpty()) sortOption.displayName else null,
                        onTrailingAction = if (documents.isNotEmpty()) ({ showSortMenu = true }) else null
                    )
                }

                if (documents.isEmpty()) {
                    item {
                        if (searchQuery.isNotBlank()) {
                            OpenDocEmptyState(
                                icon = OpenDocIcons.Search,
                                title = "No matching documents",
                                explanation = "No local title, tag, or OCR text matched \"$searchQuery\".",
                                actionLabel = "Clear search",
                                onAction = { searchQuery = "" }
                            )
                        } else {
                            OpenDocEmptyState(
                                icon = OpenDocIcons.Documents,
                                title = if (currentFolder != null) "Folder is empty" else "Your document vault is empty",
                                explanation = "Capture paper pages with the camera or import images and PDFs. All output stays local with zero watermarks.",
                                actionLabel = "Scan document",
                                onAction = { onOpenCamera(CaptureMode.SINGLE_DOC, currentFolderId) },
                                secondaryActionLabel = "Import images",
                                onSecondaryAction = {
                                    imagePickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            )
                        }
                    }
                } else {
                    items(documents, key = { it.id }) { doc ->
                        DocumentListRow(
                            doc = doc,
                            selected = doc.id in selectedDocIds,
                            formattedSize = Formatter.formatShortFileSize(context, doc.totalSizeBytes),
                            onClick = { handleDocumentOpen(doc) },
                            onLongClick = { selectedDocIds = selectedDocIds + doc.id },
                            onRename = { renameTarget = doc },
                            onMove = { moveTarget = doc },
                            onTogglePin = { scope.launch { repository.togglePinDocument(doc.id, !doc.isPinned) } },
                            onToggleLock = { lockTarget = doc },
                            onDelete = { scope.launch { repository.softDeleteDocument(doc.id) } }
                        )
                    }
                }
            }
        }
    }

    if (showNewFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("Create folder") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (folderName.isNotBlank()) {
                            scope.launch { repository.createFolder(folderName, currentFolderId) }
                            showNewFolderDialog = false
                        }
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    renameTarget?.let { doc ->
        var newName by remember(doc.id) { mutableStateOf(doc.title) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename document") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Document title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newName.isNotBlank()) {
                            scope.launch { repository.renameDocument(doc.id, newName) }
                            renameTarget = null
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    moveTarget?.let { doc ->
        AlertDialog(
            onDismissRequest = { moveTarget = null },
            title = { Text("Move to folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = doc.folderId == null,
                        onClick = {
                            scope.launch { repository.moveDocument(doc.id, null) }
                            moveTarget = null
                        },
                        label = { Text("Root library") }
                    )
                    allFolders.forEach { folder ->
                        FilterChip(
                            selected = doc.folderId == folder.id,
                            onClick = {
                                scope.launch { repository.moveDocument(doc.id, folder.id) }
                                moveTarget = null
                            },
                            label = { Text(folder.name) }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { moveTarget = null }) { Text("Close") }
            }
        )
    }

    lockTarget?.let { doc ->
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { lockTarget = null },
            title = { Text(if (doc.isLocked) "Remove document lock" else "Lock document with PIN") },
            text = {
                if (doc.isLocked) {
                    Text("Remove the PIN lock from \"${doc.title}\"?")
                } else {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it.filter(Char::isDigit).take(8) },
                        label = { Text("4-8 digit PIN") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            if (doc.isLocked) {
                                repository.setDocumentLock(doc.id, null)
                            } else if (pin.length >= 4) {
                                repository.setDocumentLock(doc.id, pin)
                            }
                        }
                        lockTarget = null
                    }
                ) { Text(if (doc.isLocked) "Unlock" else "Set Lock") }
            },
            dismissButton = {
                TextButton(onClick = { lockTarget = null }) { Text("Cancel") }
            }
        )
    }

    unlockTarget?.let { doc ->
        var pin by remember { mutableStateOf("") }
        var pinError by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { unlockTarget = null },
            title = { Text("Enter document PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = {
                            pin = it.filter(Char::isDigit).take(8)
                            pinError = false
                        },
                        isError = pinError,
                        label = { Text("PIN for ${doc.title}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pinError) {
                        Text(
                            text = "Incorrect PIN. Try again.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.statusDanger
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            if (repository.verifyDocumentPin(doc.id, pin)) {
                                unlockTarget = null
                                onOpenDocument(doc.id)
                            } else {
                                pinError = true
                            }
                        }
                    }
                ) { Text("Open") }
            },
            dismissButton = {
                TextButton(onClick = { unlockTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LibraryTopControls(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    quickActions: List<QuickActionItem>,
    onQuickAction: (String) -> Unit,
    folders: List<Folder>,
    onFolderClick: (Folder) -> Unit,
    statusError: String?,
    onDismissError: () -> Unit
) {
    val dimens = OpenDocTheme.dimens
    val colors = OpenDocTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceMd)) {
        OpenDocSearchField(
            query = searchQuery,
            onQueryChange = onSearchChange,
            placeholder = "Search titles, tags, or OCR text"
        )

        if (!statusError.isNullOrBlank()) {
            OpenDocErrorBanner(
                message = statusError,
                recoveryLabel = "Dismiss",
                onRecover = onDismissError
            )
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSm)) {
            items(quickActions, key = { it.id }) { action ->
                Surface(
                    modifier = Modifier
                        .width(86.dp)
                        .clip(RoundedCornerShape(dimens.radiusCard))
                        .clickable(role = Role.Button) { onQuickAction(action.id) },
                    shape = RoundedCornerShape(dimens.radiusCard),
                    color = colors.surfaceCard,
                    border = BorderStroke(dimens.hairlineBorder, colors.outlineSubtle)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = dimens.spaceSm, vertical = dimens.spaceMd),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(dimens.radiusControl))
                                .background(colors.brandContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = null,
                                tint = colors.onBrandContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(dimens.spaceSm))
                        Text(
                            text = action.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (folders.isNotEmpty()) {
            OpenDocSectionHeader(title = "Folders")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSm)) {
                items(folders, key = { it.id }) { folder ->
                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minHeight = dimens.touchTargetMin)
                            .clip(RoundedCornerShape(dimens.radiusCard))
                            .clickable(role = Role.Button) { onFolderClick(folder) },
                        shape = RoundedCornerShape(dimens.radiusCard),
                        color = colors.surfaceCard,
                        border = BorderStroke(dimens.hairlineBorder, colors.outlineSubtle)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = dimens.spaceMd, vertical = dimens.spaceSm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = OpenDocIcons.Folder,
                                contentDescription = null,
                                tint = colors.brandPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(dimens.spaceSm))
                            Column {
                                Text(
                                    text = folder.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    text = "${folder.documentCount} docs",
                                    style = OpenDocMonoDataStyle,
                                    color = colors.onSurfaceMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocumentListRow(
    doc: DocumentItem,
    selected: Boolean,
    formattedSize: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleLock: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(dimens.radiusCard))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(dimens.radiusCard),
        color = if (selected) colors.brandContainer else colors.surfaceCard,
        border = BorderStroke(
            dimens.hairlineBorder,
            if (selected) colors.brandPrimary else colors.outlineSubtle
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(dimens.spaceMd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 48.dp, height = 62.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                val thumbFile = doc.coverThumbPath?.let(::File)?.takeIf { it.exists() && !doc.isLocked }
                if (thumbFile != null) {
                    AsyncImage(
                        model = thumbFile,
                        contentDescription = doc.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (doc.isLocked) OpenDocIcons.Lock else OpenDocIcons.Documents,
                        contentDescription = null,
                        tint = colors.onSurfaceMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(dimens.spaceMd))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (doc.isPinned) "[Pinned] ${doc.title}" else doc.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${doc.pageCount} pg  |  $formattedSize  |  ${formatDate(doc.updatedAt)}",
                    style = OpenDocMonoDataStyle,
                    color = colors.onSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box {
                OpenDocIconAction(
                    icon = OpenDocIcons.MoreVert,
                    contentDescription = "Document options",
                    onClick = { menuOpen = true }
                )
                DocumentContextMenu(
                    expanded = menuOpen,
                    doc = doc,
                    onDismiss = { menuOpen = false },
                    onRename = onRename,
                    onMove = onMove,
                    onTogglePin = onTogglePin,
                    onToggleLock = onToggleLock,
                    onDelete = onDelete
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocumentGridCard(
    doc: DocumentItem,
    selected: Boolean,
    formattedSize: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleLock: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(dimens.radiusCard))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(dimens.radiusCard),
        color = if (selected) colors.brandContainer else colors.surfaceCard,
        border = BorderStroke(
            dimens.hairlineBorder,
            if (selected) colors.brandPrimary else colors.outlineSubtle
        )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.78f)
                    .background(colors.surfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                val thumbFile = doc.coverThumbPath?.let(::File)?.takeIf { it.exists() && !doc.isLocked }
                if (thumbFile != null) {
                    AsyncImage(
                        model = thumbFile,
                        contentDescription = doc.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (doc.isLocked) OpenDocIcons.Lock else OpenDocIcons.Documents,
                        contentDescription = null,
                        tint = colors.onSurfaceMuted,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp),
                    shape = RoundedCornerShape(6.dp),
                    color = colors.scrim
                ) {
                    Text(
                        text = "${doc.pageCount} pg",
                        style = OpenDocMonoDataStyle,
                        color = colors.onBrandPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = dimens.spaceMd, top = dimens.spaceSm, bottom = dimens.spaceSm, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = doc.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formattedSize,
                        style = OpenDocMonoDataStyle,
                        color = colors.onSurfaceMuted
                    )
                }
                Box {
                    OpenDocIconAction(
                        icon = OpenDocIcons.MoreVert,
                        contentDescription = "Document options",
                        onClick = { menuOpen = true },
                        modifier = Modifier.size(36.dp)
                    )
                    DocumentContextMenu(
                        expanded = menuOpen,
                        doc = doc,
                        onDismiss = { menuOpen = false },
                        onRename = onRename,
                        onMove = onMove,
                        onTogglePin = onTogglePin,
                        onToggleLock = onToggleLock,
                        onDelete = onDelete
                    )
                }
            }
        }
    }
}

@Composable
private fun DocumentContextMenu(
    expanded: Boolean,
    doc: DocumentItem,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleLock: () -> Unit,
    onDelete: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text("Rename") },
            onClick = { onDismiss(); onRename() }
        )
        DropdownMenuItem(
            text = { Text(if (doc.isPinned) "Unpin" else "Pin to top") },
            onClick = { onDismiss(); onTogglePin() }
        )
        DropdownMenuItem(
            text = { Text("Move to folder") },
            onClick = { onDismiss(); onMove() }
        )
        DropdownMenuItem(
            text = { Text(if (doc.isLocked) "Remove PIN lock" else "Lock with PIN") },
            onClick = { onDismiss(); onToggleLock() }
        )
        DropdownMenuItem(
            text = { Text("Move to Recycle Bin") },
            onClick = { onDismiss(); onDelete() }
        )
    }
}

private fun formatDate(epochMillis: Long): String =
    SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(epochMillis))
