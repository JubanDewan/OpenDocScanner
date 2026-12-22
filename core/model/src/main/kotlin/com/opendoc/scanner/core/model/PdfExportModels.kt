package com.opendoc.scanner.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class PdfPageSize(
    val displayName: String,
    val widthPt: Float,
    val heightPt: Float
) {
    AUTO_FIT("Auto-fit image", 0f, 0f),
    A4("A4 (210 x 297 mm)", 595.28f, 841.89f),
    A3("A3 (297 x 420 mm)", 841.89f, 1190.55f),
    A5("A5 (148 x 210 mm)", 419.53f, 595.28f),
    B5("B5 (176 x 250 mm)", 498.90f, 708.66f),
    LETTER("US Letter (8.5 x 11 in)", 612f, 792f),
    LEGAL("US Legal (8.5 x 14 in)", 612f, 1008f),
    BUSINESS_CARD("Business Card (85 x 55 mm)", 240.94f, 155.91f),
    CUSTOM("Custom size", 595.28f, 841.89f)
}

@Serializable
enum class PageOrientation(val displayName: String) {
    AUTO("Auto"),
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape")
}

@Serializable
enum class PageMargin(val displayName: String, val marginPt: Float) {
    NONE("No margin", 0f),
    SMALL("Small (8 mm)", 22.68f),
    NORMAL("Normal (15 mm)", 42.52f)
}

@Serializable
enum class CompressionPreset(
    val displayName: String,
    val maxDpi: Int,
    val jpegQuality: Int
) {
    ORIGINAL("Original (Lossless / Full)", 300, 96),
    HIGH("High Quality (200 DPI)", 200, 88),
    MEDIUM("Medium (150 DPI)", 150, 75),
    COMPACT("Compact (100 DPI)", 100, 58)
}

@Serializable
enum class ExportFormat(val extension: String, val mimeType: String, val displayName: String) {
    PDF("pdf", "application/pdf", "PDF Document"),
    JPEG("jpg", "image/jpeg", "JPEG Image"),
    PNG("png", "image/png", "PNG Image"),
    LONG_IMAGE("jpg", "image/jpeg", "Long Vertical Image"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "Word (.docx)"),
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Excel (.xlsx)"),
    PPTX("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation", "PowerPoint (.pptx)"),
    CSV("csv", "text/csv", "CSV Spreadsheet"),
    TXT("txt", "text/plain", "Plain Text (.txt)"),
    MARKDOWN("md", "text/markdown", "Markdown (.md)")
}

@Serializable
data class UserWatermarkConfig(
    val enabled: Boolean = false,
    val text: String = "",
    val colorArgb: Long = 0x553B4F8CL,
    val angleDeg: Float = -35f,
    val fontSizePt: Float = 28f,
    val tiled: Boolean = true
)

@Serializable
data class PdfExportConfig(
    val pageSize: PdfPageSize = PdfPageSize.A4,
    val customWidthPt: Float = 595.28f,
    val customHeightPt: Float = 841.89f,
    val orientation: PageOrientation = PageOrientation.AUTO,
    val margin: PageMargin = PageMargin.NONE,
    val compression: CompressionPreset = CompressionPreset.ORIGINAL,
    val includePageNumbers: Boolean = false,
    val headerText: String = "",
    val footerText: String = "",
    val embedSearchableOcr: Boolean = true,
    val password: String? = null,
    val userWatermark: UserWatermarkConfig = UserWatermarkConfig()
)
