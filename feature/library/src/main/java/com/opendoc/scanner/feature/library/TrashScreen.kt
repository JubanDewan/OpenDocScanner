package com.opendoc.scanner.feature.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.opendoc.scanner.core.database.OpenDocRepository
import com.opendoc.scanner.core.designsystem.components.OpenDocEmptyState
import com.opendoc.scanner.core.designsystem.components.OpenDocIconAction
import com.opendoc.scanner.core.designsystem.components.OpenDocTopBar
import com.opendoc.scanner.core.designsystem.icons.OpenDocIcons
import com.opendoc.scanner.core.designsystem.theme.OpenDocMonoDataStyle
import com.opendoc.scanner.core.designsystem.theme.OpenDocTheme
import kotlinx.coroutines.launch

@Composable
fun TrashScreen(
    repository: OpenDocRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens
    val scope = rememberCoroutineScope()
    val trashed by repository.observeTrashedDocuments().collectAsState(initial = emptyList())
    var confirmEmpty by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceCanvas)
    ) {
        OpenDocTopBar(
            title = "Recycle Bin",
            subtitle = "${trashed.size} deleted documents",
            navigationIcon = OpenDocIcons.Back,
            navigationDescription = "Back",
            onNavigationClick = onBack,
            actions = {
                if (trashed.isNotEmpty()) {
                    OpenDocIconAction(
                        icon = OpenDocIcons.Trash,
                        contentDescription = "Empty recycle bin",
                        tint = colors.statusDanger,
                        onClick = { confirmEmpty = true }
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(dimens.spaceLg),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceSm)
        ) {
            if (trashed.isEmpty()) {
                item {
                    OpenDocEmptyState(
                        icon = OpenDocIcons.Trash,
                        title = "Recycle bin is empty",
                        explanation = "Deleted documents stay here for 30 days before permanent local removal.",
                        actionLabel = "Back to library",
                        onAction = onBack
                    )
                }
            } else {
                items(trashed, key = { it.id }) { doc ->
                    Surface(
                        shape = RoundedCornerShape(dimens.radiusCard),
                        color = colors.surfaceCard,
                        border = BorderStroke(dimens.hairlineBorder, colors.outlineSubtle)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(dimens.spaceMd),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = doc.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${doc.pageCount} pages",
                                    style = OpenDocMonoDataStyle,
                                    color = colors.onSurfaceMuted
                                )
                            }
                            TextButton(onClick = { scope.launch { repository.restoreDocument(doc.id) } }) {
                                Text("Restore")
                            }
                            Spacer(modifier = Modifier.width(dimens.spaceXs))
                            TextButton(
                                onClick = { scope.launch { repository.permanentlyDeleteDocument(doc.id) } }
                            ) {
                                Text("Shred", color = colors.statusDanger)
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text("Empty recycle bin?") },
            text = { Text("All ${trashed.size} documents and their image files will be permanently erased from this device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch { repository.emptyTrash() }
                        confirmEmpty = false
                    }
                ) { Text("Delete all", color = colors.statusDanger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmpty = false }) { Text("Cancel") }
            }
        )
    }
}
