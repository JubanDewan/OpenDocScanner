package com.opendoc.scanner.feature.tools

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.opendoc.scanner.core.database.OpenDocRepository
import com.opendoc.scanner.core.designsystem.components.OpenDocErrorBanner
import com.opendoc.scanner.core.designsystem.components.OpenDocPrimaryButton
import com.opendoc.scanner.core.designsystem.components.OpenDocSecondaryButton
import com.opendoc.scanner.core.designsystem.components.OpenDocSectionHeader
import com.opendoc.scanner.core.designsystem.components.OpenDocTopBar
import com.opendoc.scanner.core.designsystem.icons.OpenDocIcons
import com.opendoc.scanner.core.designsystem.theme.OpenDocMonoDataStyle
import com.opendoc.scanner.core.designsystem.theme.OpenDocTheme
import com.opendoc.scanner.core.lan.LanDocumentSummary
import com.opendoc.scanner.core.lan.LanTransferServer
import com.opendoc.scanner.core.model.PdfExportConfig
import com.opendoc.scanner.core.pdf.OpenDocPdfEngine
import com.opendoc.scanner.core.pdf.PdfSourcePage
import com.opendoc.scanner.core.storage.LocalFileVault
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LanTransferScreen(
    repository: OpenDocRepository,
    vault: LocalFileVault,
    pdfEngine: OpenDocPdfEngine,
    onImportUploadedFile: (fileName: String, tempFile: File) -> Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens

    var server by remember { mutableStateOf<LanTransferServer?>(null) }
    var serverUrl by remember { mutableStateOf<String?>(null) }
    var pinCode by remember { mutableStateOf<String?>(null) }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var logs by remember { mutableStateOf<List<String>>(emptyList()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun stopServer() {
        server?.stopPortal()
        server = null
        serverUrl = null
        pinCode = null
        qrBitmap?.recycle()
        qrBitmap = null
    }

    DisposableEffect(Unit) {
        onDispose { stopServer() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceCanvas)
    ) {
        OpenDocTopBar(
            title = "Send to PC (Wi-Fi LAN)",
            subtitle = "Zero cloud, direct local browser portal",
            navigationIcon = OpenDocIcons.Back,
            navigationDescription = "Back",
            onNavigationClick = {
                stopServer()
                onBack()
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(dimens.spaceLg),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceMd)
        ) {
            if (!errorMsg.isNullOrBlank()) {
                item { OpenDocErrorBanner(errorMsg!!, "Dismiss", onRecover = { errorMsg = null }) }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(dimens.radiusCard),
                    color = colors.surfaceCard,
                    border = BorderStroke(dimens.hairlineBorder, colors.outlineSubtle)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(dimens.spaceLg),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (server == null) {
                            Text(
                                text = "Local Wi-Fi Portal Stopped",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onSurface
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Start a temporary HTTP server on your local Wi-Fi network so any PC or Mac browser can download clean PDFs or upload files directly to this phone.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceMuted
                            )
                            Spacer(Modifier.height(dimens.spaceLg))
                            OpenDocPrimaryButton(
                                label = "Start Local Wi-Fi Server",
                                onClick = {
                                    errorMsg = null
                                    runCatching {
                                        val ip = LanTransferServer.resolveLocalIpv4Address()
                                        val port = 8089
                                        val srv = LanTransferServer(
                                            port = port,
                                            listDocuments = {
                                                runBlocking {
                                                    val fmt = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault())
                                                    repository.observeDocuments(null, includeAllFolders = true)
                                                        .first()
                                                        .filter { !it.isLocked }
                                                        .map {
                                                            LanDocumentSummary(
                                                                id = it.id,
                                                                title = it.title,
                                                                pageCount = it.pageCount,
                                                                updatedLabel = fmt.format(Date(it.updatedAt))
                                                            )
                                                        }
                                                }
                                            },
                                            buildPdfForDocument = { docId ->
                                                runBlocking {
                                                    val doc = repository.getDocumentById(docId) ?: return@runBlocking null
                                                    if (doc.isLocked) return@runBlocking null
                                                    val pages = repository.getPages(docId)
                                                    if (pages.isEmpty()) return@runBlocking null
                                                    pdfEngine.createCleanPdf(
                                                        pages = pages.map { PdfSourcePage(it.processedImagePath, it.ocrText, it.ocrBoxes) },
                                                        config = PdfExportConfig(),
                                                        outputFile = vault.newExportFile(doc.title, "pdf")
                                                    )
                                                }
                                            },
                                            onFileUploaded = onImportUploadedFile,
                                            onTransferEvent = { ev -> logs = listOf(ev) + logs.take(20) }
                                        )
                                        srv.startPortal()
                                        val url = "http://$ip:$port"
                                        server = srv
                                        serverUrl = url
                                        pinCode = srv.sessionPin
                                        qrBitmap = generateQrBitmap("$url/?pin=${srv.sessionPin}", 540)
                                        logs = listOf("Server listening at $url") + logs
                                    }.onFailure { errorMsg = it.message ?: "Could not bind LAN port." }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            Text(
                                text = "Portal Active on Local Wi-Fi",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.statusSuccess
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = serverUrl.orEmpty(),
                                style = OpenDocMonoDataStyle,
                                color = colors.brandPrimary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "One-Time PIN: ${pinCode.orEmpty()}",
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.onSurface
                            )
                            Spacer(Modifier.height(12.dp))
                            qrBitmap?.let { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "LAN Portal QR code",
                                    modifier = Modifier.size(196.dp)
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            OpenDocSecondaryButton(
                                label = "Stop Server",
                                onClick = { stopServer() },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            if (logs.isNotEmpty()) {
                item { OpenDocSectionHeader(title = "Transfer Activity") }
                items(logs) { line ->
                    Text(line, style = OpenDocMonoDataStyle, color = colors.onSurfaceMuted)
                }
            }
        }
    }
}
