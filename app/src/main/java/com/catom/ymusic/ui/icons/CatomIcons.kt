package com.catom.ymusic.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Unified lucide-style vector icons (24x24 viewport, consistent stroke weight).
 */
object CatomIcons {
    private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()

    val Heart: ImageVector by lazy {
        icon("Heart") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19f, 14f)
                curveTo(20.49f, 12.54f, 22f, 10.79f, 22f, 8.5f)
                curveTo(22f, 5.46f, 19.54f, 3f, 16.5f, 3f)
                curveTo(14.74f, 3f, 13.09f, 3.81f, 12f, 5.09f)
                curveTo(10.91f, 3.81f, 9.26f, 3f, 7.5f, 3f)
                curveTo(4.46f, 3f, 2f, 5.46f, 2f, 8.5f)
                curveTo(2f, 10.79f, 3.51f, 12.54f, 5f, 14f)
                lineTo(12f, 21f)
                close()
            }
        }
    }

    val HeartFilled: ImageVector by lazy {
        icon("HeartFilled") {
            path(
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19f, 14f)
                curveTo(20.49f, 12.54f, 22f, 10.79f, 22f, 8.5f)
                curveTo(22f, 5.46f, 19.54f, 3f, 16.5f, 3f)
                curveTo(14.74f, 3f, 13.09f, 3.81f, 12f, 5.09f)
                curveTo(10.91f, 3.81f, 9.26f, 3f, 7.5f, 3f)
                curveTo(4.46f, 3f, 2f, 5.46f, 2f, 8.5f)
                curveTo(2f, 10.79f, 3.51f, 12.54f, 5f, 14f)
                lineTo(12f, 21f)
                close()
            }
        }
    }

    val WaveTarget: ImageVector by lazy {
        icon("WaveTarget") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f
            ) {
                moveTo(12f, 3f)
                curveTo(16.97f, 3f, 21f, 7.03f, 21f, 12f)
                curveTo(21f, 16.97f, 16.97f, 21f, 12f, 21f)
                curveTo(7.03f, 21f, 3f, 16.97f, 3f, 12f)
                curveTo(3f, 7.03f, 7.03f, 3f, 12f, 3f)
                close()
            }
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f
            ) {
                moveTo(12f, 8f)
                curveTo(14.21f, 8f, 16f, 9.79f, 16f, 12f)
                curveTo(16f, 14.21f, 14.21f, 16f, 12f, 16f)
                curveTo(9.79f, 16f, 8f, 14.21f, 8f, 12f)
                curveTo(8f, 9.79f, 9.79f, 8f, 12f, 8f)
                close()
            }
        }
    }

    val Sliders: ImageVector by lazy {
        icon("Sliders") {
            // Vertical sliders matching the mockup
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(5f, 4f); lineTo(5f, 10f)
                moveTo(5f, 14f); lineTo(5f, 20f)
                moveTo(3f, 14f); lineTo(7f, 14f)

                moveTo(12f, 4f); lineTo(12f, 7f)
                moveTo(12f, 11f); lineTo(12f, 20f)
                moveTo(10f, 7f); lineTo(14f, 7f)

                moveTo(19f, 4f); lineTo(19f, 13f)
                moveTo(19f, 17f); lineTo(19f, 20f)
                moveTo(17f, 17f); lineTo(21f, 17f)
            }
        }
    }

    val Play: ImageVector by lazy {
        icon("Play") {
            path(
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.5f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7f, 5f)
                lineTo(19f, 12f)
                lineTo(7f, 19f)
                close()
            }
        }
    }

    val Pause: ImageVector by lazy {
        icon("Pause") {
            path(
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.5f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.5f, 5f); lineTo(10f, 5f); lineTo(10f, 19f); lineTo(6.5f, 19f); close()
                moveTo(14f, 5f); lineTo(17.5f, 5f); lineTo(17.5f, 19f); lineTo(14f, 19f); close()
            }
        }
    }

    val SkipNext: ImageVector by lazy {
        icon("SkipNext") {
            path(
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.4f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4.5f, 6f); lineTo(12f, 12f); lineTo(4.5f, 18f); close()
                moveTo(12f, 6f); lineTo(19.5f, 12f); lineTo(12f, 18f); close()
            }
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(20.5f, 6f); lineTo(20.5f, 18f)
            }
        }
    }

    val SkipPrev: ImageVector by lazy {
        icon("SkipPrev") {
            path(
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.4f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19.5f, 6f); lineTo(12f, 12f); lineTo(19.5f, 18f); close()
                moveTo(12f, 6f); lineTo(4.5f, 12f); lineTo(12f, 18f); close()
            }
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(3.5f, 6f); lineTo(3.5f, 18f)
            }
        }
    }

    val Search: ImageVector by lazy {
        icon("Search") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(11f, 4f)
                curveTo(14.87f, 4f, 18f, 7.13f, 18f, 11f)
                curveTo(18f, 14.87f, 14.87f, 18f, 11f, 18f)
                curveTo(7.13f, 18f, 4f, 14.87f, 4f, 11f)
                curveTo(4f, 7.13f, 7.13f, 4f, 11f, 4f)
                close()
                moveTo(20.5f, 20.5f)
                lineTo(16.2f, 16.2f)
            }
        }
    }

    val Download: ImageVector by lazy {
        icon("Download") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 4f); lineTo(12f, 15f)
                moveTo(7.5f, 11f); lineTo(12f, 15.5f); lineTo(16.5f, 11f)
                moveTo(5f, 19.5f); lineTo(19f, 19.5f)
            }
        }
    }

    val Check: ImageVector by lazy {
        icon("Check") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 12.5f); lineTo(9.5f, 17f); lineTo(19f, 7.5f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        icon("Refresh") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20f, 11f)
                arcTo(8f, 8f, 0f, false, false, 6.2f, 5.5f)
                lineTo(4f, 7.8f)
                moveTo(4f, 3.5f); lineTo(4f, 8f); lineTo(8.5f, 8f)
                moveTo(4f, 13f)
                arcTo(8f, 8f, 0f, false, false, 17.8f, 18.5f)
                lineTo(20f, 16.2f)
                moveTo(20f, 20.5f); lineTo(20f, 16f); lineTo(15.5f, 16f)
            }
        }
    }

    val Folder: ImageVector by lazy {
        icon("Folder") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 7f)
                lineTo(3f, 18f)
                lineTo(21f, 18f)
                lineTo(21f, 9f)
                lineTo(12f, 9f)
                lineTo(10f, 6f)
                lineTo(4f, 6f)
                close()
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        icon("ChevronDown") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f)
            }
        }
    }

    val Close: ImageVector by lazy {
        icon("Close") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(6f, 6f); lineTo(18f, 18f)
                moveTo(18f, 6f); lineTo(6f, 18f)
            }
        }
    }

    val Shuffle: ImageVector by lazy {
        icon("Shuffle") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 7f); lineTo(8f, 7f); lineTo(15.5f, 17f); lineTo(20f, 17f)
                moveTo(17.5f, 14.5f); lineTo(20f, 17f); lineTo(17.5f, 19.5f)
                moveTo(4f, 17f); lineTo(8f, 17f); lineTo(10.5f, 13.5f)
                moveTo(13.2f, 10f); lineTo(15.5f, 7f); lineTo(20f, 7f)
                moveTo(17.5f, 4.5f); lineTo(20f, 7f); lineTo(17.5f, 9.5f)
            }
        }
    }

    val Trash: ImageVector by lazy {
        icon("Trash") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 7f); lineTo(20f, 7f)
                moveTo(9f, 7f); lineTo(9f, 4.5f); lineTo(15f, 4.5f); lineTo(15f, 7f)
                moveTo(6.5f, 7f); lineTo(7.5f, 20f); lineTo(16.5f, 20f); lineTo(17.5f, 7f)
            }
        }
    }

    val Logout: ImageVector by lazy {
        icon("Logout") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(14f, 5f); lineTo(6f, 5f); lineTo(6f, 19f); lineTo(14f, 19f)
                moveTo(10f, 12f); lineTo(20f, 12f)
                moveTo(17f, 8.5f); lineTo(20.5f, 12f); lineTo(17f, 15.5f)
            }
        }
    }

    val MusicNote: ImageVector by lazy {
        icon("MusicNote") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(10f, 18f)
                lineTo(10f, 6f)
                lineTo(19f, 4f)
                lineTo(19f, 16f)
                moveTo(10f, 18f)
                arcTo(2.5f, 2.5f, 0f, true, true, 5f, 18f)
                arcTo(2.5f, 2.5f, 0f, true, true, 10f, 18f)
                moveTo(19f, 16f)
                arcTo(2.5f, 2.5f, 0f, true, true, 14f, 16f)
                arcTo(2.5f, 2.5f, 0f, true, true, 19f, 16f)
            }
        }
    }

    val ThumbsDown: ImageVector by lazy {
        icon("ThumbsDown") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(17f, 14f); lineTo(19.6f, 14f)
                curveTo(20.9f, 14f, 22f, 13f, 21.8f, 11.7f)
                lineTo(20.4f, 4.7f)
                curveTo(20.2f, 3.7f, 19.3f, 3f, 18.2f, 3f)
                lineTo(17f, 3f); close()
                moveTo(17f, 14f)
                lineTo(13f, 21f)
                curveTo(12f, 21f, 11f, 20.1f, 11f, 19f)
                lineTo(11f, 15f)
                lineTo(4.7f, 15f)
                curveTo(3.4f, 15f, 2.4f, 13.8f, 2.7f, 12.5f)
                lineTo(4.3f, 5.5f)
                curveTo(4.6f, 4.1f, 5.8f, 3f, 7.3f, 3f)
                lineTo(17f, 3f)
            }
        }
    }

    val ListRows: ImageVector by lazy {
        icon("ListRows") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 6f); lineTo(20f, 6f)
                moveTo(4f, 12f); lineTo(20f, 12f)
                moveTo(4f, 18f); lineTo(20f, 18f)
            }
        }
    }

    val GridTiles: ImageVector by lazy {
        icon("GridTiles") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 4f); lineTo(10.5f, 4f); lineTo(10.5f, 10.5f); lineTo(4f, 10.5f); close()
                moveTo(13.5f, 4f); lineTo(20f, 4f); lineTo(20f, 10.5f); lineTo(13.5f, 10.5f); close()
                moveTo(4f, 13.5f); lineTo(10.5f, 13.5f); lineTo(10.5f, 20f); lineTo(4f, 20f); close()
                moveTo(13.5f, 13.5f); lineTo(20f, 13.5f); lineTo(20f, 20f); lineTo(13.5f, 20f); close()
            }
        }
    }

    val CarouselH: ImageVector by lazy {
        icon("CarouselH") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7.5f, 5f); lineTo(16.5f, 5f); lineTo(16.5f, 19f); lineTo(7.5f, 19f); close()
                moveTo(3f, 8f); lineTo(5f, 8f); lineTo(5f, 16f); lineTo(3f, 16f)
                moveTo(21f, 8f); lineTo(19f, 8f); lineTo(19f, 16f); lineTo(21f, 16f)
            }
        }
    }

    val CarouselV: ImageVector by lazy {
        icon("CarouselV") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 7.5f); lineTo(19f, 7.5f); lineTo(19f, 16.5f); lineTo(5f, 16.5f); close()
                moveTo(8f, 3f); lineTo(8f, 5f); lineTo(16f, 5f); lineTo(16f, 3f)
                moveTo(8f, 21f); lineTo(8f, 19f); lineTo(16f, 19f); lineTo(16f, 21f)
            }
        }
    }

    val StopSquare: ImageVector by lazy {
        icon("StopSquare") {
            path(
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.2f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7f, 7f); lineTo(17f, 7f); lineTo(17f, 17f); lineTo(7f, 17f); close()
            }
        }
    }

    val ArrowBack: ImageVector by lazy {
        icon("ArrowBack") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19f, 12f); lineTo(5f, 12f)
                moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        icon("ChevronRight") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f)
            }
        }
    }

    val SoundLab: ImageVector by lazy {
        icon("SoundLab") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 10f); lineTo(3f, 14f)
                moveTo(7.5f, 6f); lineTo(7.5f, 18f)
                moveTo(12f, 3.5f); lineTo(12f, 20.5f)
                moveTo(16.5f, 7f); lineTo(16.5f, 17f)
                moveTo(21f, 10f); lineTo(21f, 14f)
            }
        }
    }

    val Link: ImageVector by lazy {
        icon("Link") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(10f, 13f)
                curveTo(10.43f, 13.57f, 10.98f, 14.04f, 11.61f, 14.37f)
                curveTo(12.89f, 15.05f, 14.45f, 14.94f, 15.62f, 14.1f)
                curveTo(15.72f, 14.03f, 15.81f, 13.95f, 15.9f, 13.86f)
                lineTo(18.9f, 10.86f)
                curveTo(20.51f, 9.2f, 20.47f, 6.55f, 18.81f, 4.94f)
                curveTo(17.18f, 3.36f, 14.59f, 3.36f, 12.96f, 4.94f)
                lineTo(11.24f, 6.65f)
                moveTo(14f, 11f)
                curveTo(13.57f, 10.43f, 13.02f, 9.96f, 12.39f, 9.63f)
                curveTo(11.11f, 8.95f, 9.55f, 9.06f, 8.38f, 9.9f)
                curveTo(8.28f, 9.97f, 8.19f, 10.05f, 8.1f, 10.14f)
                lineTo(5.1f, 13.14f)
                curveTo(3.49f, 14.8f, 3.53f, 17.45f, 5.19f, 19.06f)
                curveTo(6.82f, 20.64f, 9.41f, 20.64f, 11.04f, 19.06f)
                lineTo(12.75f, 17.35f)
            }
        }
    }
}
