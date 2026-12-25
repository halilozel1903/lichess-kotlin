package io.github.halilozel1903.lichess.sample

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Colors = darkColorScheme(
    primary = Color(0xFFF2C14E),
    onPrimary = Color(0xFF2B2107),
    secondary = Color(0xFFA9D3CB),
    secondaryContainer = Color(0xFF2B4744),
    onSecondaryContainer = Color(0xFFE2F1EE),
    background = Color(0xFF111B1C),
    onBackground = Color(0xFFE6ECEA),
    surface = Color(0xFF111B1C),
    onSurface = Color(0xFFE6ECEA),
    onSurfaceVariant = Color(0xFF9FB2AE),
    surfaceContainer = Color(0xFF1A2829),
    surfaceContainerHigh = Color(0xFF223334),
    surfaceContainerHighest = Color(0xFF2B4041),
    outline = Color(0xFF5B706D),
    outlineVariant = Color(0xFF2F4344),
    error = Color(0xFFFF9A8F),
)

/** Rises and falls of a rating. */
val Up = Color(0xFF7FD1A3)
val Down = Color(0xFFFF9A8F)

@Composable
fun BoardRoomTheme(content: @Composable () -> Unit) = MaterialTheme(Colors, content = content)
