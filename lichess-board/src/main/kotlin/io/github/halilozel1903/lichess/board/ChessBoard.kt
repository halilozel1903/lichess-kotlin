package io.github.halilozel1903.lichess.board

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.halilozel1903.lichess.chess.Move
import io.github.halilozel1903.lichess.chess.Piece
import io.github.halilozel1903.lichess.chess.Position
import io.github.halilozel1903.lichess.chess.Side
import io.github.halilozel1903.lichess.chess.Square
import kotlin.math.abs

/** The colors of a [ChessBoard] and its pieces. */
@Immutable
public data class ChessBoardColors(
    val lightSquare: Color = Color(0xFFE8EEE9),
    val darkSquare: Color = Color(0xFF6F9A92),
    /** Laid over both squares of the last move. */
    val lastMove: Color = Color(0x80F2C14E),
    /** Laid over the square of the piece that is picked up. */
    val selected: Color = Color(0xB3F2A03D),
    /** The dots on the squares where the piece can go. */
    val target: Color = Color(0x59152A27),
    /** Laid over the square that a hint points to. */
    val hint: Color = Color(0xB35AA9E6),
    /** The glow behind a king in check. */
    val check: Color = Color(0xFFE5484D),
    val whitePiece: Color = Color(0xFFFFFDF8),
    val blackPiece: Color = Color(0xFF2C3335),
    val pieceOutline: Color = Color(0xFF15191A),
)

/**
 * A chess board. Pieces glide when [position] changes, whatever changed it.
 *
 * With [onMove] the side to move can be played, by tapping a piece and a square or by dragging. Only legal moves can be
 * made, and a pawn on the last rank asks what to become. The board does not change by itself: show the position after
 * the move, or don't, and the piece goes back.
 *
 * ```kotlin
 * var position by remember { mutableStateOf(Position.Initial) }
 * ChessBoard(position, onMove = { position = position.play(it) })
 * ```
 *
 * @param orientation the side at the bottom.
 * @param lastMove the move to mark.
 * @param hint a square to point to.
 * @param onMove null for a board that is only to look at.
 * @param describe what a screen reader says for a square.
 */
@Composable
public fun ChessBoard(
    position: Position,
    modifier: Modifier = Modifier,
    orientation: Side = Side.White,
    lastMove: Move? = null,
    hint: Square? = null,
    showCoordinates: Boolean = true,
    colors: ChessBoardColors = remember { ChessBoardColors() },
    animationSpec: AnimationSpec<Float> = tween(220),
    describe: (Square, Piece?) -> String = { square, piece -> if (piece == null) "$square" else "${pieceName(piece)}, $square" },
    onMove: ((Move) -> Unit)? = null,
) {
    val legal = remember(position, onMove != null) { if (onMove != null) position.legalMoves().groupBy { it.from } else emptyMap() }
    var selected by remember(position) { mutableStateOf<Square?>(null) }
    var dragged by remember(position) { mutableStateOf<Offset?>(null) }
    var promotion by remember(position) { mutableStateOf<List<Move>>(emptyList()) }
    val slides = rememberSlides(position, animationSpec)
    val currentOnMove by rememberUpdatedState(onMove)

    fun move(from: Square, to: Square, dropped: Boolean): Boolean {
        val moves = legal[from].orEmpty().filter { it.to == to }
        if (moves.size > 1) promotion = moves
        if (moves.size == 1) {
            slides.dropped = to.takeIf { dropped }
            currentOnMove?.invoke(moves.single())
            selected = null
        }
        return moves.isNotEmpty()
    }

    fun tap(square: Square) {
        val from = selected
        if (from != null && from != square && move(from, square, dropped = false)) return
        selected = square.takeIf { it != from && it in legal }
    }

    val painters = rememberPiecePainters(colors)
    val measurer = rememberTextMeasurer()
    val checked = remember(position) { position.checkedKing }

    // The board looks the same in right-to-left languages.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier.aspectRatio(1f)) {
            val cell = maxWidth / 8
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(legal, orientation) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val start = squareAt(down.position, size.width, orientation) ?: return@awaitEachGesture
                            if (promotion.isNotEmpty()) return@awaitEachGesture
                            if (start !in legal || selected != null && legal[selected].orEmpty().any { it.to == start }) {
                                if (waitForUpOrCancellation() != null) tap(start)
                                return@awaitEachGesture
                            }
                            down.consume()
                            val wasSelected = selected == start
                            selected = start
                            while (true) {
                                val change = awaitPointerEvent().changes.find { it.id == down.id } ?: break
                                val moved = dragged != null || (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                                if (change.changedToUp()) {
                                    change.consume()
                                    val target = squareAt(change.position, size.width, orientation)
                                    if (moved && target != null) move(start, target, dropped = true) else if (wasSelected) selected = null
                                    break
                                }
                                if (moved) dragged = change.position
                                change.consume()
                            }
                            dragged = null
                        }
                    }
                    .drawBehind {
                        val side = size.width / 8
                        for (index in 0..63) {
                            val square = Square(index)
                            val origin = originOf(square, orientation) * side
                            val area = Size(side, side)
                            drawRect(if (square.isLight) colors.lightSquare else colors.darkSquare, origin, area)
                            if (square == lastMove?.from || square == lastMove?.to) drawRect(colors.lastMove, origin, area)
                            if (square == selected) drawRect(colors.selected, origin, area)
                            if (square == hint) drawRect(colors.hint, origin, area)
                            if (square == checked) {
                                val center = origin + Offset(side / 2, side / 2)
                                drawRect(Brush.radialGradient(0.2f to colors.check, 1f to Color.Transparent, center = center, radius = side * 0.72f), origin, area)
                            }
                        }
                        if (showCoordinates) drawCoordinates(measurer, orientation, side, colors)
                        legal[selected].orEmpty().map { it.to }.distinct().forEach { target ->
                            val center = originOf(target, orientation) * side + Offset(side / 2, side / 2)
                            if (position[target] == null) {
                                drawCircle(colors.target, side * 0.15f, center)
                            } else {
                                drawCircle(colors.target, side * 0.44f, center, style = Stroke(side * 0.08f))
                            }
                        }
                        val held = selected.takeIf { dragged != null }
                        position.pieces.forEach { (square, piece) ->
                            if (square == held) return@forEach
                            val at = originOf(square, orientation)
                            val from = slides.from[square]?.let { originOf(it, orientation) } ?: at
                            val place = from + (at - from) * slides.progress.value
                            translate(place.x * side, place.y * side) { with(painters.getValue(piece)) { draw(Size(side, side)) } }
                        }
                        val finger = dragged
                        if (held != null && finger != null) {
                            // Larger and above the finger, so that it can be seen.
                            val large = side * 1.5f
                            translate(finger.x - large / 2, finger.y - large * 0.8f) {
                                with(painters.getValue(position[held]!!)) { draw(Size(large, large)) }
                            }
                        }
                    },
            )
            // Invisible squares for screen readers and switch access.
            val picked = selected
            val targets = legal[picked].orEmpty().map { it.to }
            Column {
                for (row in 0..7) {
                    Row(Modifier.fillMaxWidth()) {
                        for (column in 0..7) {
                            val square = squareAt(column, row, orientation)
                            Box(
                                Modifier.size(cell).semantics {
                                    contentDescription = describe(square, position[square])
                                    if (square in legal || square in targets) {
                                        this.selected = square == picked
                                        onClick { tap(square); true }
                                    }
                                },
                            )
                        }
                    }
                }
            }
            if (promotion.isNotEmpty()) {
                val at = originOf(promotion.first().to, orientation)
                Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable(null, null) { promotion = emptyList(); selected = null })
                promotion.forEachIndexed { index, move ->
                    // From the last rank towards the middle of the board.
                    val row = if (at.y < 4) index else 7 - index
                    ChessPiece(
                        Piece(position.turn, move.promotion!!),
                        Modifier.offset(cell * at.x, cell * row).size(cell).background(colors.lightSquare).clickable {
                            currentOnMove?.invoke(move)
                            promotion = emptyList()
                            selected = null
                        },
                        colors,
                    )
                }
            }
        }
    }
}

