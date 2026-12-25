package io.github.halilozel1903.lichess

import io.github.halilozel1903.lichess.chess.Move
import io.github.halilozel1903.lichess.chess.Position
import io.github.halilozel1903.lichess.chess.Side
import io.github.halilozel1903.lichess.model.PerfType
import io.github.halilozel1903.lichess.model.PuzzleDifficulty
import io.github.halilozel1903.lichess.model.RatingPoint
import io.github.halilozel1903.lichess.model.TvChannel
import io.github.halilozel1903.lichess.model.TvEvent
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LichessClientTest {
    private val requests = mutableListOf<HttpRequestData>()

    private fun client(status: HttpStatusCode = HttpStatusCode.OK, answer: (String) -> String): LichessClient = LichessClient {
        retries = 0
        engine = MockEngine { request ->
            requests += request
            respond(answer(request.url.encodedPath), status)
        }
    }

    @Test
    fun aPuzzleHasItsPositionAndGame() = runTest {
        val puzzle = client { PUZZLE_WITH_FEN }.dailyPuzzle()
        assertEquals("/api/puzzle/daily", requests.single().url.encodedPath)
        assertEquals("lichess-kotlin/1.0.0", requests.single().headers[HttpHeaders.UserAgent])
        assertEquals(1650, puzzle.rating)
        assertEquals(Side.Black, puzzle.position.turn)
        assertEquals(Move.of("g2g4"), puzzle.lastMove)
        assertEquals(listOf("mateIn1", "opening"), puzzle.themes)
        assertEquals("Ada", puzzle.game.players.first().name)
    }

    @Test
    fun aPuzzleWithoutAPositionReplaysItsGame() = runTest {
        val puzzle = client { PUZZLE_WITHOUT_FEN }.puzzle("abcde")
        assertEquals("rnbqkbnr/pppp1ppp/8/4p3/6P1/5P2/PPPPP2P/RNBQKBNR b KQkq g3 0 2", puzzle.position.fen)
        assertEquals(Move.of("g2g4"), puzzle.lastMove)
        val solved = puzzle.start().play(Move.of("d8h4")!!)!!
        assertTrue(solved.isSolved && solved.position.isCheckmate)
    }

    @Test
    fun nextPuzzleSendsOnlyWhatIsAskedFor() = runTest {
        client { PUZZLE_WITH_FEN }.nextPuzzle(angle = "endgame", difficulty = PuzzleDifficulty.Harder, side = Side.White)
        client { PUZZLE_WITH_FEN }.nextPuzzle()
        assertEquals("angle=endgame&difficulty=harder&color=white", requests.first().url.encodedQuery)
        assertEquals("", requests.last().url.encodedQuery)
    }

    @Test
    fun theFeedTellsGamesAndMovesApart() = runTest {
        val events = client { FEED }.tvFeed().toList()
        assertEquals("/api/tv/feed", requests.single().url.encodedPath)
        assertEquals(4, events.size)
        assertEquals("game0001", (events[0] as TvEvent.Featured).id)
        assertEquals(TvEvent.Moved("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b", "e2e4", 179, 180), events[1])
    }

    @Test
    fun watchingKeepsTheWholeStateAndMovesOnToTheNextGame() = runTest {
        val states = client { FEED }.watchTv(TvChannel.Blitz).take(4).toList()
        assertEquals("/api/tv/blitz/feed", requests.first().url.encodedPath)
        assertEquals("Ada", states[1].white.user?.name)
        assertEquals(Move.of("e2e4"), states[1].lastMove)
        assertEquals(179, states[1].whiteSeconds)
        assertEquals("e7e5", states[2].lastMove?.uci)
        assertEquals("game0002", states[3].gameId)
        assertNull(states[3].lastMove)
        assertEquals(Side.Black, states[3].orientation)
    }

    @Test
    fun watchingOpensALostConnectionAgain() = runTest {
        var calls = 0
        val client = LichessClient {
            retries = 0
            engine = MockEngine { if (calls++ == 0) throw IOException("gone") else respond(FEED) }
        }
        assertEquals("game0001", client.watchTv().first().gameId)
        assertEquals(2, calls)
    }

    @Test
    fun whatTheCollectorThrowsIsNotANetworkError() = runTest {
        assertFailsWith<IllegalStateException> { client { FEED }.tvFeed().collect { error("mine") } }
    }

    @Test
    fun channelsThatAreNewToTheLibraryAreLeftOut() = runTest {
        val channels = client {
            """{"best":{"user":{"name":"Ada","id":"ada","title":"GM"},"rating":2900,"gameId":"game0001","color":"black"},
                "somethingNew":{"user":{"name":"Bo","id":"bo"},"rating":1500,"gameId":"game0002","color":"white"}}"""
        }.tvChannels()
        assertEquals(setOf(TvChannel.Best), channels.keys)
        assertEquals("GM", channels.getValue(TvChannel.Best).user.title)
    }

    @Test
    fun aUserHasRatingsForWhatTheyPlay() = runTest {
        val user = client {
            """{"id":"ada","username":"Ada","createdAt":1290415680000,"count":{"all":12,"win":7,"loss":4,"draw":1,"rated":10},
                "perfs":{"blitz":{"games":10,"rating":2100,"rd":45,"prog":12},"horde":{"games":0,"rating":1500,"rd":500,"prog":0,"prov":true},
                "storm":{"runs":4,"score":31}}}"""
        }.user("Ada")
        assertEquals(setOf(PerfType.Blitz), user.ratings.keys)
        assertEquals(12, user.ratings.getValue(PerfType.Blitz).progress)
        assertEquals(7, user.count.win)
    }

    @Test
    fun ratingHistoryCountsMonthsFromOne() = runTest {
        val history = client { """[{"name":"Blitz","points":[[2026,0,31,2100]]},{"name":"King of the Hill","points":[[2026,11,1,1900]]},{"name":"Rapid","points":[]}]""" }
            .ratingHistory("ada")
        assertEquals(listOf(RatingPoint(2026, 1, 31, 2100)), history[PerfType.Blitz])
        assertEquals(listOf(RatingPoint(2026, 12, 1, 1900)), history[PerfType.KingOfTheHill])
        assertEquals(2, history.size)
    }

    @Test
    fun leaderboardsAreFlat() = runTest {
        val player = """{"id":"ada","username":"Ada","title":"GM","perfs":{"bullet":{"rating":3200,"progress":-4}},"online":true}"""
        val list = client { """{"users":[$player]}""" }.leaderboard(PerfType.Bullet, 5)
        assertEquals("/api/player/top/5/bullet", requests.single().url.encodedPath)
        assertEquals(3200 to -4, list.single().rating to list.single().progress)
        assertEquals(list, client { """{"bullet":[$player],"new":[]}""" }.topPlayers()[PerfType.Bullet])
        assertFailsWith<IllegalArgumentException> { client { "" }.leaderboard(PerfType.Puzzle) }
    }

    @Test
    fun aGameCanBeReplayed() = runTest {
        val game = client { GAME }.game("game0001")
        assertEquals("/game/export/game0001", requests.single().url.encodedPath)
        assertEquals("application/json", requests.single().headers[HttpHeaders.Accept])
        assertEquals(listOf("f3", "e5", "g4", "Qh4#"), game.moves)
        assertEquals(5, game.positions().size)
        assertTrue(game.positions().last().isCheckmate)
        assertEquals(Side.Black, game.winner)
        assertEquals(3, game.players.white.aiLevel)
        assertEquals("Barnes Opening: Fool's Mate", game.opening?.name)
    }

    @Test
    fun gamesArriveAsLines() = runTest {
        val games = client { "$GAME\n\n$GAME\n" }.games("ada", count = 2, type = PerfType.Bullet)
        assertEquals(2, games.size)
        assertEquals("max=2&perfType=bullet&opening=true", requests.single().url.encodedQuery)
    }

    @Test
    fun anUnknownPositionHasNoCloudEvaluation() = runTest {
        assertNull(client(HttpStatusCode.NotFound) { "{}" }.cloudEval(Position.Initial))
        val eval = client { """{"fen":"x","knodes":1,"depth":60,"pvs":[{"moves":"e2e4 e7e5","cp":18},{"moves":"d2d4","mate":-3}]}""" }
            .cloudEval(Position.Initial, lines = 2)!!
        assertEquals(18, eval.lines[0].centipawns)
        assertEquals(listOf("e2e4", "e7e5"), eval.lines[0].moves)
        assertEquals(-3, eval.lines[1].mate)
    }

    @Test
    fun failuresHaveATypeOfTheirOwn() = runTest {
        assertFailsWith<LichessException.NotFound> { client(HttpStatusCode.NotFound) { "" }.user("nobody") }
        assertFailsWith<LichessException.RateLimited> { client(HttpStatusCode.TooManyRequests) { "" }.dailyPuzzle() }
        assertFailsWith<LichessException.RateLimited> { client(HttpStatusCode.TooManyRequests) { "" }.tvFeed().toList() }
        assertEquals(500, assertFailsWith<LichessException.Http> { client(HttpStatusCode.InternalServerError) { "" }.dailyPuzzle() }.status)
        assertFailsWith<LichessException.Decoding> { client { "<html>" }.dailyPuzzle() }
        val offline = LichessClient { retries = 0; engine = MockEngine { throw IOException("offline") } }
        assertFailsWith<LichessException.Network> { offline.dailyPuzzle() }
    }

    @Test
    fun requestsWaitForEachOther() = runBlocking {
        val running = AtomicInteger()
        val most = AtomicInteger()
        val client = LichessClient {
            engine = MockEngine {
                most.accumulateAndGet(running.incrementAndGet(), ::maxOf)
                delay(20)
                running.decrementAndGet()
                respond(PUZZLE_WITH_FEN)
            }
        }
        List(5) { async { client.dailyPuzzle() } }.awaitAll()
        assertEquals(1, most.get())
    }

    // Small made-up answers in the format of the API.
    private companion object {
        const val GAME_PLAYERS =
            """"players":[{"name":"Ada","id":"ada","color":"white","rating":1500},{"name":"Bo","id":"bo","color":"black","rating":1510}]"""
        const val PUZZLE_GAME = """{"id":"game0001","perf":{"key":"blitz","name":"Blitz"},"rated":true,"clock":"3+0",$GAME_PLAYERS,"pgn":"f3 e5 g4"}"""
        const val PUZZLE_WITH_FEN = """{"game":$PUZZLE_GAME,"puzzle":{"id":"abcde","rating":1650,"plays":321,"initialPly":2,
            "solution":["d8h4"],"themes":["mateIn1","opening"],"lastMove":"g2g4",
            "fen":"rnbqkbnr/pppp1ppp/8/4p3/6P1/5P2/PPPPP2P/RNBQKBNR b KQkq - 0 2"}}"""
        const val PUZZLE_WITHOUT_FEN = """{"game":$PUZZLE_GAME,"puzzle":{"id":"abcde","rating":1650,"plays":321,"initialPly":2,
            "solution":["d8h4"],"themes":["mateIn1"]}}"""
        const val GAME = """{"id":"game0001","rated":false,"variant":"standard","speed":"bullet","perf":"bullet","createdAt":1,"lastMoveAt":2,"status":"mate","players":{"white":{"aiLevel":3},"black":{"user":{"name":"Bo","id":"bo"},"rating":1510}},"winner":"black","opening":{"eco":"A00","name":"Barnes Opening: Fool's Mate","ply":4},"moves":"f3 e5 g4 Qh4#","clock":{"initial":60,"increment":0,"totalTime":60}}"""

        private fun featured(id: String, orientation: String) =
            """{"t":"featured","d":{"id":"$id","orientation":"$orientation","players":[{"color":"white","user":{"name":"Ada","title":"GM","id":"ada"},"rating":2900,"seconds":180},{"color":"black","user":{"name":"Bo","id":"bo"},"rating":2800,"seconds":180}],"fen":"rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"}}"""

        val FEED = listOf(
            featured("game0001", "white"),
            """{"t":"fen","d":{"fen":"rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b","lm":"e2e4","wc":179,"bc":180}}""",
            "",
            """{"t":"somethingNew","d":{}}""",
            """{"t":"fen","d":{"fen":"rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w","lm":"e7e5","wc":179,"bc":178}}""",
            featured("game0002", "black"),
        ).joinToString("\n", postfix = "\n")
    }
}
