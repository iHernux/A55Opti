package com.ihernux.a55opti.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lucide / Solar Linear cizgi disiplininde 1.8f kalinlikli, sifir bagimlilikli vektor ikonlar.
 */
object OptiIcons {
    private const val STROKE = 1.8f

    val Bolt: ImageVector by lazy {
        strokeIcon("Bolt") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(13.2f, 2.5f)
                lineTo(4.8f, 13.4f)
                horizontalLineTo(11.6f)
                lineTo(10.8f, 21.5f)
                lineTo(19.2f, 10.6f)
                horizontalLineTo(12.4f)
                close()
            }
        }
    }

    val Apps: ImageVector by lazy {
        strokeIcon("Apps") {
            val s = SolidColor(Color.Black)
            path(
                fill = null,
                stroke = s,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5.2f, 4f); horizontalLineTo(8.8f); quadTo(10f, 4f, 10f, 5.2f)
                verticalLineTo(8.8f); quadTo(10f, 10f, 8.8f, 10f); horizontalLineTo(5.2f)
                quadTo(4f, 10f, 4f, 8.8f); verticalLineTo(5.2f); quadTo(4f, 4f, 5.2f, 4f); close()

                moveTo(15.2f, 4f); horizontalLineTo(18.8f); quadTo(20f, 4f, 20f, 5.2f)
                verticalLineTo(8.8f); quadTo(20f, 10f, 18.8f, 10f); horizontalLineTo(15.2f)
                quadTo(14f, 10f, 14f, 8.8f); verticalLineTo(5.2f); quadTo(14f, 4f, 15.2f, 4f); close()

                moveTo(5.2f, 14f); horizontalLineTo(8.8f); quadTo(10f, 14f, 10f, 15.2f)
                verticalLineTo(18.8f); quadTo(10f, 20f, 8.8f, 20f); horizontalLineTo(5.2f)
                quadTo(4f, 20f, 4f, 18.8f); verticalLineTo(15.2f); quadTo(4f, 14f, 5.2f, 14f); close()

                moveTo(15.2f, 14f); horizontalLineTo(18.8f); quadTo(20f, 14f, 20f, 15.2f)
                verticalLineTo(18.8f); quadTo(20f, 20f, 18.8f, 20f); horizontalLineTo(15.2f)
                quadTo(14f, 20f, 14f, 18.8f); verticalLineTo(15.2f); quadTo(14f, 14f, 15.2f, 14f); close()
            }
        }
    }

    val Pulse: ImageVector by lazy {
        strokeIcon("Pulse") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 12f)
                horizontalLineTo(7f)
                lineTo(9.8f, 5.5f)
                lineTo(14.2f, 18.5f)
                lineTo(17f, 12f)
                horizontalLineTo(21f)
            }
        }
    }

    val Shield: ImageVector by lazy {
        strokeIcon("Shield") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 2.8f)
                lineTo(19.5f, 5.8f)
                verticalLineTo(11.6f)
                curveTo(19.5f, 16.4f, 16.2f, 19.8f, 12f, 21.3f)
                curveTo(7.8f, 19.8f, 4.5f, 16.4f, 4.5f, 11.6f)
                verticalLineTo(5.8f)
                close()
            }
        }
    }

    val Search: ImageVector by lazy {
        strokeIcon("Search") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(11f, 4f)
                arcTo(7f, 7f, 0f, true, true, 10.99f, 4f)
                close()
                moveTo(16.2f, 16.2f)
                lineTo(20.2f, 20.2f)
            }
        }
    }

    val CheckCircle: ImageVector by lazy {
        strokeIcon("CheckCircle") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3f)
                arcTo(9f, 9f, 0f, true, true, 11.99f, 3f)
                close()
                moveTo(8.3f, 12.2f)
                lineTo(10.8f, 14.7f)
                lineTo(15.8f, 9.6f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("ChevronRight") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9.5f, 6.5f)
                lineTo(15f, 12f)
                lineTo(9.5f, 17.5f)
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        strokeIcon("ChevronDown") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.5f, 9.5f)
                lineTo(12f, 15f)
                lineTo(17.5f, 9.5f)
            }
        }
    }

    val Wrench: ImageVector by lazy {
        strokeIcon("Wrench") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(14.7f, 6.3f)
                arcTo(1f, 1f, 0f, false, false, 14.7f, 7.7f)
                lineTo(16.3f, 9.3f)
                arcTo(1f, 1f, 0f, false, false, 17.7f, 9.3f)
                lineTo(21.47f, 5.53f)
                arcTo(6f, 6f, 0f, false, true, 13.53f, 13.47f)
                lineTo(6.62f, 20.38f)
                arcTo(2.12f, 2.12f, 0f, false, true, 3.62f, 17.38f)
                lineTo(10.53f, 10.47f)
                arcTo(6f, 6f, 0f, false, true, 18.47f, 2.53f)
                close()
            }
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("Close") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.5f, 6.5f)
                lineTo(17.5f, 17.5f)
                moveTo(17.5f, 6.5f)
                lineTo(6.5f, 17.5f)
            }
        }
    }

    private fun strokeIcon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()
}
