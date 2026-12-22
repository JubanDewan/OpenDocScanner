package com.opendoc.scanner.core.database

import androidx.room.withTransaction
import com.opendoc.scanner.core.database.dao.DocumentSummaryRow
import com.opendoc.scanner.core.database.dao.FolderWithCountRow
import com.opendoc.scanner.core.database.entity.DocumentEntity
import com.opendoc.scanner.core.database.entity.DocumentTagCrossRef
import com.opendoc.scanner.core.database.entity.FolderEntity
import com.opendoc.scanner.core.database.entity.PageAnnotationEntity
import com.opendoc.scanner.core.database.entity.PageEntity
import com.opendoc.scanner.core.database.entity.PageOcrFtsEntity
import com.opendoc.scanner.core.database.entity.QrHistoryEntity
import com.opendoc.scanner.core.database.entity.SignatureStampEntity
import com.opendoc.scanner.core.database.entity.TagEntity
import com.opendoc.scanner.core.model.AnnotationKind
import com.opendoc.scanner.core.model.DocumentItem
import com.opendoc.scanner.core.model.DocumentSourceType
import com.opendoc.scanner.core.model.FilterType
import com.opendoc.scanner.core.model.Folder
import com.opendoc.scanner.core.model.OcrWordBox
import com.opendoc.scanner.core.model.PageAnnotation
import com.opendoc.scanner.core.model.PdfExportConfig
import com.opendoc.scanner.core.model.QrRecord
import com.opendoc.scanner.core.model.QuadPoints
import com.opendoc.scanner.core.model.ScanPage
import com.opendoc.scanner.core.model.SignatureAsset
import com.opendoc.scanner.core.model.SignatureAssetKind
import com.opendoc.scanner.core.model.SortOption
import com.opendoc.scanner.core.model.Tag
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.util.UUID

