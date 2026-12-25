package io.github.halilozel1903.lichess.model

import io.github.halilozel1903.lichess.chess.Move
import io.github.halilozel1903.lichess.chess.Position
import io.github.halilozel1903.lichess.chess.Side
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A channel of Lichess TV, which shows the best game of its kind that is played now. */
public enum class TvChannel(internal val key: String, public val title: String) {
    /** The best game of all. */
    Best("best", "Top rated"),
    Bullet("bullet", "Bullet"),
    Blitz("blitz", "Blitz"),
    Rapid("rapid", "Rapid"),
    Classical("classical", "Classical"),
    UltraBullet("ultraBullet", "UltraBullet"),
    Chess960("chess960", "Chess960"),
    Crazyhouse("crazyhouse", "Crazyhouse"),
    KingOfTheHill("kingOfTheHill", "King of the Hill"),
    ThreeCheck("threeCheck", "Three-check"),
    Antichess("antichess", "Antichess"),
    Atomic("atomic", "Atomic"),
    Horde("horde", "Horde"),
    RacingKings("racingKings", "Racing Kings"),

    /** Bots against each other. */
    Bot("bot", "Bots"),

    /** People against the computer. */
    Computer("computer", "Computer"),
}

/** The game on a [TvChannel], seen from its stronger player. */
@Serializable
public data class TvGame(
    val gameId: String,
    val user: LightUser,
    val rating: Int,
    /** The side that [user] plays. */
    val color: Side,
)

/** A player of a game on TV. */
@Serializable
public data class TvPlayer(
    val color: Side,
    val user: LightUser? = null,
    val rating: Int? = null,
    /** The time left when the game came on. */
    val seconds: Int = 0,
)

/** What the TV feed sends. */
public sealed interface TvEvent {
    /** The position after the event. */
    public val fen: String

    /** Another game is on. Always the first event. */
    @Serializable
    public data class Featured(
        val id: String,
        /** The side at the bottom of the board. */
        val orientation: Side,
        val players: List<TvPlayer>,
        override val fen: String,
    ) : TvEvent

    /** Someone moved. */
    @Serializable
    public data class Moved(
        override val fen: String,
        /** The move in UCI. Castling is written as the king taking its own rook. */
        @SerialName("lm") val move: String,
        @SerialName("wc") val whiteSeconds: Int,
        @SerialName("bc") val blackSeconds: Int,
    ) : TvEvent
}

/** The game on TV at this moment: everything a screen needs. */
public data class TvState(
    val gameId: String,
    /** The side at the bottom of the board. */
    val orientation: Side,
    val white: TvPlayer,
    val black: TvPlayer,
    val position: Position,
    val lastMove: Move?,
    /** White's time after the last move. It runs on while white thinks. */
    val whiteSeconds: Int,
    /** Black's time after the last move. It runs on while black thinks. */
    val blackSeconds: Int,
) {
    internal fun after(event: TvEvent.Moved) = copy(
        position = Position.parse(event.fen),
        lastMove = Move.of(event.move),
        whiteSeconds = event.whiteSeconds,
        blackSeconds = event.blackSeconds,
    )

    internal companion object {
        fun of(event: TvEvent.Featured): TvState {
            val white = event.players.first { it.color == Side.White }
            val black = event.players.first { it.color == Side.Black }
            return TvState(event.id, event.orientation, white, black, Position.parse(event.fen), null, white.seconds, black.seconds)
        }
    }
}
