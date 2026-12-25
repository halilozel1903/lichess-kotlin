package io.github.halilozel1903.lichess.board

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import io.github.halilozel1903.lichess.chess.Piece
import io.github.halilozel1903.lichess.chess.Role
import io.github.halilozel1903.lichess.chess.Side

/** One piece on its own, for lists, dialogs and captured pieces. */
@Composable
public fun ChessPiece(piece: Piece, modifier: Modifier = Modifier, colors: ChessBoardColors = ChessBoardColors()) {
    Image(rememberVectorPainter(remember(piece, colors) { pieceVector(piece, colors) }), pieceName(piece), modifier)
}

@Composable
internal fun rememberPiecePainters(colors: ChessBoardColors): Map<Piece, Painter> =
    Side.entries.flatMap { side -> Role.entries.map { Piece(side, it) } }
        .associateWith { piece -> rememberVectorPainter(remember(piece, colors) { pieceVector(piece, colors) }) }

internal fun pieceName(piece: Piece): String = "${piece.side.name} ${piece.role.name.lowercase()}"

/** The outline and the inner lines of a piece on a 45 by 45 grid. */
private fun shape(role: Role): Pair<String, String> = when (role) {
    Role.Pawn -> "M22.5 9a5.500 5.500 0 0 1 3.700 9.600C27 25 29 29 32.500 32.500V37H12.500V32.500C16 29 18 25 18.800 18.600A5.500 5.500 0 0 1 22.500 9Z" to
        "M15 33H30"

    Role.Rook -> "M11.500 9H17V12.500H20.200V9H24.800V12.500H28V9H33.500V17L30 20V29.500L33.500 33V37H11.500V33L15 29.500V20L11.500 17Z" to
        "M15.500 20H29.500M15.500 29.500H29.500"

    Role.Knight ->
        "M20 11.500L20.500 7.500L24.500 11C31.500 12.500 35 19.500 34.500 27C34.300 30 33.500 32.500 33 37H13.500C13.500 29.500 19.500 27.500 20.500 22" +
            "C18 24.200 15.700 24 14 26C12.800 27.300 10.500 27 9.700 25C9.300 23.800 9.700 22.800 10.500 21.500C12.500 18.500 13 14 20 11.500Z" to
            "M18.200 17.200L18.300 17.200M28 15C31 18 32 23 31 29"

    Role.Bishop -> "M22.500 6A2.600 2.600 0 0 1 24.400 10.400C29.500 14.500 32 19 31 24C30.500 26.500 29 28.500 27.500 29.500L33.500 33V37H11.500V33L17.500 29.500" +
        "C16 28.500 14.500 26.500 14 24C13 19 15.500 14.500 20.600 10.400A2.600 2.600 0 0 1 22.500 6Z" to "M22.500 15.500V24M18.500 19H26.500M17.500 29.500H27.500"

    Role.Queen -> "M8.500 13.500L14.500 20.500L16 9.500L22.500 19L29 9.500L30.500 20.500L36.500 13.500L32 32.500L33.500 37H11.500L13 32.500Z" to "M13.500 30.500C19 29 26 29 31.500 30.500"

    Role.King -> "M21 5.500H24V8H26.500V11H24V14.500C30.500 12.500 36.500 15.500 36 21.500C35.700 25.500 33 28.500 31 31L33 37H12L14 31" +
        "C12 28.500 9.300 25.500 9 21.500C8.500 15.500 14.500 12.500 21 14.500V11H18.500V8H21Z" to "M22.500 18V26M14.500 31C19.500 29.500 25.500 29.500 30.500 31"
}

private fun pieceVector(piece: Piece, colors: ChessBoardColors): ImageVector {
    val white = piece.side == Side.White
    val fill = SolidColor(if (white) colors.whitePiece else colors.blackPiece)
    val outline = SolidColor(colors.pieceOutline)
    // The lines inside a dark piece are light, or they would not show.
    val detail = SolidColor(if (white) colors.pieceOutline else colors.whitePiece.copy(alpha = 0.75f))
    val (body, lines) = shape(piece.role)
    return ImageVector.Builder(defaultWidth = 45.dp, defaultHeight = 45.dp, viewportWidth = 40.5f, viewportHeight = 40.5f)
        .addGroup(translationX = -2.25f, translationY = -1.25f)
        .addPath(addPathNodes(body), fill = fill, stroke = outline, strokeLineWidth = 1.6f, strokeLineJoin = StrokeJoin.Round)
        .addPath(
            addPathNodes(lines),
            stroke = detail,
            strokeLineWidth = if (piece.role == Role.Knight) 1.8f else 1.5f,
            strokeLineCap = StrokeCap.Round,
        )
        .clearGroup()
        .build()
}
