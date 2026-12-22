package com.opendoc.scanner.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.opendoc.scanner.core.model.DocumentSourceType
import com.opendoc.scanner.core.model.FilterType
import com.opendoc.scanner.core.model.ScanPage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OpenDocRepositoryTest {

    private lateinit var db: OpenDocDatabase
    private lateinit var repo: OpenDocRepository

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, OpenDocDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = OpenDocRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun fullDocumentLifecycleSearchReorderLockAndTrash() = runTest {
        val folder = repo.createFolder("Contracts")
        val p1 = ScanPage(
            id = "p1",
            documentId = "",
            pageIndex = 0,
            rawImagePath = "/tmp/p1_raw.jpg",
            processedImagePath = "/tmp/p1_proc.jpg",
            thumbPath = "/tmp/p1_thumb.webp",
            filterType = FilterType.UHD_PRO,
            ocrText = "Master Service Agreement confidentiality clause",
            updatedAt = 1000L
        )
        val p2 = p1.copy(id = "p2", pageIndex = 1, ocrText = "Payment schedule appendix")

        val docId = repo.createDocument(
            title = "Vendor Contract 2026",
            folderId = folder.id,
            sourceType = DocumentSourceType.CAMERA_SCAN,
            initialPages = listOf(p1, p2)
        )

        // FTS4 search matches OCR body text inside page 1.
        val found = repo.searchDocuments("confidentiality").first()
        assertEquals(1, found.size)
        assertEquals(docId, found.first().id)

        // Page reorder updates order deterministically.
        repo.reorderPages(docId, listOf("p2", "p1"))
        val reordered = repo.getPages(docId)
        assertEquals(listOf("p2", "p1"), reordered.map { it.id })

        // PIN lock uses SHA-256 verification.
        repo.setDocumentLock(docId, "2580")
        assertTrue(repo.verifyDocumentPin(docId, "2580"))
        assertFalse(repo.verifyDocumentPin(docId, "0000"))

        // Soft delete moves to trash and restore brings it back.
        repo.softDeleteDocument(docId)
        assertEquals(1, repo.observeTrashedDocuments().first().size)
        assertEquals(0, repo.observeDocuments(folder.id).first().size)

        repo.restoreDocument(docId)
        assertEquals(0, repo.observeTrashedDocuments().first().size)
        assertEquals(1, repo.observeDocuments(folder.id).first().size)
    }
}
