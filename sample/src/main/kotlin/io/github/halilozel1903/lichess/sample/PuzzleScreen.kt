package io.github.halilozel1903.lichess.sample

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.halilozel1903.lichess.LichessClient
import io.github.halilozel1903.lichess.board.ChessBoard
import io.github.halilozel1903.lichess.chess.Side
import io.github.halilozel1903.lichess.model.Puzzle
import kotlinx.coroutines.delay

/** The puzzle of the day, and then as many random ones as you like. */
@Composable
fun PuzzleScreen(lichess: LichessClient, wide: Boolean, onShown: () -> Unit) {
    var number by remember { mutableIntStateOf(0) }
    Loading(number, load = { if (number == 0) lichess.dailyPuzzle() else lichess.nextPuzzle() }) { puzzle ->
        LaunchedEffect(puzzle) { onShown() }
        PuzzleBoard(puzzle, if (number == 0) "Puzzle of the day" else "Puzzle ${puzzle.id}", wide, onNext = { number++ })
    }
}

private enum class Verdict { None, Right, Wrong }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PuzzleBoard(puzzle: Puzzle, title: String, wide: Boolean, onNext: () -> Unit) {
    var session by remember(puzzle) { mutableStateOf(puzzle.start()) }
    var verdict by remember(puzzle) { mutableStateOf(Verdict.None) }
    var hinted by remember(puzzle) { mutableStateOf(false) }
    var solving by remember(puzzle) { mutableStateOf(false) }

    LaunchedEffect(session) {
        hinted = false
        if (!session.isYourTurn && !session.isSolved) {
            delay(600)
            session = session.reply()
        }
    }
    LaunchedEffect(solving, session) {
        if (solving) {
            delay(900)
            session.hint?.let { session = session.play(it) ?: session }
        }
    }

    BoardLayout(
        wide,
        board = { size ->
            ChessBoard(
                session.position,
                Modifier.size(size),
                orientation = session.side,
                lastMove = session.lastMove,
                hint = if (hinted) session.hint?.from else null,
                onMove = if (!session.isYourTurn || solving) {
                    null
                } else {
                    { move ->
                        val next = session.play(move)
                        verdict = if (next == null) Verdict.Wrong else Verdict.Right
                        if (next != null) session = next
                    }
                },
            )
        },
        side = { modifier ->
            Column(
                modifier.verticalScroll(rememberScrollState()).padding(horizontal = if (wide) 0.dp else 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, if (wide) Alignment.CenterVertically else Alignment.Top),
            ) {
                Text(title, style = if (wide) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(20.dp)
                            .background(if (session.side == Side.White) Color.White else Color(0xFF2C3335), CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                    )
                    Text(
                        when {
                            session.isSolved && solving -> "That was the solution"
                            session.isSolved -> "Solved"
                            verdict == Verdict.Wrong -> "That's not it. Try something else"
                            verdict == Verdict.Right -> "Right, keep going"
                            else -> "Find the best move for ${session.side.name.lowercase()}"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = if (verdict == Verdict.Wrong && !session.isSolved) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (session.isSolved) {
                        Button(onNext) { Text("Next puzzle") }
                    } else {
                        Button({ hinted = true }, enabled = session.isYourTurn && !solving) { Text("Hint") }
                        OutlinedButton({ solving = true }, enabled = !solving) { Text("Show solution") }
                    }
                }
                Text(
                    "Rated ${puzzle.rating}, played ${"%,d".format(puzzle.plays)} times. From a ${puzzle.game.clock} game between " +
                        puzzle.game.players.joinToString(" and ") { "${it.name} (${it.rating ?: "unrated"})" } + ".",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    puzzle.themes.forEach { theme ->
                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Text(readable(theme), Modifier.padding(10.dp, 6.dp), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        },
    )
}

/** `mateIn2` becomes "Mate in 2". */
private fun readable(theme: String): String =
    theme.replace(Regex("(?<=[a-z])(?=[A-Z0-9])"), " ").lowercase().replaceFirstChar { it.uppercase() }
