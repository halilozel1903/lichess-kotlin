package io.github.halilozel1903.lichess.sample

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.halilozel1903.lichess.LichessClient
import io.github.halilozel1903.lichess.chess.Side
import io.github.halilozel1903.lichess.model.Game
import io.github.halilozel1903.lichess.model.LightUser
import io.github.halilozel1903.lichess.model.PerfType
import io.github.halilozel1903.lichess.model.TopPlayer
import io.github.halilozel1903.lichess.model.User

/** The leaderboards, and the page of a player next to them. */
@Composable
fun PlayersScreen(lichess: LichessClient, wide: Boolean, onShown: () -> Unit) {
    var type by rememberSaveable { mutableStateOf(PerfType.Blitz) }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    Loading(Unit, load = lichess::topPlayers) { top ->
        val players = top[type].orEmpty()
        val shown = opened ?: players.firstOrNull()?.id.takeIf { wide }
        LaunchedEffect(top) { if (!wide) onShown() }
        BackHandler(enabled = !wide && opened != null) { opened = null }
        Row(Modifier.fillMaxSize()) {
            if (wide || shown == null) {
                Column(if (wide) Modifier.width(440.dp) else Modifier.fillMaxWidth()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        top.keys.forEach { FilterChip(type == it, { type = it; opened = null }, { Text(it.title) }) }
                    }
                    LazyColumn(contentPadding = PaddingValues(8.dp)) {
                        itemsIndexed(players, key = { _, player -> player.id }) { index, player ->
                            PlayerRow(index + 1, player, selected = wide && player.id == shown, onClick = { opened = player.id })
                        }
                    }
                }
            }
            if (shown != null) {
                Loading(shown, load = { lichess.user(shown) to lichess.games(shown, count = 6) }) { (user, games) ->
                    LaunchedEffect(user) { if (wide) onShown() }
                    PlayerPage(user, games, onBack = if (wide) null else ({ opened = null }))
                }
            }
        }
    }
}

@Composable
private fun PlayerRow(place: Int, player: TopPlayer, selected: Boolean, onClick: () -> Unit) {
    Surface(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp, 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("$place", Modifier.width(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            UserName(LightUser(player.id, player.username, player.title), Modifier.weight(1f), large = true)
            Progress(player.progress)
            Text("${player.rating}", Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun Progress(points: Int) {
    if (points != 0) Text(if (points > 0) "+$points" else "$points", color = if (points > 0) Up else Down)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerPage(user: User, games: List<Game>, onBack: (() -> Unit)?) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(if (onBack == null) 24.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconButton(onBack) { Icon(Icons.Back, "Back") }
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    user.title?.let { Text(it, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary) }
                    Text(user.username, style = MaterialTheme.typography.displaySmall, maxLines = 1)
                }
                Text(
                    "${"%,d".format(user.count.all)} games: ${"%,d".format(user.count.win)} won, ${"%,d".format(user.count.draw)} drawn, " +
                        "${"%,d".format(user.count.loss)} lost",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            user.ratings.entries.sortedByDescending { it.value.games }.take(6).forEach { (type, perf) ->
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.width(150.dp).padding(16.dp)) {
                        Text(type.title, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${perf.rating}", style = MaterialTheme.typography.headlineSmall)
                            Progress(perf.progress)
                        }
                    }
                }
            }
        }
        if (games.isNotEmpty()) {
            Text("Latest games", style = MaterialTheme.typography.titleLarge)
            Column {
                games.forEachIndexed { index, game ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    GameRow(game, user.id)
                }
            }
        }
    }
}

@Composable
private fun GameRow(game: Game, userId: String) {
    val side = if (game.players.white.user?.id == userId) Side.White else Side.Black
    val opponent = if (side == Side.White) game.players.black else game.players.white
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            UserName(opponent.user ?: LightUser("", opponent.aiLevel?.let { "Computer, level $it" } ?: "Anonymous"), large = true)
            Text(
                game.opening?.name ?: game.variant.replaceFirstChar { it.uppercase() },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
            )
        }
        Text(
            when (game.winner) {
                side -> "Won"
                null -> if (game.status == "started") "Playing" else "Drawn"
                else -> "Lost"
            },
            color = when (game.winner) {
                side -> Up
                null -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> Down
            },
            fontWeight = FontWeight.SemiBold,
        )
    }
}
