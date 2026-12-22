package com.opendoc.scanner.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.opendoc.scanner.core.database.entity.DocumentEntity
import com.opendoc.scanner.core.database.entity.DocumentTagCrossRef
import com.opendoc.scanner.core.database.entity.FolderEntity
import com.opendoc.scanner.core.database.entity.PageAnnotationEntity
import com.opendoc.scanner.core.database.entity.PageEntity
import com.opendoc.scanner.core.database.entity.PageOcrFtsEntity
import com.opendoc.scanner.core.database.entity.QrHistoryEntity
import com.opendoc.scanner.core.database.entity.SignatureStampEntity
import com.opendoc.scanner.core.database.entity.TagEntity
import kotlinx.coroutines.flow.Flow

data class DocumentSummaryRow(
    @Embedded val doc: DocumentEntity,
    @ColumnInfo(name = "page_count") val pageCount: Int,
    @ColumnInfo(name = "total_size_bytes") val totalSizeBytes: Long,
    @ColumnInfo(name = "cover_thumb_path") val coverThumbPath: String?
)

data class FolderWithCountRow(
    @Embedded val folder: FolderEntity,
    @ColumnInfo(name = "doc_count") val docCount: Int
)

@Dao
interface FolderDao {
    @Query(
        """
        SELECT f.*, COUNT(d.id) AS doc_count
        FROM folders f
        LEFT JOIN documents d ON d.folder_id = f.id AND d.deleted_at IS NULL
        WHERE f.deleted_at IS NULL AND ((:parentId IS NULL AND f.parent_id IS NULL) OR f.parent_id = :parentId)
        GROUP BY f.id
        ORDER BY f.name COLLATE NOCASE ASC
        """
    )
    fun observeFolders(parentId: String?): Flow<List<FolderWithCountRow>>

    @Query("SELECT * FROM folders WHERE deleted_at IS NULL ORDER BY name COLLATE NOCASE ASC")
    fun observeAllActiveFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): FolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(folder: FolderEntity)

    @Query("UPDATE folders SET deleted_at = :deletedAt, updated_at = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: String, deletedAt: Long)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deletePermanently(id: String)
}

@Dao
interface DocumentDao {
    @Query(
        """
        SELECT d.*,
            (SELECT COUNT(*) FROM pages p WHERE p.document_id = d.id) AS page_count,
            COALESCE((SELECT SUM(p.file_size_bytes) FROM pages p WHERE p.document_id = d.id), 0) AS total_size_bytes,
            COALESCE(
                (SELECT p.thumb_path FROM pages p WHERE p.id = d.cover_page_id LIMIT 1),
                (SELECT p.thumb_path FROM pages p WHERE p.document_id = d.id ORDER BY p.page_index ASC LIMIT 1)
            ) AS cover_thumb_path
        FROM documents d
        WHERE d.deleted_at IS NULL
          AND ((:folderId IS NULL AND d.folder_id IS NULL) OR d.folder_id = :folderId)
        ORDER BY d.is_pinned DESC, d.updated_at DESC
        """
    )
    fun observeDocumentsInFolder(folderId: String?): Flow<List<DocumentSummaryRow>>

    @Query(
        """
        SELECT d.*,
            (SELECT COUNT(*) FROM pages p WHERE p.document_id = d.id) AS page_count,
            COALESCE((SELECT SUM(p.file_size_bytes) FROM pages p WHERE p.document_id = d.id), 0) AS total_size_bytes,
            COALESCE(
                (SELECT p.thumb_path FROM pages p WHERE p.id = d.cover_page_id LIMIT 1),
                (SELECT p.thumb_path FROM pages p WHERE p.document_id = d.id ORDER BY p.page_index ASC LIMIT 1)
            ) AS cover_thumb_path
        FROM documents d
        WHERE d.deleted_at IS NULL
        ORDER BY d.is_pinned DESC, d.updated_at DESC
        """
    )
    fun observeAllActiveDocuments(): Flow<List<DocumentSummaryRow>>

    @Query(
        """
        SELECT d.*,
            (SELECT COUNT(*) FROM pages p WHERE p.document_id = d.id) AS page_count,
            COALESCE((SELECT SUM(p.file_size_bytes) FROM pages p WHERE p.document_id = d.id), 0) AS total_size_bytes,
            (SELECT p.thumb_path FROM pages p WHERE p.document_id = d.id ORDER BY p.page_index ASC LIMIT 1) AS cover_thumb_path
        FROM documents d
        WHERE d.deleted_at IS NOT NULL
        ORDER BY d.deleted_at DESC
        """
    )
    fun observeTrashedDocuments(): Flow<List<DocumentSummaryRow>>

    @Query(
        """
        SELECT DISTINCT d.*,
            (SELECT COUNT(*) FROM pages p WHERE p.document_id = d.id) AS page_count,
            COALESCE((SELECT SUM(p.file_size_bytes) FROM pages p WHERE p.document_id = d.id), 0) AS total_size_bytes,
            (SELECT p.thumb_path FROM pages p WHERE p.document_id = d.id ORDER BY p.page_index ASC LIMIT 1) AS cover_thumb_path
        FROM documents d
        LEFT JOIN page_ocr_fts fts ON fts.document_id = d.id
        LEFT JOIN document_tags dt ON dt.document_id = d.id
        LEFT JOIN tags t ON t.id = dt.tag_id
        WHERE d.deleted_at IS NULL
          AND (
              d.title LIKE '%' || :plainQuery || '%'
              OR t.name LIKE '%' || :plainQuery || '%'
              OR d.id IN (SELECT document_id FROM page_ocr_fts WHERE page_ocr_fts MATCH :ftsQuery)
          )
        ORDER BY d.is_pinned DESC, d.updated_at DESC
        """
    )
    fun searchDocuments(plainQuery: String, ftsQuery: String): Flow<List<DocumentSummaryRow>>

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DocumentEntity?

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<DocumentEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(doc: DocumentEntity)

