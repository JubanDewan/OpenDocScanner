package com.opendoc.scanner.navigation

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.opendoc.scanner.core.designsystem.components.OpenDocBottomNavBar
import com.opendoc.scanner.core.designsystem.components.OpenDocNavDestination
import com.opendoc.scanner.core.designsystem.icons.OpenDocIcons
import com.opendoc.scanner.core.designsystem.theme.OpenDocTheme
import com.opendoc.scanner.core.model.CaptureMode
import com.opendoc.scanner.core.model.UserPreferences
import com.opendoc.scanner.di.AppContainer
import com.opendoc.scanner.feature.camera.CameraWorkspaceScreen
import com.opendoc.scanner.feature.editor.PageEditorScreen
import com.opendoc.scanner.feature.library.LibraryScreen
import com.opendoc.scanner.feature.library.TrashScreen
import com.opendoc.scanner.feature.pdftools.ExportDocumentScreen
import com.opendoc.scanner.feature.pdftools.PdfSuiteScreen
import com.opendoc.scanner.feature.pdftools.PdfToolkitWorkbenchScreen
import com.opendoc.scanner.feature.settings.SettingsScreen
import com.opendoc.scanner.feature.tools.LanTransferScreen
import com.opendoc.scanner.feature.tools.OcrAndTranslateScreen
import com.opendoc.scanner.feature.tools.SpecializedToolScreen
import com.opendoc.scanner.feature.tools.ToolsHubScreen
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.File

