package launcher.drawing

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The few icons the launcher draws itself, as thin lines on a 24 by 24 grid. */
internal object Icons {
    val mic = icon("M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3zM5 11a7 7 0 0 0 14 0M12 18v3")
    val send = icon("M12 20V5M6 11l6-6 6 6")
    val stop = icon("M7 7h10v10H7z")
    val back = icon("M15 5l-7 7 7 7")
    val settings = icon("M4 7h9M17 7h3M4 17h3M11 17h9M15 5v4M9 15v4")
    val apps = icon("M5 5h.01M12 5h.01M19 5h.01M5 12h.01M12 12h.01M19 12h.01M5 19h.01M12 19h.01M19 19h.01", 3f)
    val new = icon("M12 5v14M5 12h14")
    val down = icon("M6 9l6 6 6-6")
    val next = icon("M9 5l7 7-7 7")
    val close = icon("M6 6l12 12M18 6L6 18")
    val expand = icon("M14 4h6v6M20 4l-7 7M10 20H4v-6M4 20l7-7")
    val wave = icon("M2 12h2q2-9 4 0t4 0t4 0t4 0h2")

    val bulb = icon("M9 18h6M10 21h4M8.6 14.6A6 6 0 1 1 15.4 14.6C14.6 15.2 14.5 15.7 14.5 16h-5c0-.3-.1-.8-.9-1.4z")
    val step = icon("M7 3h7l4 4v14H7zM14 3v4h4")

    val warning = icon("M12 4l9 16H3zM12 10v4M12 17h.01")

    private fun icon(path: String, width: Float = 1.8f) = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round).build()
}
