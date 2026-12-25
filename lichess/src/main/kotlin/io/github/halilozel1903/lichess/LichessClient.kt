package io.github.halilozel1903.lichess

import io.github.halilozel1903.lichess.chess.Position
import io.github.halilozel1903.lichess.chess.Side
import io.github.halilozel1903.lichess.model.CloudEval
import io.github.halilozel1903.lichess.model.Game
import io.github.halilozel1903.lichess.model.Leaderboard
import io.github.halilozel1903.lichess.model.PerfType
import io.github.halilozel1903.lichess.model.Puzzle
import io.github.halilozel1903.lichess.model.PuzzleAndGame
import io.github.halilozel1903.lichess.model.PuzzleDifficulty
import io.github.halilozel1903.lichess.model.RatingHistoryEntry
import io.github.halilozel1903.lichess.model.RatingPoint
import io.github.halilozel1903.lichess.model.TopPlayer
import io.github.halilozel1903.lichess.model.TopUser
import io.github.halilozel1903.lichess.model.TvChannel
import io.github.halilozel1903.lichess.model.TvEvent
import io.github.halilozel1903.lichess.model.TvGame
import io.github.halilozel1903.lichess.model.TvState
import io.github.halilozel1903.lichess.model.User
import io.github.halilozel1903.lichess.model.UserStatus
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.appendPathSegments
import io.ktor.http.takeFrom
import io.ktor.utils.io.readLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * A client for the open parts of the [Lichess API](https://lichess.org/api). No key is needed.
 *
 * ```kotlin
 * val lichess = LichessClient { userAgent = "My Chess App (https://example.com)" }
 *
 * val puzzle = lichess.dailyPuzzle()
 * lichess.watchTv().collect { state -> println(state.position) }
 * ```
 *
 * Lichess asks apps to send one request at a time, so requests wait for each other here. Streams run next to them.
 * Every function can be called from the main thread and throws a [LichessException] when it fails.
 */
public class LichessClient(configure: LichessConfig.() -> Unit = {}) : AutoCloseable {
    private val config = LichessConfig().apply(configure)
    private val requests = Mutex()
    private val http: HttpClient = run {
        val setup: HttpClientConfig<*>.() -> Unit = {
            expectSuccess = false
            install(HttpTimeout) { requestTimeoutMillis = config.requestTimeoutMillis }
            install(HttpRequestRetry) {
                retryOnServerErrors(config.retries)
                retryOnException(config.retries)
                exponentialDelay()
            }
        }
        config.engine?.let { HttpClient(it, setup) } ?: HttpClient(CIO, setup)
    }

    /** The puzzle of the day. */
    public suspend fun dailyPuzzle(): Puzzle = puzzleFrom("api/puzzle/daily")

    /** The puzzle with this id, such as `hXNHy`. */
    public suspend fun puzzle(id: String): Puzzle = puzzleFrom("api/puzzle/$id")

    /**
     * A random puzzle. To get many of them, download the [puzzle database](https://database.lichess.org/#puzzles)
     * instead; Lichess asks not to collect them here.
     *
     * @param angle a theme such as `endgame` or `mateIn2`, or an opening such as `Sicilian_Defense`.
     */
    public suspend fun nextPuzzle(angle: String? = null, difficulty: PuzzleDifficulty? = null, side: Side? = null): Puzzle =
        puzzleFrom("api/puzzle/next", "angle" to angle, "difficulty" to difficulty?.key, "color" to side?.name?.lowercase())

    /** The game on every TV channel. */
    public suspend fun tvChannels(): Map<TvChannel, TvGame> {
        val games = get("api/tv/channels", MapSerializer(String.serializer(), TvGame.serializer()))
        return TvChannel.entries.mapNotNull { channel -> games[channel.key]?.let { channel to it } }.toMap()
    }

    /**
     * Follows a TV channel: the players, the position, the last move and both clocks, after every move. When the game
     * ends, the next one follows by itself. A lost connection is opened again, so the flow only ends when you stop
     * collecting it, or when Lichess refuses the request.
     */
    public fun watchTv(channel: TvChannel = TvChannel.Best): Flow<TvState> = flow {
        var failures = 0
        while (true) {
            try {
                var state: TvState? = null
                tvFeed(channel).collect { event ->
                    failures = 0
                    state = when (event) {
                        is TvEvent.Featured -> TvState.of(event)
                        is TvEvent.Moved -> state?.after(event)
                    }
                    state?.let { emit(it) }
                }
            } catch (_: LichessException.RateLimited) {
                delay(1.minutes)
            } catch (_: LichessException.Network) {
                failures++
            }
            delay((1 shl failures.coerceAtMost(5)).seconds)
        }
    }

    /** The raw events of a TV channel. The flow ends when Lichess closes the connection. See [watchTv]. */
    public fun tvFeed(channel: TvChannel = TvChannel.Best): Flow<TvEvent> {
        val path = if (channel == TvChannel.Best) "api/tv/feed" else "api/tv/${channel.key}/feed"
        return lines(path) { line ->
            val message = json.parseToJsonElement(line) as JsonObject
            val data = message.getValue("d")
            when (message["t"]?.jsonPrimitive?.content) {
                "featured" -> json.decodeFromJsonElement(TvEvent.Featured.serializer(), data)
                "fen" -> json.decodeFromJsonElement(TvEvent.Moved.serializer(), data)
                else -> null
            }
        }
    }

    /** The public page of a user, or a [LichessException.NotFound]. */
    public suspend fun user(username: String): User = get("api/user/$username", User.serializer())

    /** Whether users are online, playing or streaming. For up to 100 users, and cheap enough to ask every few seconds. */
    public suspend fun status(usernames: List<String>): List<UserStatus> {
        require(usernames.size <= 100) { "Lichess answers for up to 100 users, not ${usernames.size}" }
        if (usernames.isEmpty()) return emptyList()
        return get(
            "api/users/status",
            ListSerializer(UserStatus.serializer()),
            "ids" to usernames.joinToString(","),
            "withGameIds" to "true",
        )
    }

    /**
     * How the ratings of a user went, with at most one point a day. Without a token, Lichess only answers for users whose
     * history it has at hand, and the map is empty for the others.
     */
    public suspend fun ratingHistory(username: String): Map<PerfType, List<RatingPoint>> =
        get("api/user/$username/rating-history", ListSerializer(RatingHistoryEntry.serializer()))
            .filter { it.points.isNotEmpty() }
            .mapNotNull { entry ->
                // "King of the Hill" on some answers, "kingOfTheHill" on others.
                val type = PerfType.entries.find { it.key == entry.name || it.title.equals(entry.name, ignoreCase = true) }
                // The API counts months from zero.
                type?.let { it to entry.points.map { (year, month, day, rating) -> RatingPoint(year, month + 1, day, rating) } }
            }
            .toMap()

    /** The ten best players of every speed and variant. */
    public suspend fun topPlayers(): Map<PerfType, List<TopPlayer>> =
        get("api/player", MapSerializer(String.serializer(), ListSerializer(TopUser.serializer())))
            .mapNotNull { (key, players) -> PerfType.of(key)?.let { type -> type to players.map { it.toPlayer() } } }
            .toMap()

    /** The best [count] players, up to 100. There is no list for correspondence and puzzles. */
    public suspend fun leaderboard(type: PerfType, count: Int = 100): List<TopPlayer> {
        require(count in 1..100) { "count is 1 to 100, was $count" }
        require(type != PerfType.Correspondence && type != PerfType.Puzzle) { "Lichess has no leaderboard for ${type.title}" }
        return get("api/player/top/$count/${type.key}", Leaderboard.serializer(), accept = "application/vnd.lichess.v3+json")
            .users.map { it.toPlayer() }
    }

    /** One game. */
    public suspend fun game(id: String): Game = get("game/export/$id", Game.serializer(), "opening" to "true")

    /** The latest games of a user, the newest first. Lichess sends about 20 games a second. */
    public suspend fun games(username: String, count: Int = 10, type: PerfType? = null): List<Game> = requests.withLock {
        lines("api/games/user/$username", "max" to "$count", "perfType" to type?.key, "opening" to "true") {
            json.decodeFromString(Game.serializer(), it)
        }.toList()
    }

    /** What the engines of Lichess think of [position], or null when they haven't looked at it. Common openings are there. */
    public suspend fun cloudEval(position: Position, lines: Int = 1): CloudEval? = try {
        get("api/cloud-eval", CloudEval.serializer(), "fen" to position.fen, "multiPv" to "$lines")
    } catch (_: LichessException.NotFound) {
        null
    }

    /** Closes the connections. */
    override fun close() {
        http.close()
    }

    private suspend fun puzzleFrom(path: String, vararg query: Pair<String, String?>): Puzzle =
        request(path, query, "application/json") { json.decodeFromString(PuzzleAndGame.serializer(), it).toPuzzle() }

    private suspend fun <T> get(
        path: String,
        serializer: DeserializationStrategy<T>,
        vararg query: Pair<String, String?>,
        accept: String = "application/json",
    ): T = request(path, query, accept) { json.decodeFromString(serializer, it) }

    private suspend fun <T> request(path: String, query: Array<out Pair<String, String?>>, accept: String, read: (String) -> T): T =
        withContext(Dispatchers.Default) {
            requests.withLock {
                val url = "${config.baseUrl}/$path"
                val body = orNetwork(url) {
                    http.prepareGet { build(path, query, accept) }.execute { response ->
                        response.bodyAsText().also { check(url, response, it) }
                    }
                }
                orDecoding(url) { read(body) }
            }
        }

    /** The lines of a stream. Lichess sends an empty one every few seconds to keep the connection open. */
    private fun <T : Any> lines(path: String, vararg query: Pair<String, String?>, read: (String) -> T?): Flow<T> = flow {
        val url = "${config.baseUrl}/$path"
        val request = http.prepareGet {
            build(path, query, "application/x-ndjson")
            // Some engines ask for a compressed answer by themselves, and then lines wait until a block is full.
            header(HttpHeaders.AcceptEncoding, "identity")
            timeout {
                requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                socketTimeoutMillis = 60_000
            }
        }
        var emitting = false
        try {
            request.execute { response ->
                if (response.status.value !in 200..299) check(url, response, response.bodyAsText())
                val channel = response.bodyAsChannel()
                while (true) {
                    val line = channel.readLine() ?: break
                    val item = if (line.isBlank()) null else orDecoding(url) { read(line) }
                    emitting = true
                    if (item != null) emit(item)
                    emitting = false
                }
            }
        } catch (e: Exception) {
            // What the collector throws passes through as it is.
            if (emitting || e is CancellationException || e is LichessException) throw e
            throw LichessException.Network(url, e)
        }
    }.flowOn(Dispatchers.Default)

    private fun HttpRequestBuilder.build(path: String, query: Array<out Pair<String, String?>>, accept: String) {
        url.takeFrom(config.baseUrl)
        url.appendPathSegments(path.split('/'))
        query.forEach { (name, value) -> if (value != null) url.parameters.append(name, value) }
        header(HttpHeaders.UserAgent, config.userAgent)
        header(HttpHeaders.Accept, accept)
        config.token?.let { header(HttpHeaders.Authorization, "Bearer $it") }
    }

    private fun check(url: String, response: HttpResponse, body: String) {
        when (val status = response.status.value) {
            in 200..299 -> Unit
            404 -> throw LichessException.NotFound(url)
            429 -> throw LichessException.RateLimited(url)
            else -> throw LichessException.Http(url, status, body)
        }
    }

    private inline fun <T> orNetwork(url: String, block: () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: LichessException) {
        throw e
    } catch (e: Exception) {
        throw LichessException.Network(url, e)
    }

    private inline fun <T> orDecoding(url: String, block: () -> T): T = try {
        block()
    } catch (e: IllegalArgumentException) {
        // SerializationException is one too.
        throw LichessException.Decoding(url, e)
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
