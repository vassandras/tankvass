package hu.maus145.dashboard.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Vonalas ikonok az elfogadott látványtervből. */
object MausIcons {
    val Gauge = lineIcon("Gauge", "M4 14 a8 8 0 0 1 16 0 M12 14 L16 9 M4 18 H20")
    val Sliders = lineIcon("Sliders", "M4 7 H20 M4 12 H20 M4 17 H20 M9 5 V9 M15 10 V14 M8 15 V19")
    val Move = lineIcon("Move", "M12 3 V21 M3 12 H21 M9 6 L12 3 L15 6 M9 18 L12 21 L15 18 M6 9 L3 12 L6 15 M18 9 L21 12 L18 15")
    val Sound = lineIcon("Sound", "M4 9 H8 L13 5 V19 L8 15 H4 Z M17 9 a4 4 0 0 1 0 6")
    val Install = lineIcon("Install", "M12 4 V14 M8 10 L12 14 L16 10 M5 19 H19")
    val Back = lineIcon("Back", "M15 5 L8 12 L15 19")
    val Aim = lineIcon("Aim", "M12 3 V7 M12 17 V21 M3 12 H7 M17 12 H21 M12 9 a3 3 0 1 0 0.01 0")
    val Fire = lineIcon("Fire", "M12 3 C13 8 18 9 18 15 a6 6 0 0 1 -12 0 C6 12 8 11 9 8 C10 10 11 10 12 3")
    val Bolt = lineIcon("Bolt", "M13 2 L5 14 H11 L10 22 L19 9 H13 Z")
    val Power = lineIcon("Power", "M12 3 V12 M6.5 7 a8 8 0 1 0 11 0")

    private fun lineIcon(name: String, pathData: String): ImageVector =
        ImageVector.Builder(name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = PathParser().parsePathString(pathData).toNodes(),
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
            .build()
}
