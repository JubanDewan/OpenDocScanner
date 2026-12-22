package com.opendoc.scanner.core.designsystem.icons

import androidx.compose.ui.graphics.vector.ImageVector

object OpenDocToolIcons {
    val Batch: ImageVector by lazy {
        odVector("Batch") {
            moveTo(7f, 5f); lineTo(19f, 5f); lineTo(19f, 17f); lineTo(7f, 17f); close()
            moveTo(4f, 9f); lineTo(4f, 20f); lineTo(15f, 20f)
        }
    }

    val IdCard: ImageVector by lazy {
        odVector("IdCard") {
            moveTo(3f, 5f); lineTo(21f, 5f); lineTo(21f, 19f); lineTo(3f, 19f); close()
            moveTo(7.5f, 9.5f)
            arcTo(1.5f, 1.5f, 0f, true, true, 7.49f, 9.5f)
            moveTo(5.5f, 15.5f); lineTo(9.5f, 15.5f)
            moveTo(13f, 10f); lineTo(18f, 10f)
            moveTo(13f, 14f); lineTo(17f, 14f)
        }
    }

    val Book: ImageVector by lazy {
        odVector("Book") {
            moveTo(3f, 5f); lineTo(10f, 5f); lineTo(12f, 7f); lineTo(14f, 5f)
            lineTo(21f, 5f); lineTo(21f, 19f); lineTo(14f, 19f); lineTo(12f, 21f)
            lineTo(10f, 19f); lineTo(3f, 19f); close()
            moveTo(12f, 7f); lineTo(12f, 21f)
        }
    }

    val Slides: ImageVector by lazy {
        odVector("Slides") {
            moveTo(3f, 5f); lineTo(21f, 5f); lineTo(21f, 16f); lineTo(3f, 16f); close()
            moveTo(12f, 16f); lineTo(12f, 20f)
            moveTo(8f, 20f); lineTo(16f, 20f)
        }
    }

    val Whiteboard: ImageVector by lazy {
        odVector("Whiteboard") {
            moveTo(3f, 4f); lineTo(21f, 4f); lineTo(21f, 16f); lineTo(3f, 16f); close()
            moveTo(7f, 20f); lineTo(9f, 16f)
            moveTo(17f, 20f); lineTo(15f, 16f)
            moveTo(7f, 10f); lineTo(12f, 10f)
        }
    }

    val IdPhoto: ImageVector by lazy {
        odVector("IdPhoto") {
            moveTo(5f, 3f); lineTo(19f, 3f); lineTo(19f, 21f); lineTo(5f, 21f); close()
            moveTo(12f, 8f)
            arcTo(2.5f, 2.5f, 0f, true, true, 11.99f, 8f)
            moveTo(8f, 17.5f); lineTo(9.5f, 14.5f); lineTo(14.5f, 14.5f); lineTo(16f, 17.5f)
        }
    }

    val OcrText: ImageVector by lazy {
        odVector("OcrText") {
            moveTo(5f, 6f); lineTo(19f, 6f)
            moveTo(12f, 6f); lineTo(12f, 19f)
            moveTo(8.5f, 19f); lineTo(15.5f, 19f)
        }
    }

    val Signature: ImageVector by lazy {
        odVector("Signature") {
            moveTo(4f, 18f); lineTo(20f, 18f)
            moveTo(5f, 14f); lineTo(9f, 8f); lineTo(11f, 14f)
            lineTo(15f, 10f); lineTo(19f, 13f)
        }
    }

    val Eraser: ImageVector by lazy {
        odVector("Eraser") {
            moveTo(14f, 5f); lineTo(20f, 11f); lineTo(11f, 20f); lineTo(6f, 20f)
            lineTo(4f, 18f); lineTo(14f, 5f); close()
            moveTo(11f, 20f); lineTo(20f, 20f)
        }
    }

