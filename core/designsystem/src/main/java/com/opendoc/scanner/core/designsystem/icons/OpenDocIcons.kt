package com.opendoc.scanner.core.designsystem.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

internal fun odVector(
    name: String,
    strokeWidth: Float = 1.9f,
    block: PathBuilder.() -> Unit
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).apply {
    path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = strokeWidth,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathFillType = PathFillType.NonZero,
        pathBuilder = block
    )
}.build()

object OpenDocIcons {
    val Scan: ImageVector by lazy {
        odVector("Scan") {
            moveTo(4f, 8f); lineTo(4f, 4f); lineTo(8f, 4f)
            moveTo(16f, 4f); lineTo(20f, 4f); lineTo(20f, 8f)
            moveTo(20f, 16f); lineTo(20f, 20f); lineTo(16f, 20f)
            moveTo(8f, 20f); lineTo(4f, 20f); lineTo(4f, 16f)
            moveTo(6f, 12f); lineTo(18f, 12f)
        }
    }

    val Documents: ImageVector by lazy {
        odVector("Documents") {
            moveTo(7f, 3f); lineTo(14f, 3f); lineTo(19f, 8f); lineTo(19f, 20f)
            lineTo(7f, 20f); close()
            moveTo(14f, 3f); lineTo(14f, 8f); lineTo(19f, 8f)
            moveTo(10f, 13f); lineTo(16f, 13f)
            moveTo(10f, 16.5f); lineTo(14f, 16.5f)
        }
    }

