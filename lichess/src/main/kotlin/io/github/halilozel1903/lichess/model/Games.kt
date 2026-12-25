package io.github.halilozel1903.lichess.model

import io.github.halilozel1903.lichess.chess.Position
import io.github.halilozel1903.lichess.chess.Side
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One side of a [Game]. */
@Serializable
public data class GamePlayer(
    /** Null when the computer or someone without an account plays. */
    val user: LightUser? = null,
    val rating: Int? = null,
    /** What the game did to the rating. */
    val ratingDiff: Int? = null,
    /** The strength of the computer, 1 to 8. */
    val aiLevel: Int? = null,
)

/** Both sides of a [Game]. */
@Serializable
public data class GamePlayers(val white: GamePlayer, val black: GamePlayer)

/** The opening of a game. */
@Serializable
public data class Opening(
    /** The code in the Encyclopaedia of Chess Openings, such as `D31`. */
    val eco: String,
    val name: String,
)

/** The time control of a game, in seconds. */
@Serializable
public data class Clock(val initial: Int, val increment: Int)

/** A game that has been played, or is still going on. Lichess holds back the last three moves of a running game. */
@Serializable
public data class Game(
    val id: String,
    val rated: Boolean,
    /** `standard`, `chess960`, `atomic` and so on. */
    val variant: String,
    /** `bullet`, `blitz`, `rapid` and so on. */
    val speed: String,
    /** Milliseconds since 1970. */
    val createdAt: Long,
    /** Milliseconds since 1970. */
    val lastMoveAt: Long,
    /** How it ended, such as `mate`, `resign`, `outoftime` or `draw`, or `started`. */
    val status: String,
    val players: GamePlayers,
    /** Null for a draw and for a running game. */
    val winner: Side? = null,
    val opening: Opening? = null,
    val clock: Clock? = null,
    private val initialFen: String? = null,
    @SerialName("moves") private val movesText: String = "",
) {
    /** The moves the way people read them: `e4`, `c5`, `Nf3`. */
    val moves: List<String> get() = movesText.split(' ').filter { it.isNotEmpty() }

    /**
     * Every position of the game, from the first to the last. Works for standard chess and Chess960, also from a set
     * position. For other variants it stops at the first move that standard chess doesn't have.
     */
    public fun positions(): List<Position> {
        val start = initialFen?.let(Position::parse) ?: Position.Initial
        return buildList {
            add(start)
            for (san in moves) add(last().run { play(findSan(san) ?: return@buildList) })
        }
    }
}

/** What the engines of Lichess think of a position. */
@Serializable
public data class CloudEval(
    val fen: String,
    val depth: Int,
    /** The best lines, the very best first. */
    @SerialName("pvs") val lines: List<EvalLine>,
)

/** One line of a [CloudEval]. */
@Serializable
public data class EvalLine(
    /** The advantage in hundredths of a pawn, positive when white is better. Null when there is a mate. */
    @SerialName("cp") val centipawns: Int? = null,
    /** Moves to mate, negative when black mates. */
    val mate: Int? = null,
    @SerialName("moves") private val movesText: String,
) {
    /** The moves in UCI. */
    val moves: List<String> get() = movesText.split(' ')
}
