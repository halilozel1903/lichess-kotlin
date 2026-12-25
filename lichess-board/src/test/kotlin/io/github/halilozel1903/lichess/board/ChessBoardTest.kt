package io.github.halilozel1903.lichess.board

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import io.github.halilozel1903.lichess.chess.Move
import io.github.halilozel1903.lichess.chess.Position
import io.github.halilozel1903.lichess.chess.Side
import io.github.halilozel1903.lichess.chess.Square
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChessBoardTest {
    @get:Rule
    val compose = createComposeRule()

    private var position by mutableStateOf(Position.Initial)
    private val moves = mutableListOf<String>()

    private fun show(start: Position = Position.Initial, orientation: Side = Side.White) {
        position = start
        compose.setContent {
            ChessBoard(position, Modifier.size(320.dp).testTag("board"), orientation, onMove = {
                moves += it.uci
                position = position.play(it)
            })
        }
    }

    /** The middle of a square with white at the bottom. */
    private fun androidx.compose.ui.test.TouchInjectionScope.at(name: String): Offset {
        val square = Square.of(name)!!
        val side = width / 8f
        return Offset((square.file + 0.5f) * side, (7.5f - square.rank) * side)
    }

    private fun tap(square: String) = compose.onNodeWithTag("board").performTouchInput { click(at(square)) }

    @Test
    fun tapAPieceAndASquare() {
        show()
        tap("e2")
        tap("e5")
        tap("e2")
        tap("e4")
        compose.runOnIdle { assertEquals(listOf("e2e4"), moves) }
    }

    @Test
    fun aSecondPieceTakesOverTheSelection() {
        show()
        tap("e2")
        tap("g1")
        tap("f3")
        compose.runOnIdle { assertEquals(listOf("g1f3"), moves) }
    }

    @Test
    fun dragAndDrop() {
        show()
        compose.onNodeWithTag("board").performTouchInput { swipe(at("b1"), at("c3")) }
        compose.runOnIdle { assertEquals(listOf("b1c3"), moves) }
        compose.onNodeWithTag("board").performTouchInput { swipe(at("b8"), at("b5")) }
        compose.runOnIdle { assertEquals(listOf("b1c3"), moves) }
    }

    @Test
    fun capturingAPieceOfTheOtherSide() {
        show(Position.parse("4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1"))
        tap("e4")
        tap("d5")
        compose.runOnIdle { assertEquals(listOf("e4d5"), moves) }
    }

    @Test
    fun aPawnAsksWhatToBecome() {
        show(Position.parse("8/P3k3/8/8/8/8/8/4K3 w - - 0 1"))
        tap("a7")
        tap("a8")
        compose.runOnIdle { assertEquals(emptyList(), moves) }
        compose.onNodeWithContentDescription("White knight").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("a7a8n"), moves) }
    }

    @Test
    fun blackAtTheBottom() {
        show(Position.Initial.play("e2e4"), Side.Black)
        // From black's side, d8 is where e1 is for white.
        tap("d2")
        tap("d4")
        compose.runOnIdle { assertEquals(listOf("e7e5"), moves) }
    }

    @Test
    fun squaresCanBeReadAndUsedWithoutTouch() {
        show()
        compose.onNodeWithContentDescription("White knight, g1").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithContentDescription("f3").performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { assertEquals(listOf("g1f3"), moves) }
        compose.onNodeWithContentDescription("White knight, f3").assertIsDisplayed()
    }

    @Test
    fun aBoardWithoutOnMoveIsOnlyToLookAt() {
        compose.setContent { ChessBoard(Position.Initial, Modifier.size(320.dp)) }
        compose.onNode(hasClickAction()).assertDoesNotExist()
    }

    @Test
    fun piecesGlideFromWhereTheyWere() {
        fun slides(fen: String, move: String): Map<String, String> {
            val old = Position.parse(fen)
            return slidesBetween(old, old.play(Move.of(move)!!)).entries.associate { "${it.key}" to "${it.value}" }
        }
        assertEquals(mapOf("e4" to "e2"), slides(Position.Initial.fen, "e2e4"))
        assertEquals(mapOf("g1" to "e1", "f1" to "h1"), slides("4k3/8/8/8/8/8/8/4K2R w K - 0 1", "e1g1"))
        assertEquals(mapOf("d5" to "e4"), slides("4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1", "e4d5"))
    }
}