    val Tools: ImageVector by lazy {
        odVector("Tools") {
            moveTo(4f, 4f); lineTo(10f, 4f); lineTo(10f, 10f); lineTo(4f, 10f); close()
            moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f); lineTo(14f, 10f); close()
            moveTo(4f, 14f); lineTo(10f, 14f); lineTo(10f, 20f); lineTo(4f, 20f); close()
            moveTo(14f, 17f); lineTo(20f, 17f)
            moveTo(17f, 14f); lineTo(17f, 20f)
        }
    }

    val PdfSuite: ImageVector by lazy {
        odVector("PdfSuite") {
            moveTo(5f, 3f); lineTo(14f, 3f); lineTo(19f, 8f); lineTo(19f, 21f)
            lineTo(5f, 21f); close()
            moveTo(14f, 3f); lineTo(14f, 8f); lineTo(19f, 8f)
            moveTo(8f, 15.5f); lineTo(8f, 12f); lineTo(10.5f, 12f)
            lineTo(10.5f, 14f); lineTo(8f, 14f)
            moveTo(13f, 12f); lineTo(16f, 12f)
            moveTo(13f, 15.5f); lineTo(15.5f, 15.5f)
            moveTo(13f, 12f); lineTo(13f, 17f)
        }
    }

    val Settings: ImageVector by lazy {
        odVector("Settings") {
            moveTo(12f, 8.5f)
            arcTo(3.5f, 3.5f, 0f, true, true, 11.99f, 8.5f)
            moveTo(12f, 3f); lineTo(12f, 5.2f)
            moveTo(12f, 18.8f); lineTo(12f, 21f)
            moveTo(3f, 12f); lineTo(5.2f, 12f)
            moveTo(18.8f, 12f); lineTo(21f, 12f)
            moveTo(5.6f, 5.6f); lineTo(7.2f, 7.2f)
            moveTo(16.8f, 16.8f); lineTo(18.4f, 18.4f)
            moveTo(18.4f, 5.6f); lineTo(16.8f, 7.2f)
            moveTo(7.2f, 16.8f); lineTo(5.6f, 18.4f)
        }
    }

    val Search: ImageVector by lazy {
        odVector("Search") {
            moveTo(10.5f, 4f)
            arcTo(6.5f, 6.5f, 0f, true, true, 10.49f, 4f)
            moveTo(15.5f, 15.5f); lineTo(20f, 20f)
        }
    }

    val Folder: ImageVector by lazy {
        odVector("Folder") {
            moveTo(3f, 6f); lineTo(9.5f, 6f); lineTo(11.5f, 8.5f)
            lineTo(21f, 8.5f); lineTo(21f, 19f); lineTo(3f, 19f); close()
        }
    }

    val FolderPlus: ImageVector by lazy {
        odVector("FolderPlus") {
            moveTo(3f, 6f); lineTo(9.5f, 6f); lineTo(11.5f, 8.5f)
            lineTo(21f, 8.5f); lineTo(21f, 19f); lineTo(3f, 19f); close()
            moveTo(12f, 11.5f); lineTo(12f, 16.5f)
            moveTo(9.5f, 14f); lineTo(14.5f, 14f)
        }
    }

    val Back: ImageVector by lazy {
        odVector("Back") {
            moveTo(15f, 5f); lineTo(8f, 12f); lineTo(15f, 19f)
        }
    }

    val Close: ImageVector by lazy {
        odVector("Close") {
            moveTo(6f, 6f); lineTo(18f, 18f)
            moveTo(18f, 6f); lineTo(6f, 18f)
        }
    }

    val Check: ImageVector by lazy {
        odVector("Check") {
            moveTo(5f, 12.5f); lineTo(9.5f, 17f); lineTo(19f, 7.5f)
        }
    }

    val Add: ImageVector by lazy {
        odVector("Add") {
            moveTo(12f, 5f); lineTo(12f, 19f)
            moveTo(5f, 12f); lineTo(19f, 12f)
        }
    }

    val MoreVert: ImageVector by lazy {
        odVector("MoreVert", strokeWidth = 2.4f) {
            moveTo(12f, 6f); lineTo(12f, 6.1f)
            moveTo(12f, 12f); lineTo(12f, 12.1f)
            moveTo(12f, 18f); lineTo(12f, 18.1f)
        }
    }

    val GridView: ImageVector by lazy {
        odVector("GridView") {
            moveTo(4f, 4f); lineTo(10f, 4f); lineTo(10f, 10f); lineTo(4f, 10f); close()
            moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f); lineTo(14f, 10f); close()
            moveTo(4f, 14f); lineTo(10f, 14f); lineTo(10f, 20f); lineTo(4f, 20f); close()
            moveTo(14f, 14f); lineTo(20f, 14f); lineTo(20f, 20f); lineTo(14f, 20f); close()
        }
    }

    val ListView: ImageVector by lazy {
        odVector("ListView") {
            moveTo(8f, 6f); lineTo(20f, 6f)
            moveTo(8f, 12f); lineTo(20f, 12f)
            moveTo(8f, 18f); lineTo(20f, 18f)
            moveTo(4f, 6f); lineTo(4.2f, 6f)
            moveTo(4f, 12f); lineTo(4.2f, 12f)
            moveTo(4f, 18f); lineTo(4.2f, 18f)
        }
    }

    val Trash: ImageVector by lazy {
        odVector("Trash") {
            moveTo(4f, 7f); lineTo(20f, 7f)
            moveTo(9f, 4f); lineTo(15f, 4f)
            moveTo(6.5f, 7f); lineTo(7.5f, 20f); lineTo(16.5f, 20f); lineTo(17.5f, 7f)
            moveTo(10f, 11f); lineTo(10f, 16.5f)
            moveTo(14f, 11f); lineTo(14f, 16.5f)
        }
    }

    val Lock: ImageVector by lazy {
        odVector("Lock") {
            moveTo(6f, 11f); lineTo(18f, 11f); lineTo(18f, 20f); lineTo(6f, 20f); close()
            moveTo(8.5f, 11f); lineTo(8.5f, 7.5f)
            arcTo(3.5f, 3.5f, 0f, true, true, 15.5f, 7.5f)
            lineTo(15.5f, 11f)
        }
    }

    val Share: ImageVector by lazy {
        odVector("Share") {
            moveTo(12f, 4f); lineTo(12f, 15f)
            moveTo(8f, 8f); lineTo(12f, 4f); lineTo(16f, 8f)
            moveTo(5f, 14f); lineTo(5f, 20f); lineTo(19f, 20f); lineTo(19f, 14f)
        }
    }

    val Print: ImageVector by lazy {
        odVector("Print") {
            moveTo(7f, 8f); lineTo(7f, 4f); lineTo(17f, 4f); lineTo(17f, 8f)
            moveTo(4f, 9f); lineTo(20f, 9f); lineTo(20f, 16f); lineTo(17f, 16f)
            moveTo(7f, 16f); lineTo(4f, 16f); lineTo(4f, 9f)
            moveTo(7f, 13f); lineTo(17f, 13f); lineTo(17f, 20f); lineTo(7f, 20f); close()
        }
    }

    val Sun: ImageVector by lazy {
        odVector("Sun") {
            moveTo(12f, 8f)
            arcTo(4f, 4f, 0f, true, true, 11.99f, 8f)
            moveTo(12f, 3f); lineTo(12f, 5f)
            moveTo(12f, 19f); lineTo(12f, 21f)
            moveTo(3f, 12f); lineTo(5f, 12f)
            moveTo(19f, 12f); lineTo(21f, 12f)
            moveTo(5.6f, 5.6f); lineTo(7f, 7f)
            moveTo(17f, 17f); lineTo(18.4f, 18.4f)
            moveTo(18.4f, 5.6f); lineTo(17f, 7f)
            moveTo(7f, 17f); lineTo(5.6f, 18.4f)
        }
    }

    val Moon: ImageVector by lazy {
        odVector("Moon") {
            moveTo(19f, 14.5f)
            arcTo(7.5f, 7.5f, 0f, true, true, 9.5f, 5f)
            arcTo(6f, 6f, 0f, false, false, 19f, 14.5f)
            close()
        }
    }
}
