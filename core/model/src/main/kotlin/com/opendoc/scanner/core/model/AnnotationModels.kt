package com.opendoc.scanner.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class AnnotationKind {
    SIGNATURE,
    STAMP,
    FREEHAND_PEN,
    HIGHLIGHTER,
    MOSAIC_REDACT,
    TEXT_BOX,
    SHAPE_ARROW,
    SHAPE_RECT,
    SHAPE_LINE
}

@Serializable
data class PageAnnotation(
    val id: String,
    val pageId: String,
    val kind: AnnotationKind,
    val payloadJson: String,
    val normX: Float,
    val normY: Float,
    val normW: Float,
    val normH: Float,
    val rotationDeg: Float = 0f,
    val zIndex: Int = 0
)

@Serializable
enum class SignatureAssetKind {
    SIGNATURE,
    STAMP
}

@Serializable
data class SignatureAsset(
    val id: String,
    val kind: SignatureAssetKind,
    val label: String,
    val pngPath: String,
    val createdAt: Long
)

@Serializable
data class IdPhotoPreset(
    val id: String,
    val label: String,
    val widthMm: Float,
    val heightMm: Float,
    val dpi: Int = 300
) {
    val widthPx: Int get() = ((widthMm / 25.4f) * dpi).toInt()
    val heightPx: Int get() = ((heightMm / 25.4f) * dpi).toInt()

    companion object {
        val STANDARD_PRESETS = listOf(
            IdPhotoPreset("id_2x3", "2 x 3 cm (ID)", 20f, 30f),
            IdPhotoPreset("id_3x4", "3 x 4 cm (ID)", 30f, 40f),
            IdPhotoPreset("id_4x6", "4 x 6 cm (ID)", 40f, 60f),
            IdPhotoPreset("passport_intl", "Passport (35 x 45 mm)", 35f, 45f),
            IdPhotoPreset("us_passport", "US Visa / Passport (2 x 2 in)", 50.8f, 50.8f),
            IdPhotoPreset("canada_passport", "Canada Passport (50 x 70 mm)", 50f, 70f)
        )
    }
}

@Serializable
data class QrRecord(
    val id: String,
    val format: String,
    val rawValue: String,
    val category: String,
    val scannedAt: Long
)

@Serializable
enum class SortOption(val displayName: String) {
    DATE_MODIFIED_DESC("Newest modified"),
    DATE_CREATED_DESC("Newest created"),
    TITLE_ASC("Name (A-Z)"),
    PAGE_COUNT_DESC("Most pages"),
    SIZE_DESC("Largest file")
}

@Serializable
data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultFilter: FilterType = FilterType.ENHANCE,
    val defaultPdfSize: PdfPageSize = PdfPageSize.A4,
    val defaultCompression: CompressionPreset = CompressionPreset.ORIGINAL,
    val autoCaptureEnabled: Boolean = true,
    val showCameraGrid: Boolean = true,
    val appLockEnabled: Boolean = false,
    val preventScreenshots: Boolean = false,
    val trashRetentionDays: Int = 30,
    val defaultOcrLanguages: String = "eng+ind"
)
