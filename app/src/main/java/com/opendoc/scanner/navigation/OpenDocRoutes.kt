package com.opendoc.scanner.navigation

import kotlinx.serialization.Serializable

sealed interface OpenDocRoute {
    @Serializable data object Library : OpenDocRoute
    @Serializable data object Trash : OpenDocRoute
    @Serializable data object Tools : OpenDocRoute
    @Serializable data object PdfSuite : OpenDocRoute
    @Serializable data object Settings : OpenDocRoute
    @Serializable data object LanTransfer : OpenDocRoute
    @Serializable data class Camera(
        val modeName: String,
        val folderId: String? = null,
        val appendDocumentId: String? = null
    ) : OpenDocRoute
    @Serializable data class Editor(val documentId: String) : OpenDocRoute
    @Serializable data class Export(val documentId: String) : OpenDocRoute
    @Serializable data class Ocr(val documentId: String? = null, val pageId: String? = null) : OpenDocRoute
    @Serializable data class PdfTool(val utilityId: String) : OpenDocRoute
    @Serializable data class SpecialTool(val toolId: String) : OpenDocRoute
}
