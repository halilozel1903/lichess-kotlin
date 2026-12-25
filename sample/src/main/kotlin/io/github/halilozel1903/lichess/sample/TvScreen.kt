package io.github.halilozel1903.lichess.sample

import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.halilozel1903.lichess.LichessClient
import io.github.halilozel1903.lichess.LichessException
import io.github.halilozel1903.lichess.board.ChessBoard
import io.github.halilozel1903.lichess.chess.Position
import io.github.halilozel1903.lichess.chess.Side
import io.github.halilozel1903.lichess.model.LightUser
import io.github.halilozel1903.lichess.model.TvChannel
import io.github.halilozel1903.lichess.model.TvGame
import io.github.halilozel1903.lichess.model.TvPlayer
import io.github.halilozel1903.lichess.model.TvState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch

/** The best game of a channel, move by move. */
@Composable
fun TvScreen(lichess: LichessClient, wide: Boolean, onShown: () -> Unit) {
    var channel by rememberSaveable { mutableStateOf(TvChannel.Best) }
    val state by produceState<TvState?>(null, channel) {
        value = null
        lichess.watchTv(channel).catch { if (it !is LichessException) throw it }.collect { value = it }
    }
    // Who plays on the other channels, looked up again every half minute.
    val games by produceState(emptyMap<TvChannel, TvGame>()) {
        while (true) {
            try {
                value = lichess.tvChannels()
            } catch (e: LichessException) {
                // The list keeps what it had.
                Log.w("BoardRoom", "The channels did not load", e)
            }
            delay(30_000)
        }
    }
    val ready = state?.lastMove != null && games.isNotEmpty()
    LaunchedEffect(ready) { if (ready) onShown() }

    BoardLayout(
        wide,
        around = 128.dp,
        board = { size ->
            Column(Modifier.width(size)) {
                val bottom = state?.orientation ?: Side.White
                PlayerBar(state, bottom.opposite)
                ChessBoard(state?.position ?: EmptyBoard, orientation = bottom, lastMove = state?.lastMove)
                PlayerBar(state, bottom)
            }
        },
        side = { modifier ->
            LazyColumn(modifier, contentPadding = PaddingValues(if (wide) 0.dp else 8.dp, 16.dp, if (wide) 16.dp else 8.dp, 16.dp)) {
                if (wide) item { Text("Lichess TV", Modifier.padding(12.dp), style = MaterialTheme.typography.displaySmall) }
                items(TvChannel.entries) { ChannelRow(it, games[it], channel == it, onClick = { channel = it }) }
            }
        },
    )
}

private val EmptyBoard = Position.parse("8/8/8/8/8/8/8/8 w - - 0 1")

@Composable
private fun ChannelRow(channel: TvChannel, game: TvGame?, selected: Boolean, onClick: () -> Unit) {
    Surface(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp, 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(channel.title, Modifier.weight(0.8f), fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (game != null) {
                UserName(game.user, Modifier.weight(1f))
                Text("${game.rating}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PlayerBar(state: TvState?, side: Side) {
    val player: TvPlayer? = if (side == Side.White) state?.white else state?.black
    val toMove = state != null && state.position.turn == side
    Row(
        Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            player?.user?.let { UserName(it, Modifier.weight(1f, fill = false), large = true) }
            Text("${player?.rating ?: ""}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (state != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (toMove) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    clock(runningSeconds(state, side)),
                    Modifier.padding(12.dp, 6.dp),
                    style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                )
            }
        }
    }
}

/** The clock of the side to move runs on between two moves. */
@Composable
private fun runningSeconds(state: TvState, side: Side): Int {
    val left = if (side == Side.White) state.whiteSeconds else state.blackSeconds
    var spent by remember(state) { mutableIntStateOf(0) }
    LaunchedEffect(state) {
        while (state.position.turn == side && state.lastMove != null) {
            delay(1_000)
            spent++
        }
    }
    return (left - spent).coerceAtLeast(0)
}

private fun clock(seconds: Int): String =
    if (seconds >= 3_600) "%d:%02d:%02d".format(seconds / 3_600, seconds / 60 % 60, seconds % 60) else "%d:%02d".format(seconds / 60, seconds % 60)

/** A name with the chess title in front, like GM. */
@Composable
fun UserName(user: LightUser, modifier: Modifier = Modifier, large: Boolean = false) {
    val style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        user.title?.let { Text(it, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = style) }
        Text(user.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = style)
    }
}