    val QrCode: ImageVector by lazy {
        odVector("QrCode") {
            moveTo(4f, 4f); lineTo(10f, 4f); lineTo(10f, 10f); lineTo(4f, 10f); close()
            moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f); lineTo(14f, 10f); close()
            moveTo(4f, 14f); lineTo(10f, 14f); lineTo(10f, 20f); lineTo(4f, 20f); close()
            moveTo(14f, 14f); lineTo(17f, 14f); lineTo(17f, 17f)
            moveTo(20f, 14f); lineTo(20f, 20f); lineTo(14f, 20f)
        }
    }

    val ImportImage: ImageVector by lazy {
        odVector("ImportImage") {
            moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 19f); lineTo(4f, 19f); close()
            moveTo(5f, 16f); lineTo(10f, 11f); lineTo(14f, 15f); lineTo(16.5f, 12.5f); lineTo(19.5f, 16f)
            moveTo(9f, 9f); lineTo(9.1f, 9f)
        }
    }

    val ImportFile: ImageVector by lazy {
        odVector("ImportFile") {
            moveTo(6f, 3f); lineTo(14f, 3f); lineTo(19f, 8f); lineTo(19f, 21f); lineTo(6f, 21f); close()
            moveTo(12f, 11f); lineTo(12f, 17f)
            moveTo(9.5f, 14.5f); lineTo(12f, 17f); lineTo(14.5f, 14.5f)
        }
    }

    val Merge: ImageVector by lazy {
        odVector("Merge") {
            moveTo(4f, 5f); lineTo(10f, 5f); lineTo(10f, 11f); lineTo(4f, 11f); close()
            moveTo(14f, 5f); lineTo(20f, 5f); lineTo(20f, 11f); lineTo(14f, 11f); close()
            moveTo(7f, 11f); lineTo(12f, 15f); lineTo(17f, 11f)
            moveTo(12f, 15f); lineTo(12f, 20f)
        }
    }

    val Split: ImageVector by lazy {
        odVector("Split") {
            moveTo(4f, 4f); lineTo(20f, 4f); lineTo(20f, 9.5f); lineTo(4f, 9.5f); close()
            moveTo(4f, 14.5f); lineTo(20f, 14.5f); lineTo(20f, 20f); lineTo(4f, 20f); close()
            moveTo(3f, 12f); lineTo(21f, 12f)
        }
    }

    val Compress: ImageVector by lazy {
        odVector("Compress") {
            moveTo(4f, 12f); lineTo(9f, 12f)
            moveTo(7f, 9.5f); lineTo(9.5f, 12f); lineTo(7f, 14.5f)
            moveTo(20f, 12f); lineTo(15f, 12f)
            moveTo(17f, 9.5f); lineTo(14.5f, 12f); lineTo(17f, 14.5f)
            moveTo(12f, 4f); lineTo(12f, 20f)
        }
    }

    val Filter: ImageVector by lazy {
        odVector("Filter") {
            moveTo(4f, 7f); lineTo(20f, 7f)
            moveTo(4f, 12f); lineTo(20f, 12f)
            moveTo(4f, 17f); lineTo(20f, 17f)
            moveTo(8f, 5f); lineTo(8f, 9f)
            moveTo(15f, 10f); lineTo(15f, 14f)
            moveTo(10f, 15f); lineTo(10f, 19f)
        }
    }

    val Crop: ImageVector by lazy {
        odVector("Crop") {
            moveTo(7f, 3f); lineTo(7f, 17f); lineTo(21f, 17f)
            moveTo(3f, 7f); lineTo(17f, 7f); lineTo(17f, 21f)
        }
    }

    val Rotate: ImageVector by lazy {
        odVector("Rotate") {
            moveTo(19f, 12f)
            arcTo(7f, 7f, 0f, true, true, 12f, 5f)
            moveTo(12f, 5f); lineTo(16f, 5f)
            moveTo(13.5f, 2.5f); lineTo(16f, 5f); lineTo(13.5f, 7.5f)
        }
    }

    val Collage: ImageVector by lazy {
        odVector("Collage") {
            moveTo(4f, 4f); lineTo(20f, 4f); lineTo(20f, 20f); lineTo(4f, 20f); close()
            moveTo(12f, 4f); lineTo(12f, 20f)
            moveTo(4f, 12f); lineTo(20f, 12f)
        }
    }

    val LongImage: ImageVector by lazy {
        odVector("LongImage") {
            moveTo(7f, 3f); lineTo(17f, 3f); lineTo(17f, 21f); lineTo(7f, 21f); close()
            moveTo(7f, 9f); lineTo(17f, 9f)
            moveTo(7f, 15f); lineTo(17f, 15f)
        }
    }

    val LanPc: ImageVector by lazy {
        odVector("LanPc") {
            moveTo(3f, 5f); lineTo(21f, 5f); lineTo(21f, 16f); lineTo(3f, 16f); close()
            moveTo(8f, 20f); lineTo(16f, 20f)
            moveTo(12f, 16f); lineTo(12f, 20f)
            moveTo(9f, 10.5f); lineTo(15f, 10.5f)
            moveTo(13f, 8.5f); lineTo(15f, 10.5f); lineTo(13f, 12.5f)
        }
    }

    val Translate: ImageVector by lazy {
        odVector("Translate") {
            moveTo(4f, 6f); lineTo(13f, 6f)
            moveTo(8.5f, 4f); lineTo(8.5f, 6f)
            moveTo(11f, 6f); lineTo(6f, 14f)
            moveTo(6f, 8.5f); lineTo(11f, 13.5f)
            moveTo(13f, 19f); lineTo(16.5f, 10f); lineTo(20f, 19f)
            moveTo(14.5f, 16f); lineTo(18.5f, 16f)
        }
    }

    val TableExcel: ImageVector by lazy {
        odVector("TableExcel") {
            moveTo(3f, 5f); lineTo(21f, 5f); lineTo(21f, 19f); lineTo(3f, 19f); close()
            moveTo(3f, 10f); lineTo(21f, 10f)
            moveTo(3f, 14.5f); lineTo(21f, 14.5f)
            moveTo(9f, 5f); lineTo(9f, 19f)
            moveTo(15f, 5f); lineTo(15f, 19f)
        }
    }

    val WordDoc: ImageVector by lazy {
        odVector("WordDoc") {
            moveTo(5f, 3f); lineTo(19f, 3f); lineTo(19f, 21f); lineTo(5f, 21f); close()
            moveTo(8f, 8f); lineTo(9.5f, 15f); lineTo(12f, 10f); lineTo(14.5f, 15f); lineTo(16f, 8f)
        }
    }

    val CountCam: ImageVector by lazy {
        odVector("CountCam") {
            moveTo(7f, 6f); arcTo(2f, 2f, 0f, true, true, 6.99f, 6f)
            moveTo(17f, 6f); arcTo(2f, 2f, 0f, true, true, 16.99f, 6f)
            moveTo(12f, 13f); arcTo(2f, 2f, 0f, true, true, 11.99f, 13f)
            moveTo(6f, 16f); arcTo(2f, 2f, 0f, true, true, 5.99f, 16f)
            moveTo(18f, 16f); arcTo(2f, 2f, 0f, true, true, 17.99f, 16f)
        }
    }

    val Receipt: ImageVector by lazy {
        odVector("Receipt") {
            moveTo(6f, 3f); lineTo(18f, 3f); lineTo(18f, 21f)
            lineTo(15f, 19f); lineTo(12f, 21f); lineTo(9f, 19f); lineTo(6f, 21f); close()
            moveTo(9f, 8f); lineTo(15f, 8f)
            moveTo(9f, 12f); lineTo(15f, 12f)
            moveTo(9f, 15.5f); lineTo(13f, 15.5f)
        }
    }

    val Formula: ImageVector by lazy {
        odVector("Formula") {
            moveTo(17f, 5f); lineTo(7f, 5f); lineTo(12.5f, 12f); lineTo(7f, 19f); lineTo(17f, 19f)
        }
    }

    val RestorePhoto: ImageVector by lazy {
        odVector("RestorePhoto") {
            moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 19f); lineTo(4f, 19f); close()
            moveTo(12f, 5f); lineTo(12f, 19f)
            moveTo(7f, 10f); lineTo(9f, 10f)
            moveTo(15f, 10f); lineTo(17f, 10f)
            moveTo(16f, 9f); lineTo(16f, 11f)
        }
    }

    val Watermark: ImageVector by lazy {
        odVector("Watermark") {
            moveTo(4f, 4f); lineTo(20f, 4f); lineTo(20f, 20f); lineTo(4f, 20f); close()
            moveTo(6f, 18f); lineTo(18f, 6f)
            moveTo(10f, 18f); lineTo(18f, 10f)
        }
    }

    val Backup: ImageVector by lazy {
        odVector("Backup") {
            moveTo(5f, 5f); lineTo(19f, 5f); lineTo(19f, 19f); lineTo(5f, 19f); close()
            moveTo(9f, 5f); lineTo(9f, 10f); lineTo(15f, 10f); lineTo(15f, 5f)
            moveTo(8f, 15f); lineTo(16f, 15f)
        }
    }

    val Template: ImageVector by lazy {
        odVector("Template") {
            moveTo(5f, 3f); lineTo(19f, 3f); lineTo(19f, 21f); lineTo(5f, 21f); close()
            moveTo(8f, 7f); lineTo(16f, 7f)
            moveTo(8f, 11f); lineTo(16f, 11f)
            moveTo(8f, 15f); lineTo(12f, 15f)
        }
    }

    val Stamp: ImageVector by lazy {
        odVector("Stamp") {
            moveTo(5f, 19f); lineTo(19f, 19f)
            moveTo(6f, 16f); lineTo(18f, 16f); lineTo(17f, 13f); lineTo(7f, 13f); close()
            moveTo(10f, 13f); lineTo(10f, 8f)
            arcTo(2f, 2f, 0f, true, true, 14f, 8f)
            lineTo(14f, 13f)
        }
    }

    val Timestamp: ImageVector by lazy {
        odVector("Timestamp") {
            moveTo(12f, 4f); arcTo(8f, 8f, 0f, true, true, 11.99f, 4f)
            moveTo(12f, 8f); lineTo(12f, 12f); lineTo(15.5f, 14f)
        }
    }

    val ExamPaper: ImageVector by lazy {
        odVector("ExamPaper") {
            moveTo(5f, 3f); lineTo(19f, 3f); lineTo(19f, 21f); lineTo(5f, 21f); close()
            moveTo(8f, 8f); lineTo(10f, 10f); lineTo(13f, 7f)
            moveTo(8f, 14f); lineTo(16f, 14f)
            moveTo(8f, 17f); lineTo(14f, 17f)
        }
    }
}
