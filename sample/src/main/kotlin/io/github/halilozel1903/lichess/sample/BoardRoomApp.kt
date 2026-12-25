package io.github.halilozel1903.lichess.sample

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.halilozel1903.lichess.LichessClient
import io.github.halilozel1903.lichess.LichessException

enum class Tab(val title: String, val icon: ImageVector) {
    Puzzle("Puzzle", Icons.Puzzle),
    Tv("TV", Icons.Tv),
    Players("Players", Icons.Players),
}

/** @param onShown called when the content of a tab has arrived, for scripts/screenshots.sh. */
@Composable
fun BoardRoomApp(lichess: LichessClient, start: Tab = Tab.Puzzle, onShown: (Tab) -> Unit = {}) {
    var tab by rememberSaveable { mutableStateOf(start) }
    BoardRoomTheme {
        Surface(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.safeDrawingPadding()) {
                val wide = maxWidth >= 840.dp && maxWidth > maxHeight
                val content = @Composable {
                    when (tab) {
                        Tab.Puzzle -> PuzzleScreen(lichess, wide, onShown = { onShown(Tab.Puzzle) })
                        Tab.Tv -> TvScreen(lichess, wide, onShown = { onShown(Tab.Tv) })
                        Tab.Players -> PlayersScreen(lichess, wide, onShown = { onShown(Tab.Players) })
                    }
                }
                if (wide) {
                    Row {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            Spacer(Modifier.weight(1f))
                            Tab.entries.forEach {
                                NavigationRailItem(tab == it, { tab = it }, { Icon(it.icon, null) }, label = { Text(it.title) })
                            }
                            Spacer(Modifier.weight(1f))
                        }
                        Box(Modifier.weight(1f)) { content() }
                    }
                } else {
                    Column {
                        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            Tab.entries.forEach {
                                NavigationBarItem(tab == it, { tab = it }, { Icon(it.icon, null) }, label = { Text(it.title) })
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Loads something, and shows a spinner or what went wrong in the meantime. */
@Composable
fun <T : Any> Loading(key: Any?, load: suspend () -> T, content: @Composable (T) -> Unit) {
    var attempt by remember(key) { mutableIntStateOf(0) }
    var value by remember(key) { mutableStateOf<T?>(null) }
    var error by remember(key) { mutableStateOf<LichessException?>(null) }
    LaunchedEffect(key, attempt) {
        error = null
        try {
            value = load()
        } catch (e: LichessException) {
            error = e
        }
    }
    val loaded = value
    val failed = error
    when {
        loaded != null -> content(loaded)
        failed != null -> Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                when (failed) {
                    is LichessException.RateLimited -> "Lichess asks to wait a minute"
                    is LichessException.Network -> "No connection to Lichess"
                    else -> "Lichess did not answer as expected"
                },
                textAlign = TextAlign.Center,
            )
            Button({ attempt++ }) { Text("Try again") }
        }
        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    }
}

/**
 * A board with something next to it on a wide screen, or below it on a narrow one.
 *
 * @param around the height that [board] needs besides the board itself, for the players.
 */
@Composable
fun BoardLayout(wide: Boolean, around: Dp = 0.dp, board: @Composable (size: Dp) -> Unit, side: @Composable (Modifier) -> Unit) {
    if (wide) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(1.45f), contentAlignment = Alignment.Center) {
                board(minOf(maxWidth, maxHeight - around))
            }
            Spacer(Modifier.size(32.dp))
            side(Modifier.weight(1f).fillMaxSize())
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.fillMaxWidth()) { board(maxWidth) }
            side(Modifier.weight(1f).fillMaxWidth())
        }
    }
}
