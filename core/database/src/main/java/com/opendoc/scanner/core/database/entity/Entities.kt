package com.opendoc.scanner.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "folders",
    indices = [Index("parent_id"), Index("deleted_at")]
)
data class FolderEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "parent_id") val parentId: String? = null,
    val name: String,
    @ColumnInfo(name = "color_hex") val colorHex: String = "#3B4F8C",
    @ColumnInfo(name = "is_locked") val isLocked: Boolean = false,
    @ColumnInfo(name = "pin_hash") val pinHash: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null
)

@Entity(
    tableName = "documents",
    foreignKeys = [
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folder_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("folder_id"), Index("deleted_at"), Index("updated_at")]
)
data class DocumentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "folder_id") val folderId: String? = null,
    val title: String,
    @ColumnInfo(name = "source_type") val sourceType: String,
    @ColumnInfo(name = "cover_page_id") val coverPageId: String? = null,
    @ColumnInfo(name = "is_pinned") val isPinned: Boolean = false,
    @ColumnInfo(name = "is_locked") val isLocked: Boolean = false,
    @ColumnInfo(name = "pin_hash") val pinHash: String? = null,
    @ColumnInfo(name = "pdf_settings_json") val pdfSettingsJson: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null
)

@Entity(
    tableName = "pages",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["document_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("document_id"), Index("page_index")]
)
data class PageEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "document_id") val documentId: String,
    @ColumnInfo(name = "page_index") val pageIndex: Int,
    @ColumnInfo(name = "raw_image_path") val rawImagePath: String,
    @ColumnInfo(name = "processed_image_path") val processedImagePath: String,
    @ColumnInfo(name = "thumb_path") val thumbPath: String,
    @ColumnInfo(name = "quad_points_json") val quadPointsJson: String,
    @ColumnInfo(name = "rotation_deg") val rotationDeg: Int = 0,
    @ColumnInfo(name = "fine_angle_deg") val fineAngleDeg: Float = 0f,
    @ColumnInfo(name = "filter_type") val filterType: String = "ENHANCE",
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val sharpness: Float = 0f,
    @ColumnInfo(name = "ocr_text") val ocrText: String = "",
    @ColumnInfo(name = "ocr_boxes_json") val ocrBoxesJson: String = "[]",
    @ColumnInfo(name = "width_px") val widthPx: Int = 0,
    @ColumnInfo(name = "height_px") val heightPx: Int = 0,
    @ColumnInfo(name = "file_size_bytes") val fileSizeBytes: Long = 0L,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "page_annotations",
    foreignKeys = [
        ForeignKey(
            entity = PageEntity::class,
            parentColumns = ["id"],
            childColumns = ["page_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("page_id")]
)
data class PageAnnotationEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "page_id") val pageId: String,
    val kind: String,
    @ColumnInfo(name = "payload_json") val payloadJson: String,
    @ColumnInfo(name = "norm_x") val normX: Float,
    @ColumnInfo(name = "norm_y") val normY: Float,
    @ColumnInfo(name = "norm_w") val normW: Float,
    @ColumnInfo(name = "norm_h") val normH: Float,
    @ColumnInfo(name = "rotation_deg") val rotationDeg: Float = 0f,
    @ColumnInfo(name = "z_index") val zIndex: Int = 0
)

@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "color_hex") val colorHex: String = "#3B4F8C"
)

@Entity(
    tableName = "document_tags",
    primaryKeys = ["document_id", "tag_id"],
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["document_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TagEntity::class,
            parentColumns = ["id"],
            childColumns = ["tag_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tag_id")]
)
data class DocumentTagCrossRef(
    @ColumnInfo(name = "document_id") val documentId: String,
    @ColumnInfo(name = "tag_id") val tagId: String
)

@Fts4
@Entity(tableName = "page_ocr_fts")
data class PageOcrFtsEntity(
    @ColumnInfo(name = "page_id") val pageId: String,
    @ColumnInfo(name = "document_id") val documentId: String,
    @ColumnInfo(name = "doc_title") val docTitle: String,
    @ColumnInfo(name = "ocr_text") val ocrText: String
)

@Entity(tableName = "signatures_stamps")
data class SignatureStampEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val label: String,
    @ColumnInfo(name = "png_path") val pngPath: String,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(tableName = "qr_history")
data class QrHistoryEntity(
    @PrimaryKey val id: String,
    val format: String,
    @ColumnInfo(name = "raw_value") val rawValue: String,
    val category: String,
    @ColumnInfo(name = "scanned_at") val scannedAt: Long
)
