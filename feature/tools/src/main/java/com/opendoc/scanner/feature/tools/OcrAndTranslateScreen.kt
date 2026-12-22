package com.opendoc.scanner.feature.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import com.opendoc.scanner.core.ocr.OfflineOcrEngine
import com.opendoc.scanner.core.ocr.StructuredDocumentParsers
import com.opendoc.scanner.core.ocr.TranslationDirection
import com.opendoc.scanner.core.office.OfficeExportEngine
import com.opendoc.scanner.core.office.OfficePageInput
import com.opendoc.scanner.core.storage.LocalFileVault
import kotlinx.coroutines.launch

@Composable
fun OcrAndTranslateScreen(
    documentId: String?,
    pageId: String?,
    defaultLanguages: String,
    repository: OpenDocRepository,
    vault: LocalFileVault,
    ocrEngine: OfflineOcrEngine,
    officeEngine: OfficeExportEngine,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens
    val scope = rememberCoroutineScope()

    var installedLangs by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedLangs by remember { mutableStateOf(defaultLanguages) }
    var extractedText by remember { mutableStateOf("") }
    var translatedText by remember { mutableStateOf("") }
    var direction by remember { mutableStateOf(TranslationDirection.EN_TO_ID) }
    var customGlossary by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var isRunning by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val glossaryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("Could not read glossary file.")
                    customGlossary = StructuredDocumentParsers.parseCustomGlossaryTsv(content)
                    statusBanner = "Loaded ${customGlossary.size} offline glossary entries."
                }.onFailure { errorMsg = it.message }
            }
        }
    }

    LaunchedEffect(documentId, pageId) {
        installedLangs = ocrEngine.ensureBundledModels()
        if (pageId != null) {
            extractedText = repository.getPageById(pageId)?.ocrText.orEmpty()
        } else if (documentId != null) {
            val pages = repository.getPages(documentId)
            extractedText = pages.mapIndexed { idx, p ->
                if (p.ocrText.isNotBlank()) "--- Page ${idx + 1} ---\n${p.ocrText}" else ""
            }.filter { it.isNotBlank() }.joinToString("\n\n")
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceCanvas)
    ) {
        OpenDocTopBar(
            title = "Offline OCR & Translation",
            subtitle = "Tesseract LSTM (${installedLangs.joinToString("+").ifEmpty { "loading" }})",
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

            if (!statusBanner.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(dimens.radiusCard),
                        color = colors.statusSuccessContainer,
                        border = BorderStroke(dimens.hairlineBorder, colors.statusSuccess.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = statusBanner!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.statusSuccess,
                            modifier = Modifier.padding(dimens.spaceMd)
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("eng+ind", "eng", "ind").forEach { code ->
                        FilterChip(
                            selected = selectedLangs == code,
                            onClick = { selectedLangs = code },
                            label = { Text(code.uppercase()) }
                        )
                    }
                }
            }

            if (documentId != null) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(dimens.spaceSm)
                    ) {
                        if (pageId != null) {
                            OpenDocPrimaryButton(
                                label = "OCR Current Page",
                                loading = isRunning,
                                onClick = {
                                    scope.launch {
                                        isRunning = true
                                        errorMsg = null
                                        runCatching {
                                            val page = repository.getPageById(pageId)
                                                ?: error("Page not found.")
                                            val bmp = vault.loadBitmap(page.processedImagePath, 2200)
                                                ?: error("Image missing.")
                                            val res = ocrEngine.recognizeBitmap(bmp, selectedLangs)
                                            bmp.recycle()
                                            extractedText = res.fullText
                                            repository.updatePage(page.copy(ocrText = res.fullText, ocrBoxes = res.words))
                                            statusBanner = "Extracted ${res.words.size} words offline and indexed for full-text search."
                                        }.onFailure { errorMsg = it.message }
                                        isRunning = false
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OpenDocSecondaryButton(
                            label = "Batch OCR All Pages",
                            enabled = !isRunning,
                            onClick = {
                                scope.launch {
                                    isRunning = true
                                    errorMsg = null
                                    runCatching {
                                        val pages = repository.getPages(documentId)
                                        val sb = StringBuilder()
                                        var totalWords = 0
                                        pages.forEachIndexed { idx, p ->
                                            val bmp = vault.loadBitmap(p.processedImagePath, 2200) ?: return@forEachIndexed
                                            val res = ocrEngine.recognizeBitmap(bmp, selectedLangs)
                                            bmp.recycle()
                                            repository.updatePage(p.copy(ocrText = res.fullText, ocrBoxes = res.words))
                                            totalWords += res.words.size
                                            sb.append("--- Page ${idx + 1} ---\n").append(res.fullText).append("\n\n")
                                        }
                                        extractedText = sb.toString().trim()
                                        statusBanner = "Batch OCR complete across ${pages.size} pages ($totalWords words indexed)."
                                    }.onFailure { errorMsg = it.message }
                                    isRunning = false
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item { OpenDocSectionHeader(title = "Extracted & Editable Text") }
            item {
                OutlinedTextField(
                    value = extractedText,
                    onValueChange = { extractedText = it },
                    placeholder = { Text("Run offline OCR on a scanned page, or paste text to translate/export locally...") },
                    minLines = 7,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(dimens.spaceSm)
                ) {
                    OpenDocSecondaryButton(
                        label = "Copy Text",
                        enabled = extractedText.isNotBlank(),
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("OpenDoc OCR", extractedText))
                            statusBanner = "Copied text to clipboard."
                        },
                        modifier = Modifier.weight(1f)
                    )
                    OpenDocSecondaryButton(
                        label = "Save .DOCX",
                        enabled = extractedText.isNotBlank(),
                        onClick = {
                            scope.launch {
                                runCatching {
                                    val out = officeEngine.exportToDocx(
                                        documentTitle = "OCR Extract",
                                        pages = listOf(OfficePageInput("OCR", extractedText)),
                                        embedImages = false,
                                        outputFile = vault.newExportFile("OCR_Extract", "docx")
                                    )
                                    vault.saveFileToDownloads(out, out.name, "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                                    statusBanner = "Saved editable Word file ${out.name} to Downloads."
                                }.onFailure { errorMsg = it.message }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    OpenDocSecondaryButton(
                        label = "Save .TXT",
                        enabled = extractedText.isNotBlank(),
                        onClick = {
                            scope.launch {
                                runCatching {
                                    val out = officeEngine.exportToText(
                                        title = "OCR Extract",
                                        pageTexts = listOf(extractedText),
                                        asMarkdown = false,
                                        outputFile = vault.newExportFile("OCR_Extract", "txt")
                                    )
                                    vault.saveFileToDownloads(out, out.name, "text/plain")
                                    statusBanner = "Saved ${out.name} to Downloads."
                                }.onFailure { errorMsg = it.message }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item { OpenDocSectionHeader(title = "100% Offline Translation (EN / ID)") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceSm)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TranslationDirection.entries.forEach { dir ->
                            FilterChip(
                                selected = dir == direction,
                                onClick = { direction = dir },
                                label = { Text(dir.label) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSm)) {
                        OpenDocPrimaryButton(
                            label = "Translate Offline",
                            enabled = extractedText.isNotBlank(),
                            onClick = {
                                translatedText = StructuredDocumentParsers.translateOffline(
                                    sourceText = extractedText,
                                    direction = direction,
                                    customGlossary = customGlossary
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        OpenDocSecondaryButton(
                            label = "Import Glossary (.tsv)",
                            onClick = { glossaryPicker.launch(arrayOf("text/*", "*/*")) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (translatedText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(dimens.radiusCard),
                            color = colors.surfaceCard,
                            border = BorderStroke(dimens.hairlineBorder, colors.outlineSubtle)
                        ) {
                            Column(modifier = Modifier.padding(dimens.spaceMd)) {
                                Text(
                                    text = "Offline translation output",
                                    style = OpenDocMonoDataStyle,
                                    color = colors.brandPrimary
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = translatedText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
