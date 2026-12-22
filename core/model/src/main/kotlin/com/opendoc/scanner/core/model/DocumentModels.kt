package com.opendoc.scanner.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class DocumentSourceType {
    CAMERA_SCAN,
    GALLERY_IMPORT,
    PDF_IMPORT,
    OFFICE_IMPORT,
    TEXT_IMPORT,
    TEMPLATE
}

@Serializable
enum class FilterType(val displayName: String, val shortLabel: String) {
    ORIGINAL("Original", "Original"),
    LIGHTEN("Lighten", "Lighten"),
    ENHANCE("Enhance Color", "Enhance"),
    UHD_PRO("UHD Pro", "UHD Pro"),
    NO_SHADOW("No Shadow", "No Shadow"),
    BW("Black & White", "B&W"),
    ECO("Eco Print", "Eco"),
    GRAYSCALE("Grayscale", "Gray"),
    INVERT("Invert", "Invert"),
    NO_HANDWRITING("No Handwriting", "Clean Ink"),
    ERASE_MARKS("Erase Marks", "No Marks")
}

@Serializable
enum class CaptureMode(val displayName: String, val description: String) {
    SINGLE_DOC("Smart Scan", "Single document with live edge detection"),
    BATCH_DOC("Batch Scan", "Continuous multi-page document capture"),
    ID_CARD("ID Cards", "Front and back card layout on A4 sheet"),
    BOOK("Book", "Two-page open book spread auto-split"),
    SLIDES("Slides", "Projector slide perspective and glare fix"),
    WHITEBOARD("Whiteboard", "Marker clarity and glare suppression"),
    ID_PHOTO("ID Photo", "Passport and official ID portrait creator"),
    EXAM_PAPER("Exam Paper", "Remove handwriting and isolate questions"),
    TIMESTAMP("Timestamp", "Photo with date, time, and custom field note"),
    QR_BARCODE("Scan Code", "QR and 1D/2D barcode reader and generator"),
    COUNT_CAM("CountCam", "Automatic contour counting with manual edit"),
    RECEIPT("Receipt", "Thermal receipt scan and itemized parser"),
    DIRECT_OCR("Extract Text", "Capture directly into editable text"),
    TABLE_EXCEL("Scan to Excel", "Detect table grid and export spreadsheet"),
    FORMULA("Formula", "Capture math formulas into LaTeX or Unicode"),
    RESTORE_PHOTO("Restore Photo", "Denoise, sharpen, and recover old prints")
}

@Serializable
enum class ThemeMode(val displayName: String) {
    SYSTEM("Follow system"),
    LIGHT("Warm Paper (Light)"),
    DARK("Ink Slate (Dark)")
}

@Serializable
data class Point2D(
    val x: Float,
    val y: Float
)

@Serializable
data class QuadPoints(
    val topLeft: Point2D,
    val topRight: Point2D,
    val bottomRight: Point2D,
    val bottomLeft: Point2D
) {
    fun toFloatArray(): FloatArray = floatArrayOf(
        topLeft.x, topLeft.y,
        topRight.x, topRight.y,
        bottomRight.x, bottomRight.y,
        bottomLeft.x, bottomLeft.y
    )

    companion object {
        val FULL_FRAME = QuadPoints(
            topLeft = Point2D(0f, 0f),
            topRight = Point2D(1f, 0f),
            bottomRight = Point2D(1f, 1f),
            bottomLeft = Point2D(0f, 1f)
        )

        fun fromFloatArray(coords: FloatArray): QuadPoints {
            require(coords.size >= 8) { "QuadPoints requires 8 normalized coordinates." }
            return QuadPoints(
                topLeft = Point2D(coords[0].coerceIn(0f, 1f), coords[1].coerceIn(0f, 1f)),
                topRight = Point2D(coords[2].coerceIn(0f, 1f), coords[3].coerceIn(0f, 1f)),
                bottomRight = Point2D(coords[4].coerceIn(0f, 1f), coords[5].coerceIn(0f, 1f)),
                bottomLeft = Point2D(coords[6].coerceIn(0f, 1f), coords[7].coerceIn(0f, 1f))
            )
        }
    }
}

@Serializable
data class Folder(
    val id: String,
    val parentId: String? = null,
    val name: String,
    val colorHex: String = "#3B4F8C",
    val isLocked: Boolean = false,
    val documentCount: Int = 0,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null
)

@Serializable
data class Tag(
    val id: String,
    val name: String,
    val colorHex: String = "#3B4F8C"
)

@Serializable
data class DocumentItem(
    val id: String,
    val folderId: String? = null,
    val title: String,
    val sourceType: DocumentSourceType = DocumentSourceType.CAMERA_SCAN,
    val coverPageId: String? = null,
    val coverThumbPath: String? = null,
    val pageCount: Int = 0,
    val totalSizeBytes: Long = 0L,
    val isPinned: Boolean = false,
    val isLocked: Boolean = false,
    val tags: List<Tag> = emptyList(),
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null
)

@Serializable
data class ScanPage(
    val id: String,
    val documentId: String,
    val pageIndex: Int,
    val rawImagePath: String,
    val processedImagePath: String,
    val thumbPath: String,
    val quadPoints: QuadPoints = QuadPoints.FULL_FRAME,
    val rotationDeg: Int = 0,
    val fineAngleDeg: Float = 0f,
    val filterType: FilterType = FilterType.ENHANCE,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val sharpness: Float = 0f,
    val ocrText: String = "",
    val ocrBoxes: List<OcrWordBox> = emptyList(),
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val updatedAt: Long
)

@Serializable
data class OcrWordBox(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val confidence: Float = 1f
)
