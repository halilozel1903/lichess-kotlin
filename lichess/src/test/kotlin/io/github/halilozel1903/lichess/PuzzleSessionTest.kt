package io.github.halilozel1903.lichess

import io.github.halilozel1903.lichess.chess.Move
import io.github.halilozel1903.lichess.chess.Position
import io.github.halilozel1903.lichess.chess.Side
import io.github.halilozel1903.lichess.model.Puzzle
import io.github.halilozel1903.lichess.model.PuzzleGame
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PuzzleSessionTest {
    private fun puzzle(fen: String, vararg solution: String) = Puzzle(
        "abcde", 1500, 1, emptyList(), Position.parse(fen), null, solution.map { Move.of(it)!! }, PuzzleGame("game0001", true, "", emptyList()),
    )

    private fun move(uci: String) = Move.of(uci)!!

    @Test
    fun theOtherSideAnswersInBetween() {
        val start = puzzle("6k1/5ppp/8/8/8/8/r4PPP/1R2R1K1 w - - 0 1", "b1b8", "a2a8", "b8a8").start()
        assertEquals(Side.White, start.side)
        assertEquals(move("b1b8"), start.hint)
        assertNull(start.play(move("b1b7")), "legal, but not the solution")
        assertNull(start.play(move("b1c8")), "not legal")

        val found = assertNotNull(start.play(move("b1b8")))
        assertFalse(found.isSolved)
        assertFalse(found.isYourTurn)
        assertNull(found.hint)

        val answered = found.reply()
        assertEquals(move("a2a8"), answered.lastMove)
        assertTrue(answered.isYourTurn)
        assertTrue(assertNotNull(answered.play(move("b8a8"))).isSolved)
    }

    @Test
    fun anyMateIsRight() {
        val start = puzzle("6k1/5ppp/8/8/8/8/5PPP/RR4K1 w - - 0 1", "a1a8").start()
        assertTrue(assertNotNull(start.play(move("b1b8"))).isSolved)
    }

    @Test
    fun castlingMayBeWrittenEitherWay() {
        val start = puzzle("4k3/8/8/8/8/8/8/4K2R w K - 0 1", "e1g1").start()
        assertNotNull(start.play(move("e1h1")))
    }

    @Test
    fun replyDoesNothingOnYourTurn() {
        val start = puzzle("6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1", "a1a8").start()
        assertEquals(start.position, start.reply().position)
    }
}
