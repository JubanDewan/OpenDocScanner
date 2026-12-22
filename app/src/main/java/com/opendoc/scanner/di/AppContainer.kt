package com.opendoc.scanner.di

import android.content.Context
import com.opendoc.scanner.core.cv.OpenDocCvProcessor
import com.opendoc.scanner.core.database.OpenDocDatabase
import com.opendoc.scanner.core.database.OpenDocRepository
import com.opendoc.scanner.core.ocr.OfflineOcrEngine
import com.opendoc.scanner.core.office.OfficeExportEngine
import com.opendoc.scanner.core.pdf.OpenDocPdfEngine
import com.opendoc.scanner.core.pdf.PdfTemplateGenerator
import com.opendoc.scanner.core.storage.LocalFileVault
import com.opendoc.scanner.core.storage.UserPreferencesStore

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: OpenDocDatabase = OpenDocDatabase.create(appContext)
    val repository: OpenDocRepository = OpenDocRepository(database)
    val vault: LocalFileVault = LocalFileVault(appContext)
    val preferencesStore: UserPreferencesStore = UserPreferencesStore(appContext)
    val cvProcessor: OpenDocCvProcessor = OpenDocCvProcessor()
    val pdfEngine: OpenDocPdfEngine = OpenDocPdfEngine()
    val templateGenerator: PdfTemplateGenerator = PdfTemplateGenerator()
    val ocrEngine: OfflineOcrEngine = OfflineOcrEngine(appContext)
    val officeEngine: OfficeExportEngine = OfficeExportEngine()
    val intakeManager: DocumentIntakeManager = DocumentIntakeManager(
        context = appContext,
        repository = repository,
        vault = vault,
        cvProcessor = cvProcessor
    )
}