/** Where the pieces come from while they glide to their squares. */
private class Slides(val from: Map<Square, Square>, start: Float) {
    val progress = Animatable(start)

    /** The square a piece was dropped on. It is there already and must not glide. */
    var dropped: Square? = null
}

@Composable
private fun rememberSlides(position: Position, animationSpec: AnimationSpec<Float>): Slides {
    val previous = remember { arrayOfNulls<Any>(2) }
    val slides = remember(position) {
        val old = previous[0] as Position?
        val dropped = (previous[1] as Slides?)?.dropped
        val from = if (old == null) emptyMap() else slidesBetween(old, position) - setOfNotNull(dropped)
        Slides(from, start = if (from.isEmpty()) 1f else 0f).also {
            previous[0] = position
            previous[1] = it
        }
    }
    LaunchedEffect(slides) { slides.progress.animateTo(1f, animationSpec) }
    return slides
}

/** Matches every piece that is new on its square with the nearest one of its kind that has left its own. */
internal fun slidesBetween(old: Position, new: Position): Map<Square, Square> {
    val left = old.pieces.filter { (square, piece) -> new[square] != piece }.toMutableList()
    return buildMap {
        new.pieces.filter { (square, piece) -> old[square] != piece }.forEach { (square, piece) ->
            val origin = left.filter { it.second == piece }
                .minByOrNull { (from, _) -> maxOf(abs(from.file - square.file), abs(from.rank - square.rank)) } ?: return@forEach
            left -= origin
            put(square, origin.first)
        }
    }
}

/** Column and row on the screen, from the top left. */
private fun originOf(square: Square, orientation: Side): Offset =
    if (orientation == Side.White) Offset(square.file.toFloat(), 7f - square.rank) else Offset(7f - square.file, square.rank.toFloat())

private fun squareAt(column: Int, row: Int, orientation: Side): Square =
    if (orientation == Side.White) Square((7 - row) * 8 + column) else Square(row * 8 + 7 - column)

private fun squareAt(point: Offset, width: Int, orientation: Side): Square? {
    val column = (point.x * 8 / width).toInt()
    val row = (point.y * 8 / width).toInt()
    return if (point.x >= 0 && point.y >= 0 && column in 0..7 && row in 0..7) squareAt(column, row, orientation) else null
}

/** File letters along the bottom and rank numbers along the right, inside the squares. */
private fun DrawScope.drawCoordinates(measurer: TextMeasurer, orientation: Side, side: Float, colors: ChessBoardColors) {
    val style = TextStyle(fontSize = (side * 0.2f).toSp(), fontWeight = FontWeight.SemiBold)
    val padding = side * 0.05f
    for (index in 0..7) {
        val bottom = squareAt(index, 7, orientation)
        val file = measurer.measure("${'a' + bottom.file}", style)
        drawText(file, if (bottom.isLight) colors.darkSquare else colors.lightSquare, Offset(index * side + padding, 8 * side - file.size.height - padding / 2))
        val right = squareAt(7, index, orientation)
        val rank = measurer.measure("${right.rank + 1}", style)
        drawText(rank, if (right.isLight) colors.darkSquare else colors.lightSquare, Offset(8 * side - rank.size.width - padding, index * side + padding / 2))
    }
}
