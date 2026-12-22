package com.opendoc.scanner.feature.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.opendoc.scanner.core.designsystem.components.OpenDocSectionHeader
import com.opendoc.scanner.core.designsystem.components.OpenDocToolRow
import com.opendoc.scanner.core.designsystem.components.OpenDocTopBar
import com.opendoc.scanner.core.designsystem.icons.OpenDocIcons
import com.opendoc.scanner.core.designsystem.icons.OpenDocToolIcons
import com.opendoc.scanner.core.designsystem.theme.OpenDocTheme
import com.opendoc.scanner.core.model.CaptureMode

private data class ToolEntry(
    val id: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val captureMode: CaptureMode? = null
)

@Composable
fun ToolsHubScreen(
    onOpenCamera: (CaptureMode) -> Unit,
    onOpenSpecialTool: (String) -> Unit,
    onOpenOcrTranslate: () -> Unit,
    onOpenPdfSuite: () -> Unit,
    onOpenLanTransfer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens

    val scanModes = listOf(
        ToolEntry("single", "Smart Scan", "Auto edge detection and perspective warp", OpenDocIcons.Scan, CaptureMode.SINGLE_DOC),
        ToolEntry("batch", "Batch Scan", "Continuous multi-page document scanning", OpenDocToolIcons.Batch, CaptureMode.BATCH_DOC),
        ToolEntry("id_card", "ID Cards & Passports", "Front and back card composite on A4 sheet", OpenDocToolIcons.IdCard, CaptureMode.ID_CARD),
        ToolEntry("book", "Book Mode", "Auto-split two-page open book spreads", OpenDocToolIcons.Book, CaptureMode.BOOK),
        ToolEntry("slides", "Slides / PPT", "Trapezoid and moire cleanup for screens", OpenDocToolIcons.Slides, CaptureMode.SLIDES),
        ToolEntry("whiteboard", "Whiteboard", "Glare reduction and crisp marker contrast", OpenDocToolIcons.Whiteboard, CaptureMode.WHITEBOARD),
        ToolEntry("exam", "Exam Paper & Quiz", "Remove handwriting and compile clean sheets", OpenDocToolIcons.ExamPaper, CaptureMode.EXAM_PAPER),
        ToolEntry("timestamp", "Timestamp Camera", "Field photo with date, time, and note overlay", OpenDocToolIcons.Timestamp, CaptureMode.TIMESTAMP)
    )

    val recognitionTools = listOf(
        ToolEntry("id_photo", "ID Photo Maker", "Local background replacement and 6-up print sheet", OpenDocToolIcons.IdPhoto),
        ToolEntry("ocr", "Extract Text & Translate", "Offline Tesseract LSTM OCR and EN/ID translation", OpenDocToolIcons.OcrText),
        ToolEntry("table", "Scan to Excel (Table)", "Detect table cells into editable .xlsx and .csv", OpenDocToolIcons.TableExcel),
        ToolEntry("formula", "Formula Capture & LaTeX", "Extract math notation into editable LaTeX", OpenDocToolIcons.Formula),
        ToolEntry("receipt", "Receipt & Invoice Parser", "Itemize thermal receipts into .xlsx or .csv", OpenDocToolIcons.Receipt),
        ToolEntry("count", "CountCam", "Automatic contour counting with manual tap edit", OpenDocToolIcons.CountCam),
        ToolEntry("restore", "Restore Old Photo", "Local speckle repair, denoise, and color balance", OpenDocToolIcons.RestorePhoto),
        ToolEntry("qr", "QR & Barcode Studio", "Generate offline QR codes and view scan history", OpenDocToolIcons.QrCode)
    )

    val conversionTools = listOf(
        ToolEntry("pdf_suite", "PDF & Office Conversion", "Export clean PDF, Word, Excel, PPTX, Long Image", OpenDocIcons.PdfSuite),
        ToolEntry("templates", "Printable PDF Templates", "Clean Resume/CV, Invoice, Lined & 5mm Grid PDFs", OpenDocToolIcons.Template),
        ToolEntry("lan", "Send to PC (Wi-Fi LAN)", "Local HTTP portal with QR and one-time PIN", OpenDocToolIcons.LanPc)
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceCanvas)
    ) {
        OpenDocTopBar(
            title = "All Tools",
            subtitle = "Every utility unlocked offline"
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = dimens.spaceLg, vertical = dimens.spaceMd),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceSm)
        ) {
            item { OpenDocSectionHeader(title = "Capture & Specialized Modes") }
            items(scanModes, key = { it.id }) { tool ->
                OpenDocToolRow(
                    icon = tool.icon,
                    title = tool.title,
                    description = tool.description,
                    onClick = { tool.captureMode?.let(onOpenCamera) }
                )
            }

            item { OpenDocSectionHeader(title = "Recognition & Image Utilities") }
            items(recognitionTools, key = { it.id }) { tool ->
                OpenDocToolRow(
                    icon = tool.icon,
                    title = tool.title,
                    description = tool.description,
                    onClick = {
                        if (tool.id == "ocr") onOpenOcrTranslate() else onOpenSpecialTool(tool.id)
                    }
                )
            }

            item { OpenDocSectionHeader(title = "Conversion, Templates & Transfer") }
            items(conversionTools, key = { it.id }) { tool ->
                OpenDocToolRow(
                    icon = tool.icon,
                    title = tool.title,
                    description = tool.description,
                    onClick = {
                        when (tool.id) {
                            "lan" -> onOpenLanTransfer()
                            "pdf_suite" -> onOpenPdfSuite()
                            else -> onOpenSpecialTool(tool.id)
                        }
                    }
                )
            }
        }
    }
}
