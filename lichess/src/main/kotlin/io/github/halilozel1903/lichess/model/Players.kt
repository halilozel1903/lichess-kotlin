package io.github.halilozel1903.lichess.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A speed or a variant that has a rating of its own. [key] is its name in the API. */
@Serializable
public enum class PerfType(public val key: String, public val title: String) {
    @SerialName("ultraBullet")
    UltraBullet("ultraBullet", "UltraBullet"),

    @SerialName("bullet")
    Bullet("bullet", "Bullet"),

    @SerialName("blitz")
    Blitz("blitz", "Blitz"),

    @SerialName("rapid")
    Rapid("rapid", "Rapid"),

    @SerialName("classical")
    Classical("classical", "Classical"),

    @SerialName("correspondence")
    Correspondence("correspondence", "Correspondence"),

    @SerialName("chess960")
    Chess960("chess960", "Chess960"),

    @SerialName("crazyhouse")
    Crazyhouse("crazyhouse", "Crazyhouse"),

    @SerialName("antichess")
    Antichess("antichess", "Antichess"),

    @SerialName("atomic")
    Atomic("atomic", "Atomic"),

    @SerialName("horde")
    Horde("horde", "Horde"),

    @SerialName("kingOfTheHill")
    KingOfTheHill("kingOfTheHill", "King of the Hill"),

    @SerialName("racingKings")
    RacingKings("racingKings", "Racing Kings"),

    @SerialName("threeCheck")
    ThreeCheck("threeCheck", "Three-check"),

    @SerialName("puzzle")
    Puzzle("puzzle", "Puzzles"),
    ;

    internal companion object {
        fun of(key: String): PerfType? = entries.find { it.key == key }
    }
}

/** A user the way games and lists mention them. */
@Serializable
public data class LightUser(
    val id: String,
    val name: String,
    /** A chess title such as `GM`, or `BOT`. */
    val title: String? = null,
    /** The key of the little picture next to the name, such as `nature.fox`. */
    val flair: String? = null,
)

/** The rating of a player in one [PerfType]. */
@Serializable
public data class Perf(
    val games: Int = 0,
    val rating: Int = 0,
    /** How sure the rating is. Lower is surer. */
    @SerialName("rd") val deviation: Int = 0,
    /** The change over the last twelve games. */
    @SerialName("prog") val progress: Int = 0,
    /** Whether the rating still rests on too few games. */
    @SerialName("prov") val isProvisional: Boolean = false,
)

/** How many games a user has played, and how they ended. */
@Serializable
public data class GameCount(val all: Int = 0, val rated: Int = 0, val win: Int = 0, val loss: Int = 0, val draw: Int = 0)

/** What a user tells about themselves. */
@Serializable
public data class Profile(
    /** A country code such as `NO`. */
    val flag: String? = null,
    val location: String? = null,
    val bio: String? = null,
    val realName: String? = null,
    val fideRating: Int? = null,
)

/** The public page of a user. */
@Serializable
public data class User(
    val id: String,
    val username: String,
    val title: String? = null,
    val flair: String? = null,
    /** Milliseconds since 1970. */
    val createdAt: Long? = null,
    /** Milliseconds since 1970. */
    val seenAt: Long? = null,
    val profile: Profile = Profile(),
    val count: GameCount = GameCount(),
    /** Whether the account is closed. */
    @SerialName("disabled") val isClosed: Boolean = false,
    @SerialName("perfs") private val perfs: Map<String, Perf> = emptyMap(),
) {
    /** The ratings, without those that have no games. */
    public val ratings: Map<PerfType, Perf> by lazy {
        PerfType.entries.mapNotNull { type -> perfs[type.key]?.takeIf { it.games > 0 }?.let { type to it } }.toMap()
    }
}

/** A player on a leaderboard. */
public data class TopPlayer(
    val id: String,
    val username: String,
    val title: String?,
    val isOnline: Boolean,
    /** The rating that the leaderboard is about. */
    val rating: Int,
    /** The change over the last twelve games. */
    val progress: Int,
)

/** A [TopPlayer] the way the API sends it. */
@Serializable
internal data class TopUser(
    val id: String,
    val username: String,
    val title: String? = null,
    val online: Boolean = false,
    /** Holds only the rating that the leaderboard is about. */
    val perfs: Map<String, TopPerf> = emptyMap(),
) {
    @Serializable
    data class TopPerf(val rating: Int, val progress: Int = 0)

    fun toPlayer(): TopPlayer {
        val perf = perfs.values.firstOrNull() ?: TopPerf(rating = 0)
        return TopPlayer(id, username, title, online, perf.rating, perf.progress)
    }
}

@Serializable
internal data class Leaderboard(val users: List<TopUser>)

/** What a user is doing now. */
@Serializable
public data class UserStatus(
    val id: String,
    val name: String,
    val title: String? = null,
    val online: Boolean = false,
    val playing: Boolean = false,
    val streaming: Boolean = false,
    /** The game they are playing, or null. */
    val playingId: String? = null,
)

/** A rating on a day. [month] is 1 for January. */
@Serializable
public data class RatingPoint(val year: Int, val month: Int, val day: Int, val rating: Int)

@Serializable
internal data class RatingHistoryEntry(val name: String, val points: List<List<Int>>)
