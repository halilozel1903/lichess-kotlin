package io.github.halilozel1903.lichess

import io.github.halilozel1903.lichess.model.PerfType
import io.github.halilozel1903.lichess.model.TvChannel
import io.github.halilozel1903.lichess.model.TvEvent
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.Before
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** Asks lichess.org itself, to notice when its answers change. Only runs with `LIVE_API=1`. */
class LiveApiTest {
    private val lichess = LichessClient { userAgent = "lichess-kotlin tests" }

    @Before
    fun onlyWhenAsked() = assumeTrue("LIVE_API is not set", System.getenv("LIVE_API") == "1")

    @Test
    fun puzzleOfTheDay() = live {
        val puzzle = lichess.dailyPuzzle()
        assertTrue(puzzle.solution.isNotEmpty())
        assertTrue(puzzle.solution.first() in puzzle.position.legalMoves(), "${puzzle.solution.first()} in ${puzzle.position.fen}")
    }

    @Test
    fun gamesOnEveryChannel() = live {
        val games = lichess.tvChannels()
        assertNotNull(games[TvChannel.Best])
        assertTrue(games.size > 10, "only ${games.keys}")
    }

    @Test
    fun movesOnTv() = live {
        assertTrue(lichess.tvFeed().first() is TvEvent.Featured)
        assertNotNull(lichess.watchTv().first { it.lastMove != null }.lastMove)
    }

    /** Engines read streams in their own ways. This one is common on Android. */
    @Test
    fun movesOnTvWithOkHttp() = live {
        val lichess = LichessClient {
            userAgent = "lichess-kotlin tests"
            engine = OkHttp.create()
        }
        val watching = async { lichess.watchTv().first { it.lastMove != null } }
        assertTrue(lichess.tvChannels().isNotEmpty())
        assertNotNull(watching.await().lastMove)
    }

    @Test
    fun playersAndTheirGames() = live {
        val best = lichess.leaderboard(PerfType.Blitz, 5)
        assertEquals(5, best.size)
        val player = lichess.user(best.first().username)
        assertTrue(PerfType.Blitz in player.ratings)
        val games = lichess.games(player.username, 3)
        assertEquals(3, games.size)
        assertTrue(lichess.topPlayers().size > 5)
        assertEquals(1, lichess.status(listOf(player.username)).size)
    }

    private fun live(block: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(60.seconds) { block() } }
}
