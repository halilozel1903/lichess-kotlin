package io.github.halilozel1903.lichess.sample

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The line icons of the app, on a 24 by 24 grid. */
object Icons {
    val Puzzle = icon("M4 8H8.500A2.200 2.200 0 1 1 12.500 8H17V12.500A2.200 2.200 0 1 1 17 16.500V20H4Z")
    val Tv = icon("M3 7H21V19H3ZM8 3L12 7L16 3")
    val Players = icon("M9 11A3.500 3.500 0 1 0 9 4A3.500 3.500 0 0 0 9 11ZM2.500 20C2.500 16 5 14 9 14C13 14 15.500 16 15.500 20M16 4.500A3.300 3.300 0 0 1 16 10.800M18 14.500C20.300 15.300 21.500 17.200 21.500 20")
    val Back = icon("M19 12H5M11 6L5 12L11 18")

    private fun icon(path: String): ImageVector = ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).addPath(
        addPathNodes(path),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()
}
