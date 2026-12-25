package io.github.halilozel1903.lichess.chess

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PositionTest {
    /** Counts every line of legal moves of a length. The expected numbers are the well-known ones for these positions. */
    private fun perft(position: Position, depth: Int): Int =
        if (depth == 0) 1 else position.legalMoves().sumOf { perft(position.play(it), depth - 1) }

    private fun assertPerft(fen: String, vararg counts: Int) {
        val position = Position.parse(fen)
        counts.forEachIndexed { index, count -> assertEquals(count, perft(position, index + 1), "$fen at depth ${index + 1}") }
    }

    @Test
    fun legalMovesFromTheStart() = assertPerft(Position.Initial.fen, 20, 400, 8_902)

    @Test
    fun legalMovesWithCastlingAndPins() =
        assertPerft("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1", 48, 2_039, 97_862)

    @Test
    fun legalMovesWithEnPassant() = assertPerft("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1", 14, 191, 2_812, 43_238)

    @Test
    fun legalMovesWithPromotions() {
        assertPerft("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1", 6, 264, 9_467)
        assertPerft("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8", 44, 1_486, 62_379)
    }

    @Test
    fun legalMovesInChess960() = assertPerft("bqnb1rkr/pp3ppp/3ppn2/2p5/5P2/P2P4/NPP1P1PP/BQ1BNRKR w HFhf - 2 9", 21, 528, 12_189)

    @Test
    fun fenSurvivesARoundTrip() {
        listOf(
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
            "r3k2r/8/8/3pP3/8/8/8/R3K2R w Kq d6 4 31",
            "5rk1/6p1/4b2p/1p1p4/p2P1R2/2P1p1P1/P1B1RrK1/8 w - - 1 1",
        ).forEach { assertEquals(it, Position.parse(it).fen) }
    }

    @Test
    fun aBrokenFenIsRefused() {
        listOf("", "8/8/8", "rnbqkbnr/pppppppp/9/8/8/8/PPPPPPPP/RNBQKBNR w - - 0 1", "xnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w - - 0 1")
            .forEach { assertFailsWith<IllegalArgumentException>(it) { Position.parse(it) } }
    }

    @Test
    fun crazyhousePocketsAreIgnored() {
        val position = Position.parse("r1bqkb1r/ppp2ppp/2n5/8/8/8/PPP2PPP/RNBQ~KB1R[Nnpp] w KQkq - 0 7")
        assertEquals(Piece(Side.White, Role.Queen), position[Square.of("d1")!!])
    }

    @Test
    fun castlingCanBeWrittenBothWays() {
        val position = Position.parse("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        val short = "r3k2r/8/8/8/8/8/8/R4RK1 b kq - 1 1"
        assertEquals(short, position.play("e1g1").fen)
        assertEquals(short, position.play("e1h1").fen)
        assertEquals("r3k2r/8/8/8/8/8/8/2KR3R b kq - 1 1", position.play("e1a1").fen)
        assertTrue(position.isLegal(Move.of("e1h1")!!))
        assertEquals("O-O-O", position.san(Move.of("e1c1")!!))
        assertEquals(Move.of("e1g1"), position.findSan("O-O"))
    }

    @Test
    fun aPawnTakenInPassingLeavesTheBoard() {
        val position = Position.Initial.play("e2e4").play("a7a6").play("e4e5").play("d7d5")
        assertEquals(Square.of("d6"), position.enPassant)
        assertEquals("exd6", position.san(Move.of("e5d6")!!))
        assertNull(position.play("e5d6")[Square.of("d5")!!])
    }

    @Test
    fun checkmateAndStalemate() {
        val mated = listOf("f3", "e5", "g4", "Qh4#").fold(Position.Initial) { position, san -> position.play(position.findSan(san)!!) }
        assertTrue(mated.isCheckmate)
        assertEquals(Square.of("e1"), mated.checkedKing)
        val stalemate = Position.parse("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        assertTrue(stalemate.isStalemate)
        assertFalse(stalemate.isCheckmate)
    }

    @Test
    fun sanNamesThePieceWhenTwoCanGoThere() {
        val knights = Position.parse("4k3/8/8/8/8/5N2/8/1N2K3 w - - 0 1")
        assertEquals("Nbd2", knights.san(Move.of("b1d2")!!))
        assertNull(knights.findSan("Nd2"))
        val rooks = Position.parse("4k3/R7/8/8/8/8/8/R3K3 w - - 0 1")
        assertEquals("R1a4", rooks.san(Move.of("a1a4")!!))
        assertEquals("bxa8=N", Position.parse("r3k3/1P6/8/8/8/8/8/4K3 w - - 0 1").san(Move.of("b7a8n")!!))
    }

    @Test
    fun movesInUci() {
        assertEquals("a7a8q", Move(Square.of("a7")!!, Square.of("a8")!!, Role.Queen).uci)
        assertNull(Move.of("e2"))
        assertNull(Move.of("e2e9"))
        assertNull(Move.of("a7a8x"))
        assertFailsWith<IllegalArgumentException> { Position.Initial.play("e7e5") }
    }
}