    @Update
    suspend fun update(doc: DocumentEntity)

    @Query("UPDATE documents SET title = :title, updated_at = :updatedAt WHERE id = :id")
    suspend fun rename(id: String, title: String, updatedAt: Long)

    @Query("UPDATE documents SET folder_id = :folderId, updated_at = :updatedAt WHERE id = :id")
    suspend fun moveToFolder(id: String, folderId: String?, updatedAt: Long)

    @Query("UPDATE documents SET is_pinned = :pinned, updated_at = :updatedAt WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean, updatedAt: Long)

    @Query("UPDATE documents SET is_locked = :locked, pin_hash = :pinHash, updated_at = :updatedAt WHERE id = :id")
    suspend fun setLock(id: String, locked: Boolean, pinHash: String?, updatedAt: Long)

    @Query("UPDATE documents SET deleted_at = :deletedAt, updated_at = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: String, deletedAt: Long)

    @Query("UPDATE documents SET deleted_at = NULL, updated_at = :now WHERE id = :id")
    suspend fun restore(id: String, now: Long)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deletePermanently(id: String)

    @Query("SELECT * FROM documents WHERE deleted_at IS NOT NULL AND deleted_at < :cutoffMillis")
    suspend fun getExpiredTrashed(cutoffMillis: Long): List<DocumentEntity>

    @Query("SELECT * FROM documents WHERE deleted_at IS NOT NULL")
    suspend fun getAllTrashed(): List<DocumentEntity>
}

@Dao
interface PageDao {
    @Query("SELECT * FROM pages WHERE document_id = :documentId ORDER BY page_index ASC")
    fun observePages(documentId: String): Flow<List<PageEntity>>

    @Query("SELECT * FROM pages WHERE document_id = :documentId ORDER BY page_index ASC")
    suspend fun getPages(documentId: String): List<PageEntity>

    @Query("SELECT * FROM pages WHERE id = :pageId LIMIT 1")
    suspend fun getById(pageId: String): PageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(page: PageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(pages: List<PageEntity>)

    @Query("DELETE FROM pages WHERE id = :pageId")
    suspend fun deleteById(pageId: String)

    @Query("UPDATE pages SET page_index = :newIndex, updated_at = :updatedAt WHERE id = :pageId")
    suspend fun updateIndex(pageId: String, newIndex: Int, updatedAt: Long)

    @Query("DELETE FROM page_ocr_fts WHERE page_id = :pageId")
    suspend fun deleteFtsForPage(pageId: String)

    @Query("DELETE FROM page_ocr_fts WHERE document_id = :documentId")
    suspend fun deleteFtsForDocument(documentId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFts(entry: PageOcrFtsEntity)
}

@Dao
interface TagDao {
    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE ASC")
    fun observeAllTags(): Flow<List<TagEntity>>

    @Query(
        """
        SELECT t.* FROM tags t
        INNER JOIN document_tags dt ON dt.tag_id = t.id
        WHERE dt.document_id = :documentId
        ORDER BY t.name COLLATE NOCASE ASC
        """
    )
    suspend fun getTagsForDocument(documentId: String): List<TagEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTag(tag: TagEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun attachTag(crossRef: DocumentTagCrossRef)

    @Query("DELETE FROM document_tags WHERE document_id = :documentId AND tag_id = :tagId")
    suspend fun detachTag(documentId: String, tagId: String)

    @Query("DELETE FROM tags WHERE id = :tagId")
    suspend fun deleteTag(tagId: String)
}

@Dao
interface AnnotationDao {
    @Query("SELECT * FROM page_annotations WHERE page_id = :pageId ORDER BY z_index ASC")
    fun observeAnnotations(pageId: String): Flow<List<PageAnnotationEntity>>

    @Query("SELECT * FROM page_annotations WHERE page_id = :pageId ORDER BY z_index ASC")
    suspend fun getAnnotations(pageId: String): List<PageAnnotationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(annotation: PageAnnotationEntity)

    @Query("DELETE FROM page_annotations WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM page_annotations WHERE page_id = :pageId")
    suspend fun clearForPage(pageId: String)
}

@Dao
interface AssetDao {
    @Query("SELECT * FROM signatures_stamps WHERE kind = :kind ORDER BY created_at DESC")
    fun observeAssetsByKind(kind: String): Flow<List<SignatureStampEntity>>

    @Query("SELECT * FROM signatures_stamps ORDER BY created_at DESC")
    suspend fun getAllAssets(): List<SignatureStampEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(asset: SignatureStampEntity)

    @Query("DELETE FROM signatures_stamps WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface QrHistoryDao {
    @Query("SELECT * FROM qr_history ORDER BY scanned_at DESC LIMIT 100")
    fun observeHistory(): Flow<List<QrHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: QrHistoryEntity)

    @Query("DELETE FROM qr_history WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM qr_history")
    suspend fun clearAll()
}
