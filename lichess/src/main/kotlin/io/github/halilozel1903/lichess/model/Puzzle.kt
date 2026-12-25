package io.github.halilozel1903.lichess.model

import io.github.halilozel1903.lichess.chess.Move
import io.github.halilozel1903.lichess.chess.Position
import io.github.halilozel1903.lichess.chess.Side
import kotlinx.serialization.Serializable

/** A puzzle, taken from a game that was played on Lichess. */
public data class Puzzle(
    val id: String,
    val rating: Int,
    /** How often it has been played. */
    val plays: Int,
    /** What it is about, such as `endgame`, `fork` or `mateIn2`. */
    val themes: List<String>,
    /** The position to solve. The side to move is the one who solves it. */
    val position: Position,
    /** The move that led to [position]. */
    val lastMove: Move?,
    /** The moves to find, with the answers of the other side in between. */
    val solution: List<Move>,
    /** The game it comes from. */
    val game: PuzzleGame,
) {
    /** Starts solving. */
    public fun start(): PuzzleSession = PuzzleSession(position, lastMove, solution, position.turn)
}

/** The game a [Puzzle] comes from. */
@Serializable
public data class PuzzleGame(
    val id: String,
    val rated: Boolean,
    /** The time control, such as `5+0`. */
    val clock: String = "",
    val players: List<PuzzlePlayer>,
    internal val pgn: String = "",
)

/** A player of a [PuzzleGame]. */
@Serializable
public data class PuzzlePlayer(val name: String, val color: Side, val rating: Int? = null, val title: String? = null)

/**
 * A puzzle that is being solved. It never changes; [play] and [reply] return the next step.
 *
 * ```kotlin
 * val next = session.play(move)          // null: that is not the solution
 * if (next != null && !next.isSolved) {
 *     show(next)
 *     show(next.reply())                 // the other side answers
 * }
 * ```
 */
public class PuzzleSession internal constructor(
    /** The position on the board. */
    public val position: Position,
    /** The last move, by either side. */
    public val lastMove: Move?,
    private val remaining: List<Move>,
    /** The side that solves the puzzle. */
    public val side: Side,
) {
    /** Whether every move has been found. */
    public val isSolved: Boolean get() = remaining.isEmpty()

    /** Whether it is time to find a move. False after a right move, until [reply]. */
    public val isYourTurn: Boolean get() = !isSolved && position.turn == side

    /** The move to find now, for a hint. Null when it isn't your turn. */
    public val hint: Move? get() = remaining.firstOrNull()?.takeIf { isYourTurn }

    /**
     * The next step when [move] is right, or null when it is not. Any move that mates is right, like on Lichess.
     */
    public fun play(move: Move): PuzzleSession? {
        val expected = hint ?: return null
        if (!position.isLegal(move)) return null
        val next = position.play(move)
        return when {
            position.normalize(move) == position.normalize(expected) -> step(remaining.drop(1), move)
            next.isCheckmate -> step(emptyList(), move)
            else -> null
        }
    }

    /** Plays the answer of the other side. Returns this session when there is none. */
    public fun reply(): PuzzleSession {
        val answer = remaining.firstOrNull()?.takeIf { position.turn != side } ?: return this
        return step(remaining.drop(1), answer)
    }

    private fun step(remaining: List<Move>, move: Move) = PuzzleSession(position.play(move), move, remaining, side)
}

/** How hard [nextPuzzle][io.github.halilozel1903.lichess.LichessClient.nextPuzzle] should be. Without a token, normal is 1500. */
public enum class PuzzleDifficulty(internal val key: String) {
    Easiest("easiest"),
    Easier("easier"),
    Normal("normal"),
    Harder("harder"),
    Hardest("hardest"),
}

@Serializable
internal data class PuzzleAndGame(val puzzle: Data, val game: PuzzleGame) {
    @Serializable
    internal data class Data(
        val id: String,
        val rating: Int,
        val plays: Int,
        val initialPly: Int,
        val solution: List<String>,
        val themes: List<String> = emptyList(),
        val fen: String? = null,
        val lastMove: String? = null,
    )

    fun toPuzzle(): Puzzle {
        // Older answers have no position, only the game up to it.
        val (position, lastMove) = if (puzzle.fen != null) {
            Position.parse(puzzle.fen) to puzzle.lastMove?.let(Move::of)
        } else {
            replay()
        }
        return Puzzle(
            id = puzzle.id,
            rating = puzzle.rating,
            plays = puzzle.plays,
            themes = puzzle.themes,
            position = position,
            lastMove = lastMove,
            solution = puzzle.solution.map { requireNotNull(Move.of(it)) { "\"$it\" is not a move" } },
            game = game,
        )
    }

    private fun replay(): Pair<Position, Move?> =
        game.pgn.split(' ').take(puzzle.initialPly + 1).fold(Position.Initial to null as Move?) { (position, _), san ->
            val move = requireNotNull(position.findSan(san)) { "$san is not a move in $position" }
            position.play(move) to move
        }
}
