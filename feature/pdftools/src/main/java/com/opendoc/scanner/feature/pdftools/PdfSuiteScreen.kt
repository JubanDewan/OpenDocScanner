package com.opendoc.scanner.feature.pdftools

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

private data class PdfUtility(
    val id: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val meta: String
)

@Composable
fun PdfSuiteScreen(
    onSelectUtility: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OpenDocTheme.colors
    val dimens = OpenDocTheme.dimens

    val corePdfOps = listOf(
        PdfUtility("viewer", "View & Edit PDF", "Inspect, sign, annotate, and redact PDFs locally", OpenDocIcons.PdfSuite, "PDF"),
        PdfUtility("merge", "Merge Files", "Combine multiple PDFs and scans in custom order", OpenDocToolIcons.Merge, "2+"),
        PdfUtility("split", "Split & Extract Pages", "Extract selected pages or page ranges to new PDF", OpenDocToolIcons.Split, "1-N"),
        PdfUtility("compress", "Compress PDF", "Re-compress at Original, 200, 150, or 100 DPI", OpenDocToolIcons.Compress, "DPI"),
        PdfUtility("encrypt", "PDF Password & Decrypt", "Protect with AES-256 or remove existing password", OpenDocIcons.Lock, "AES")
    )

    val markupAndExportOps = listOf(
        PdfUtility("sign", "E-Signature & Stamps", "Draw or scan signatures onto any document", OpenDocToolIcons.Signature, "PNG"),
        PdfUtility("watermark", "Custom User Watermark", "Add optional personal verification text overlay", OpenDocToolIcons.Watermark, "TXT"),
        PdfUtility("pdf_to_img", "PDF to Images", "Render pages to full-resolution PNG or JPEG", OpenDocToolIcons.ImportImage, "300"),
        PdfUtility("long_image", "PDF to Long Image", "Stitch multi-page docs into one vertical image", OpenDocToolIcons.LongImage, "1xN"),
        PdfUtility("collage", "Page Collage", "Arrange 2, 4, 6, or 9 pages per A4/Letter sheet", OpenDocToolIcons.Collage, "A4")
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceCanvas)
    ) {
        OpenDocTopBar(
            title = "PDF Suite",
            subtitle = "Zero watermark, full resolution output"
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = dimens.spaceLg, vertical = dimens.spaceMd),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceSm)
        ) {
            item { OpenDocSectionHeader(title = "Document Operations") }
            items(corePdfOps, key = { it.id }) { item ->
                OpenDocToolRow(
                    icon = item.icon,
                    title = item.title,
                    description = item.description,
                    trailingMeta = item.meta,
                    onClick = { onSelectUtility(item.id) }
                )
            }

            item { OpenDocSectionHeader(title = "Markup, Imaging & Layout") }
            items(markupAndExportOps, key = { it.id }) { item ->
                OpenDocToolRow(
                    icon = item.icon,
                    title = item.title,
                    description = item.description,
                    trailingMeta = item.meta,
                    onClick = { onSelectUtility(item.id) }
                )
            }
        }
    }
}