@Composable
fun OpenDocAppShell(
    container: AppContainer,
    preferences: UserPreferences,
    pendingOpenedDocId: String?,
    onPendingDocHandled: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val scope = rememberCoroutineScope()

    LaunchedEffect(pendingOpenedDocId) {
        if (!pendingOpenedDocId.isNullOrBlank()) {
            navController.navigate(OpenDocRoute.Editor(pendingOpenedDocId))
            onPendingDocHandled()
        }
    }

    val topLevelDestinations = listOf(
        OpenDocNavDestination("library", "Library", OpenDocIcons.Documents),
        OpenDocNavDestination("tools", "Tools", OpenDocIcons.Tools),
        OpenDocNavDestination("pdf", "PDF Suite", OpenDocIcons.PdfSuite),
        OpenDocNavDestination("settings", "Settings", OpenDocIcons.Settings)
    )

    val selectedTopId = when {
        currentDest?.hasRoute<OpenDocRoute.Tools>() == true -> "tools"
        currentDest?.hasRoute<OpenDocRoute.PdfSuite>() == true -> "pdf"
        currentDest?.hasRoute<OpenDocRoute.Settings>() == true -> "settings"
        currentDest?.hasRoute<OpenDocRoute.Library>() == true -> "library"
        else -> null
    }

    Scaffold(
        containerColor = OpenDocTheme.colors.surfaceCanvas,
        bottomBar = {
            if (selectedTopId != null) {
                OpenDocBottomNavBar(
                    destinations = topLevelDestinations,
                    selectedId = selectedTopId,
                    onSelect = { id ->
                        val target: OpenDocRoute = when (id) {
                            "tools" -> OpenDocRoute.Tools
                            "pdf" -> OpenDocRoute.PdfSuite
                            "settings" -> OpenDocRoute.Settings
                            else -> OpenDocRoute.Library
                        }
                        navController.navigate(target) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onScanClick = {
                        navController.navigate(OpenDocRoute.Camera(CaptureMode.SINGLE_DOC.name))
                    }
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = OpenDocRoute.Library,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable<OpenDocRoute.Library> {
                LibraryScreen(
                    repository = container.repository,
                    onImportImages = { uris, folderId ->
                        container.intakeManager.importImages(uris, folderId, preferences.defaultFilter)
                    },
                    onImportFile = { uri, folderId ->
                        container.intakeManager.importFile(uri, folderId)
                    },
                    onOpenCamera = { mode, folderId ->
                        navController.navigate(OpenDocRoute.Camera(mode.name, folderId = folderId))
                    },
                    onOpenDocument = { docId ->
                        navController.navigate(OpenDocRoute.Editor(docId))
                    },
                    onOpenPdfSuite = {
                        navController.navigate(OpenDocRoute.PdfSuite) { launchSingleTop = true }
                    },
                    onOpenTools = {
                        navController.navigate(OpenDocRoute.Tools) { launchSingleTop = true }
                    },
                    onOpenTrash = {
                        navController.navigate(OpenDocRoute.Trash)
                    }
                )
            }

            composable<OpenDocRoute.Trash> {
                TrashScreen(
                    repository = container.repository,
                    onBack = { navController.popBackStack() }
                )
            }

            composable<OpenDocRoute.Tools> {
                ToolsHubScreen(
                    onOpenCamera = { mode ->
                        navController.navigate(OpenDocRoute.Camera(mode.name))
                    },
                    onOpenSpecialTool = { toolId ->
                        navController.navigate(OpenDocRoute.SpecialTool(toolId))
                    },
                    onOpenOcrTranslate = {
                        navController.navigate(OpenDocRoute.Ocr())
                    },
                    onOpenPdfSuite = {
                        navController.navigate(OpenDocRoute.PdfSuite) { launchSingleTop = true }
                    },
                    onOpenLanTransfer = {
                        navController.navigate(OpenDocRoute.LanTransfer)
                    }
                )
            }

            composable<OpenDocRoute.PdfSuite> {
                PdfSuiteScreen(
                    onSelectUtility = { utilId ->
                        navController.navigate(OpenDocRoute.PdfTool(utilId))
                    }
                )
            }

            composable<OpenDocRoute.Settings> {
                SettingsScreen(
                    preferences = preferences,
                    preferencesStore = container.preferencesStore,
                    vault = container.vault,
                    ocrEngine = container.ocrEngine
                )
            }

            composable<OpenDocRoute.Camera> { entry ->
                val route = entry.toRoute<OpenDocRoute.Camera>()
                val mode = CaptureMode.entries.firstOrNull { it.name == route.modeName }
                    ?: CaptureMode.SINGLE_DOC
                CameraWorkspaceScreen(
                    initialMode = mode,
                    cvProcessor = container.cvProcessor,
                    onCapturedBitmapsReady = { usedMode, bitmaps, note ->
                        container.intakeManager.ingestCapturedBitmaps(
                            mode = usedMode,
                            bitmaps = bitmaps,
                            folderId = route.folderId,
                            appendToDocumentId = route.appendDocumentId,
                            timestampNote = note,
                            defaultFilter = preferences.defaultFilter
                        )
                    },
                    onQrScanned = { fmt, raw ->
                        scope.launch {
                            val category = when {
                                raw.startsWith("http://") || raw.startsWith("https://") -> "URL"
                                raw.startsWith("WIFI:") -> "Wi-Fi"
                                raw.startsWith("BEGIN:VCARD") -> "Contact"
                                else -> "Text"
                            }
                            container.repository.addQrHistory(fmt, raw, category)
                        }
                    },
                    onBack = { navController.popBackStack() },
                    onOpenDocument = { docId ->
                        navController.navigate(OpenDocRoute.Editor(docId)) {
                            popUpTo<OpenDocRoute.Camera> { inclusive = true }
                        }
                    }
                )
            }

            composable<OpenDocRoute.Editor> { entry ->
                val route = entry.toRoute<OpenDocRoute.Editor>()
                PageEditorScreen(
                    documentId = route.documentId,
                    repository = container.repository,
                    vault = container.vault,
                    cvProcessor = container.cvProcessor,
                    onAddPageFromCamera = { docId ->
                        navController.navigate(
                            OpenDocRoute.Camera(
                                modeName = CaptureMode.SINGLE_DOC.name,
                                appendDocumentId = docId
                            )
                        )
                    },
                    onExportDocument = { docId ->
                        navController.navigate(OpenDocRoute.Export(docId))
                    },
                    onRunOcr = { docId, pageId ->
                        navController.navigate(OpenDocRoute.Ocr(documentId = docId, pageId = pageId))
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable<OpenDocRoute.Export> { entry ->
                val route = entry.toRoute<OpenDocRoute.Export>()
                ExportDocumentScreen(
                    documentId = route.documentId,
                    repository = container.repository,
                    vault = container.vault,
                    cvProcessor = container.cvProcessor,
                    pdfEngine = container.pdfEngine,
                    officeEngine = container.officeEngine,
                    onBack = { navController.popBackStack() }
                )
            }

            composable<OpenDocRoute.Ocr> { entry ->
                val route = entry.toRoute<OpenDocRoute.Ocr>()
                OcrAndTranslateScreen(
                    documentId = route.documentId,
                    pageId = route.pageId,
                    defaultLanguages = preferences.defaultOcrLanguages,
                    repository = container.repository,
                    vault = container.vault,
                    ocrEngine = container.ocrEngine,
                    officeEngine = container.officeEngine,
                    onBack = { navController.popBackStack() }
                )
            }

            composable<OpenDocRoute.PdfTool> { entry ->
                val route = entry.toRoute<OpenDocRoute.PdfTool>()
                PdfToolkitWorkbenchScreen(
                    utilityId = route.utilityId,
                    repository = container.repository,
                    vault = container.vault,
                    cvProcessor = container.cvProcessor,
                    pdfEngine = container.pdfEngine,
                    onOpenDocumentInEditor = { docId ->
                        navController.navigate(OpenDocRoute.Editor(docId))
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable<OpenDocRoute.SpecialTool> { entry ->
                val route = entry.toRoute<OpenDocRoute.SpecialTool>()
                SpecializedToolScreen(
                    toolId = route.toolId,
                    repository = container.repository,
                    vault = container.vault,
                    cvProcessor = container.cvProcessor,
                    ocrEngine = container.ocrEngine,
                    officeEngine = container.officeEngine,
                    templateGenerator = container.templateGenerator,
                    onBack = { navController.popBackStack() }
                )
            }

            composable<OpenDocRoute.LanTransfer> {
                LanTransferScreen(
                    repository = container.repository,
                    vault = container.vault,
                    pdfEngine = container.pdfEngine,
                    onImportUploadedFile = { fileName, tempFile ->
                        runBlocking {
                            val copied = File(container.vault.exportsDir, fileName)
                            tempFile.copyTo(copied, overwrite = true)
                            container.intakeManager.importFile(Uri.fromFile(copied), null).isSuccess
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