class OpenDocRepository(
    private val db: OpenDocDatabase
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun observeFolders(parentId: String?): Flow<List<Folder>> =
        db.folderDao().observeFolders(parentId).map { rows -> rows.map { it.toDomain() } }

    fun observeAllActiveFolders(): Flow<List<Folder>> =
        db.folderDao().observeAllActiveFolders().map { list ->
            list.map {
                Folder(
                    id = it.id,
                    parentId = it.parentId,
                    name = it.name,
                    colorHex = it.colorHex,
                    isLocked = it.isLocked,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt,
                    deletedAt = it.deletedAt
                )
            }
        }

    fun observeDocuments(
        folderId: String?,
        includeAllFolders: Boolean = false,
        sortOption: SortOption = SortOption.DATE_MODIFIED_DESC
    ): Flow<List<DocumentItem>> {
        val source = if (includeAllFolders) {
            db.documentDao().observeAllActiveDocuments()
        } else {
            db.documentDao().observeDocumentsInFolder(folderId)
        }
        return source.map { rows -> sortRows(rows.map { it.toDomain() }, sortOption) }
    }

    fun observeTrashedDocuments(): Flow<List<DocumentItem>> =
        db.documentDao().observeTrashedDocuments().map { rows -> rows.map { it.toDomain() } }

    fun searchDocuments(query: String): Flow<List<DocumentItem>> {
        val clean = query.trim()
        if (clean.isEmpty()) return observeDocuments(null, includeAllFolders = true)
        val ftsTokens = clean.split(Regex("\\s+"))
            .map { it.replace(Regex("[^\\p{L}\\p{N}]"), "") }
            .filter { it.isNotEmpty() }
            .joinToString(" ") { "$it*" }
            .ifEmpty { clean }
        return db.documentDao().searchDocuments(clean, ftsTokens).map { rows ->
            rows.map { it.toDomain() }
        }
    }

    fun observeDocumentById(docId: String): Flow<DocumentEntity?> =
        db.documentDao().observeById(docId)

    suspend fun getDocumentById(docId: String): DocumentEntity? =
        db.documentDao().getById(docId)

    fun observePages(documentId: String): Flow<List<ScanPage>> =
        db.pageDao().observePages(documentId).map { list -> list.map { it.toDomain() } }

    suspend fun getPages(documentId: String): List<ScanPage> =
        db.pageDao().getPages(documentId).map { it.toDomain() }

    suspend fun getPageById(pageId: String): ScanPage? =
        db.pageDao().getById(pageId)?.toDomain()

    fun observeTags(): Flow<List<Tag>> =
        db.tagDao().observeAllTags().map { list -> list.map { Tag(it.id, it.name, it.colorHex) } }

    suspend fun getTagsForDocument(documentId: String): List<Tag> =
        db.tagDao().getTagsForDocument(documentId).map { Tag(it.id, it.name, it.colorHex) }

    suspend fun createFolder(name: String, parentId: String? = null, colorHex: String = "#3B4F8C"): Folder {
        val now = System.currentTimeMillis()
        val entity = FolderEntity(
            id = UUID.randomUUID().toString(),
            parentId = parentId,
            name = name.trim().ifEmpty { "Untitled Folder" },
            colorHex = colorHex,
            createdAt = now,
            updatedAt = now
        )
        db.folderDao().upsert(entity)
        return Folder(
            id = entity.id,
            parentId = entity.parentId,
            name = entity.name,
            colorHex = entity.colorHex,
            createdAt = now,
            updatedAt = now
        )
    }

    suspend fun deleteFolder(folderId: String) {
        db.folderDao().softDelete(folderId, System.currentTimeMillis())
    }

    suspend fun createDocument(
        title: String,
        folderId: String? = null,
        sourceType: DocumentSourceType = DocumentSourceType.CAMERA_SCAN,
        initialPages: List<ScanPage> = emptyList()
    ): String {
        val now = System.currentTimeMillis()
        val docId = UUID.randomUUID().toString()
        val coverId = initialPages.firstOrNull()?.id
        val doc = DocumentEntity(
            id = docId,
            folderId = folderId,
            title = title.trim().ifEmpty { "Scan $now" },
            sourceType = sourceType.name,
            coverPageId = coverId,
            createdAt = now,
            updatedAt = now
        )
        db.withTransaction {
            db.documentDao().upsert(doc)
            initialPages.forEachIndexed { idx, page ->
                val entity = page.copy(documentId = docId, pageIndex = idx).toEntity()
                db.pageDao().upsert(entity)
                db.pageDao().insertFts(
                    PageOcrFtsEntity(
                        pageId = entity.id,
                        documentId = docId,
                        docTitle = doc.title,
                        ocrText = entity.ocrText
                    )
                )
            }
        }
        return docId
    }

    suspend fun addPageToDocument(documentId: String, page: ScanPage): ScanPage {
        val now = System.currentTimeMillis()
        val existing = db.pageDao().getPages(documentId)
        val nextIndex = existing.size
        val normalized = page.copy(documentId = documentId, pageIndex = nextIndex, updatedAt = now)
        val entity = normalized.toEntity()
        val doc = db.documentDao().getById(documentId)
        db.withTransaction {
            db.pageDao().upsert(entity)
            db.pageDao().deleteFtsForPage(entity.id)
            db.pageDao().insertFts(
                PageOcrFtsEntity(
                    pageId = entity.id,
                    documentId = documentId,
                    docTitle = doc?.title ?: "",
                    ocrText = entity.ocrText
                )
            )
            if (doc != null) {
                db.documentDao().update(
                    doc.copy(
                        coverPageId = doc.coverPageId ?: entity.id,
                        updatedAt = now
                    )
                )
            }
        }
        return normalized
    }

    suspend fun updatePage(page: ScanPage) {
        val now = System.currentTimeMillis()
        val updated = page.copy(updatedAt = now)
        val entity = updated.toEntity()
        val doc = db.documentDao().getById(page.documentId)
        db.withTransaction {
            db.pageDao().upsert(entity)
            db.pageDao().deleteFtsForPage(entity.id)
            db.pageDao().insertFts(
                PageOcrFtsEntity(
                    pageId = entity.id,
                    documentId = page.documentId,
                    docTitle = doc?.title ?: "",
                    ocrText = entity.ocrText
                )
            )
            if (doc != null) {
                db.documentDao().update(doc.copy(updatedAt = now))
            }
        }
    }

    suspend fun deletePage(page: ScanPage) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.pageDao().deleteById(page.id)
            db.pageDao().deleteFtsForPage(page.id)
            val remaining = db.pageDao().getPages(page.documentId)
            remaining.forEachIndexed { idx, p ->
                if (p.pageIndex != idx) {
                    db.pageDao().updateIndex(p.id, idx, now)
                }
            }
            val doc = db.documentDao().getById(page.documentId)
            if (doc != null) {
                db.documentDao().update(
                    doc.copy(
                        coverPageId = remaining.firstOrNull()?.id,
                        updatedAt = now
                    )
                )
            }
        }
        File(page.rawImagePath).delete()
        File(page.processedImagePath).delete()
        File(page.thumbPath).delete()
    }

    suspend fun reorderPages(documentId: String, orderedPageIds: List<String>) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            orderedPageIds.forEachIndexed { idx, id ->
                db.pageDao().updateIndex(id, idx, now)
            }
            val doc = db.documentDao().getById(documentId)
            if (doc != null) {
                db.documentDao().update(
                    doc.copy(
                        coverPageId = orderedPageIds.firstOrNull(),
                        updatedAt = now
                    )
                )
            }
        }
    }

    suspend fun renameDocument(docId: String, newTitle: String) {
        val clean = newTitle.trim().ifEmpty { return }
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.documentDao().rename(docId, clean, now)
            val pages = db.pageDao().getPages(docId)
            db.pageDao().deleteFtsForDocument(docId)
            pages.forEach { p ->
                db.pageDao().insertFts(
                    PageOcrFtsEntity(p.id, docId, clean, p.ocrText)
                )
            }
        }
    }

    suspend fun moveDocument(docId: String, targetFolderId: String?) {
        db.documentDao().moveToFolder(docId, targetFolderId, System.currentTimeMillis())
    }

    suspend fun togglePinDocument(docId: String, pinned: Boolean) {
        db.documentDao().setPinned(docId, pinned, System.currentTimeMillis())
    }

    suspend fun setDocumentLock(docId: String, pin: String?) {
        val hash = pin?.takeIf { it.isNotEmpty() }?.let { sha256(it) }
        db.documentDao().setLock(docId, hash != null, hash, System.currentTimeMillis())
    }

    suspend fun verifyDocumentPin(docId: String, pin: String): Boolean {
        val doc = db.documentDao().getById(docId) ?: return false
        return doc.pinHash != null && doc.pinHash == sha256(pin)
    }

    suspend fun saveDocumentPdfConfig(docId: String, config: PdfExportConfig) {
        val doc = db.documentDao().getById(docId) ?: return
        db.documentDao().update(
            doc.copy(
                pdfSettingsJson = json.encodeToString(config),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getDocumentPdfConfig(docId: String): PdfExportConfig {
        val raw = db.documentDao().getById(docId)?.pdfSettingsJson ?: return PdfExportConfig()
        return runCatching { json.decodeFromString<PdfExportConfig>(raw) }.getOrDefault(PdfExportConfig())
    }

    suspend fun softDeleteDocument(docId: String) {
        db.documentDao().softDelete(docId, System.currentTimeMillis())
    }

    suspend fun restoreDocument(docId: String) {
        db.documentDao().restore(docId, System.currentTimeMillis())
    }

    suspend fun permanentlyDeleteDocument(docId: String) {
        val pages = db.pageDao().getPages(docId)
        db.withTransaction {
            db.pageDao().deleteFtsForDocument(docId)
            db.documentDao().deletePermanently(docId)
        }
        pages.forEach { p ->
            File(p.rawImagePath).delete()
            File(p.processedImagePath).delete()
            File(p.thumbPath).delete()
        }
    }

    suspend fun emptyTrash() {
        val trashed = db.documentDao().getAllTrashed()
        trashed.forEach { permanentlyDeleteDocument(it.id) }
    }

    suspend fun purgeExpiredTrash(retentionDays: Int) {
        val cutoff = System.currentTimeMillis() - retentionDays.toLong() * 86_400_000L
        db.documentDao().getExpiredTrashed(cutoff).forEach { permanentlyDeleteDocument(it.id) }
    }

    suspend fun createOrAttachTag(documentId: String, tagName: String, colorHex: String = "#3B4F8C"): Tag {
        val tag = TagEntity(
            id = UUID.randomUUID().toString(),
            name = tagName.trim(),
            colorHex = colorHex
        )
        db.tagDao().upsertTag(tag)
        db.tagDao().attachTag(DocumentTagCrossRef(documentId, tag.id))
        return Tag(tag.id, tag.name, tag.colorHex)
    }

    suspend fun attachTag(documentId: String, tagId: String) {
        db.tagDao().attachTag(DocumentTagCrossRef(documentId, tagId))
    }

    suspend fun detachTag(documentId: String, tagId: String) {
        db.tagDao().detachTag(documentId, tagId)
    }

    fun observeAnnotations(pageId: String): Flow<List<PageAnnotation>> =
        db.annotationDao().observeAnnotations(pageId).map { list -> list.map { it.toDomain() } }

    suspend fun getAnnotations(pageId: String): List<PageAnnotation> =
        db.annotationDao().getAnnotations(pageId).map { it.toDomain() }

    suspend fun saveAnnotation(annotation: PageAnnotation) {
        db.annotationDao().upsert(annotation.toEntity())
    }

    suspend fun deleteAnnotation(annotationId: String) {
        db.annotationDao().deleteById(annotationId)
    }

    suspend fun clearAnnotations(pageId: String) {
        db.annotationDao().clearForPage(pageId)
    }

    fun observeSignatureAssets(kind: SignatureAssetKind): Flow<List<SignatureAsset>> =
        db.assetDao().observeAssetsByKind(kind.name).map { list ->
            list.map {
                SignatureAsset(
                    id = it.id,
                    kind = SignatureAssetKind.valueOf(it.kind),
                    label = it.label,
                    pngPath = it.pngPath,
                    createdAt = it.createdAt
                )
            }
        }

    suspend fun saveSignatureAsset(asset: SignatureAsset) {
        db.assetDao().upsert(
            SignatureStampEntity(
                id = asset.id,
                kind = asset.kind.name,
                label = asset.label,
                pngPath = asset.pngPath,
                createdAt = asset.createdAt
            )
        )
    }

    suspend fun deleteSignatureAsset(asset: SignatureAsset) {
        db.assetDao().deleteById(asset.id)
        File(asset.pngPath).delete()
    }

    fun observeQrHistory(): Flow<List<QrRecord>> =
        db.qrHistoryDao().observeHistory().map { list ->
            list.map { QrRecord(it.id, it.format, it.rawValue, it.category, it.scannedAt) }
        }

    suspend fun addQrHistory(format: String, rawValue: String, category: String): QrRecord {
        val rec = QrHistoryEntity(
            id = UUID.randomUUID().toString(),
            format = format,
            rawValue = rawValue,
            category = category,
            scannedAt = System.currentTimeMillis()
        )
        db.qrHistoryDao().insert(rec)
        return QrRecord(rec.id, rec.format, rec.rawValue, rec.category, rec.scannedAt)
    }

    suspend fun clearQrHistory() = db.qrHistoryDao().clearAll()

    private fun sortRows(items: List<DocumentItem>, sortOption: SortOption): List<DocumentItem> {
        val comparator = when (sortOption) {
            SortOption.DATE_MODIFIED_DESC -> compareByDescending<DocumentItem> { it.isPinned }
                .thenByDescending { it.updatedAt }
            SortOption.DATE_CREATED_DESC -> compareByDescending<DocumentItem> { it.isPinned }
                .thenByDescending { it.createdAt }
            SortOption.TITLE_ASC -> compareByDescending<DocumentItem> { it.isPinned }
                .thenBy { it.title.lowercase() }
            SortOption.PAGE_COUNT_DESC -> compareByDescending<DocumentItem> { it.isPinned }
                .thenByDescending { it.pageCount }
            SortOption.SIZE_DESC -> compareByDescending<DocumentItem> { it.isPinned }
                .thenByDescending { it.totalSizeBytes }
        }
        return items.sortedWith(comparator)
    }

    private fun FolderWithCountRow.toDomain() = Folder(
        id = folder.id,
        parentId = folder.parentId,
        name = folder.name,
        colorHex = folder.colorHex,
        isLocked = folder.isLocked,
        documentCount = docCount,
        createdAt = folder.createdAt,
        updatedAt = folder.updatedAt,
        deletedAt = folder.deletedAt
    )

    private fun DocumentSummaryRow.toDomain() = DocumentItem(
        id = doc.id,
        folderId = doc.folderId,
        title = doc.title,
        sourceType = runCatching { DocumentSourceType.valueOf(doc.sourceType) }
            .getOrDefault(DocumentSourceType.CAMERA_SCAN),
        coverPageId = doc.coverPageId,
        coverThumbPath = coverThumbPath,
        pageCount = pageCount,
        totalSizeBytes = totalSizeBytes,
        isPinned = doc.isPinned,
        isLocked = doc.isLocked,
        createdAt = doc.createdAt,
        updatedAt = doc.updatedAt,
        deletedAt = doc.deletedAt
    )

    private fun PageEntity.toDomain() = ScanPage(
        id = id,
        documentId = documentId,
        pageIndex = pageIndex,
        rawImagePath = rawImagePath,
        processedImagePath = processedImagePath,
        thumbPath = thumbPath,
        quadPoints = runCatching { json.decodeFromString<QuadPoints>(quadPointsJson) }
            .getOrDefault(QuadPoints.FULL_FRAME),
        rotationDeg = rotationDeg,
        fineAngleDeg = fineAngleDeg,
        filterType = runCatching { FilterType.valueOf(filterType) }.getOrDefault(FilterType.ENHANCE),
        brightness = brightness,
        contrast = contrast,
        sharpness = sharpness,
        ocrText = ocrText,
        ocrBoxes = runCatching { json.decodeFromString<List<OcrWordBox>>(ocrBoxesJson) }
            .getOrDefault(emptyList()),
        widthPx = widthPx,
        heightPx = heightPx,
        updatedAt = updatedAt
    )

    private fun ScanPage.toEntity(): PageEntity {
        val processedFile = File(processedImagePath)
        val rawFile = File(rawImagePath)
        val bytes = (if (processedFile.exists()) processedFile.length() else 0L) +
            (if (rawFile.exists()) rawFile.length() else 0L)
        return PageEntity(
            id = id,
            documentId = documentId,
            pageIndex = pageIndex,
            rawImagePath = rawImagePath,
            processedImagePath = processedImagePath,
            thumbPath = thumbPath,
            quadPointsJson = json.encodeToString(quadPoints),
            rotationDeg = rotationDeg,
            fineAngleDeg = fineAngleDeg,
            filterType = filterType.name,
            brightness = brightness,
            contrast = contrast,
            sharpness = sharpness,
            ocrText = ocrText,
            ocrBoxesJson = json.encodeToString(ocrBoxes),
            widthPx = widthPx,
            heightPx = heightPx,
            fileSizeBytes = bytes,
            updatedAt = updatedAt
        )
    }

    private fun PageAnnotationEntity.toDomain() = PageAnnotation(
        id = id,
        pageId = pageId,
        kind = runCatching { AnnotationKind.valueOf(kind) }.getOrDefault(AnnotationKind.FREEHAND_PEN),
        payloadJson = payloadJson,
        normX = normX,
        normY = normY,
        normW = normW,
        normH = normH,
        rotationDeg = rotationDeg,
        zIndex = zIndex
    )

    private fun PageAnnotation.toEntity() = PageAnnotationEntity(
        id = id,
        pageId = pageId,
        kind = kind.name,
        payloadJson = payloadJson,
        normX = normX,
        normY = normY,
        normW = normW,
        normH = normH,
        rotationDeg = rotationDeg,
        zIndex = zIndex
    )

    companion object {
        fun sha256(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
