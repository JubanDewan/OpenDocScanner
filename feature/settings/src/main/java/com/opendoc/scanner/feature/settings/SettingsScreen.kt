package com.opendoc.scanner.feature.settings

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.opendoc.scanner.core.database.OpenDocDatabase
import com.opendoc.scanner.core.database.OpenDocRepository
import com.opendoc.scanner.core.designsystem.components.OpenDocErrorBanner
import com.opendoc.scanner.core.designsystem.components.OpenDocSectionHeader
import com.opendoc.scanner.core.designsystem.components.OpenDocToolRow
import com.opendoc.scanner.core.designsystem.components.OpenDocTopBar
import com.opendoc.scanner.core.designsystem.icons.OpenDocIcons
import com.opendoc.scanner.core.designsystem.icons.OpenDocToolIcons
import com.opendoc.scanner.core.designsystem.theme.OpenDocMonoDataStyle
import com.opendoc.scanner.core.designsystem.theme.OpenDocTheme
import com.opendoc.scanner.core.model.CompressionPreset
import com.opendoc.scanner.core.model.FilterType
import com.opendoc.scanner.core.model.ThemeMode
import com.opendoc.scanner.core.model.UserPreferences
import com.opendoc.scanner.core.ocr.OfflineOcrEngine
import com.opendoc.scanner.core.storage.LocalFileVault
import com.opendoc.scanner.core.storage.UserPreferencesStore
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    preferencesStore: UserPreferencesStore,
    vault: LocalFileVault,
    ocrEngine: OfflineOcrEngine,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens
    val scope = rememberCoroutineScope()

    var installedLangs by remember { mutableStateOf<List<String>>(emptyList()) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showImportLangDialog by remember { mutableStateOf(false) }
    var pendingLangCode by remember { mutableStateOf("deu") }

    LaunchedEffect(Unit) {
        installedLangs = ocrEngine.ensureBundledModels()
    }

    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val dbFile = context.getDatabasePath(OpenDocDatabase.DB_NAME)
                    val count = vault.exportFullVaultBackup(dbFile, uri)
                    statusMessage = "Exported full vault backup ($count local files)."
                }.onFailure { errorMessage = it.message ?: "Backup failed." }
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val dbFile = context.getDatabasePath(OpenDocDatabase.DB_NAME)
                    val count = vault.restoreFullVaultBackup(uri, dbFile)
                    statusMessage = "Restored $count vault entries. Restart the app to reload restored database."
                }.onFailure { errorMessage = it.message ?: "Restore failed." }
            }
        }
    }

    val tessdataPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val dest = ocrEngine.importTrainedData(uri, pendingLangCode)
                    installedLangs = ocrEngine.listInstalledLanguages()
                    statusMessage = "Installed offline OCR pack: ${dest.name}"
                }.onFailure { errorMessage = it.message }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceCanvas)
    ) {
        OpenDocTopBar(
            title = "Settings",
            subtitle = "100% offline, zero ads, zero paywalls"
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = dimens.spaceLg, vertical = dimens.spaceMd),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceSm)
        ) {
            if (!errorMessage.isNullOrBlank()) {
                item { OpenDocErrorBanner(errorMessage!!, "Dismiss", onRecover = { errorMessage = null }) }
            }
            if (!statusMessage.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(dimens.radiusCard),
                        color = colors.statusSuccessContainer
                    ) {
                        Text(
                            statusMessage!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.statusSuccess,
                            modifier = Modifier.padding(dimens.spaceMd)
                        )
                    }
                }
            }

            item { OpenDocSectionHeader(title = "Appearance") }
            item {
                Surface(
                    shape = RoundedCornerShape(dimens.radiusCard),
                    color = colors.surfaceCard,
                    border = BorderStroke(dimens.hairlineBorder, colors.outlineSubtle)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(dimens.spaceMd)
                    ) {
                        Text("Theme mode", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                        Spacer(Modifier.height(dimens.spaceSm))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(dimens.spaceSm)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                val selected = mode == preferences.themeMode
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = dimens.touchTargetMin)
                                        .clip(RoundedCornerShape(dimens.radiusControl))
                                        .clickable(role = Role.RadioButton) {
                                            scope.launch { preferencesStore.setThemeMode(mode) }
                                        },
                                    shape = RoundedCornerShape(dimens.radiusControl),
                                    color = if (selected) colors.brandContainer else colors.surfaceElevated,
                                    border = BorderStroke(
                                        dimens.hairlineBorder,
                                        if (selected) colors.brandPrimary else colors.outlineSubtle
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(dimens.spaceSm),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = when (mode) {
                                                ThemeMode.SYSTEM -> "System"
                                                ThemeMode.LIGHT -> "Light"
                                                ThemeMode.DARK -> "Dark"
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) colors.onBrandContainer else colors.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { OpenDocSectionHeader(title = "Scanning & Export Defaults") }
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
                        Text("Default filter", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceMuted)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(FilterType.entries) { filter ->
                                FilterChip(
                                    selected = filter == preferences.defaultFilter,
                                    onClick = { scope.launch { preferencesStore.setDefaultFilter(filter) } },
                                    label = { Text(filter.shortLabel) }
                                )
                            }
                        }
                        Text("Default PDF quality", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceMuted)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(CompressionPreset.entries) { cp ->
                                FilterChip(
                                    selected = cp == preferences.defaultCompression,
                                    onClick = { scope.launch { preferencesStore.setDefaultCompression(cp) } },
                                    label = { Text(cp.displayName) }
                                )
                            }
                        }
                    }
                }
            }

            item { OpenDocSectionHeader(title = "Privacy & Security") }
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("App Lock (Biometric / PIN)", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                                Text("Require unlock before opening document vault", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceMuted)
                            }
                            Switch(
                                checked = preferences.appLockEnabled,
                                onCheckedChange = { enable ->
                                    if (enable) {
                                        showPinDialog = true
                                    } else {
                                        scope.launch { preferencesStore.setAppLock(false) }
                                    }
                                }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Block Screenshots (FLAG_SECURE)", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                                Text("Prevent screenshots and recents preview thumbnails", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceMuted)
                            }
                            Switch(
                                checked = preferences.preventScreenshots,
                                onCheckedChange = { scope.launch { preferencesStore.setPreventScreenshots(it) } }
                            )
                        }
                    }
                }
            }

            item { OpenDocSectionHeader(title = "Local Vault Backup & Offline OCR") }
            item {
                OpenDocToolRow(
                    icon = OpenDocToolIcons.Backup,
                    title = "Export Full Vault Backup",
                    description = "Save database, scans, and signatures to .opendoc.zip",
                    trailingMeta = "ZIP",
                    onClick = { backupLauncher.launch("OpenDoc_Backup.opendoc.zip") }
                )
            }
            item {
                OpenDocToolRow(
                    icon = OpenDocToolIcons.ImportFile,
                    title = "Restore Vault Backup",
                    description = "Import a previously exported .opendoc.zip archive",
                    trailingMeta = "SAF",
                    onClick = { restoreLauncher.launch(arrayOf("application/zip", "*/*")) }
                )
            }
            item {
                OpenDocToolRow(
                    icon = OpenDocToolIcons.OcrText,
                    title = "Offline OCR Language Packs",
                    description = "Installed: ${installedLangs.joinToString(", ").ifEmpty { "None" }}. Tap to import additional .traineddata.",
                    trailingMeta = "${installedLangs.size}",
                    onClick = { showImportLangDialog = true }
                )
            }

            item { OpenDocSectionHeader(title = "Clean-Room Guarantee") }
            item {
                Surface(
                    shape = RoundedCornerShape(dimens.radiusCard),
                    color = colors.surfaceCard,
                    border = BorderStroke(dimens.hairlineBorder, colors.outlineSubtle)
                ) {
                    Column(modifier = Modifier.padding(dimens.spaceMd), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("OpenDoc Scanner v1.0.0 (com.opendoc.scanner)", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                        Text(
                            "Zero ads, zero billing SDKs, zero watermarks, zero analytics. Built with Apache-2.0 / MIT / BSD open-source engines: CameraX, Room, C++17 NDK CV, Apache PDFBox-Android, Tesseract4Android, ZXing, NanoHTTPD, Coil.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceMuted
                        )
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Set App Lock PIN") },
            text = {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter(Char::isDigit).take(8) },
                    label = { Text("4-8 digit PIN (Biometric also accepted)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = pin.length >= 4,
                    onClick = {
                        scope.launch {
                            preferencesStore.setAppLock(true, OpenDocRepository.sha256(pin))
                            statusMessage = "App Lock enabled."
                        }
                        showPinDialog = false
                    }
                ) { Text("Enable") }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showImportLangDialog) {
        AlertDialog(
            onDismissRequest = { showImportLangDialog = false },
            title = { Text("Import Tesseract Language Pack") },
            text = {
                OutlinedTextField(
                    value = pendingLangCode,
                    onValueChange = { pendingLangCode = it.lowercase().take(12) },
                    label = { Text("ISO code (e.g. fra, deu, jpn, ara)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showImportLangDialog = false
                        tessdataPicker.launch(arrayOf("*/*"))
                    }
                ) { Text("Pick .traineddata") }
            },
            dismissButton = {
                TextButton(onClick = { showImportLangDialog = false }) { Text("Cancel") }
            }
        )
    }
}
