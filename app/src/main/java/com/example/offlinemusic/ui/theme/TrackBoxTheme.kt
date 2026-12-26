package com.example.offlinemusic.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val PremiumBlackGold = darkColorScheme(
    primary = Color(0xFFFFCC00),
    onPrimary = Color(0xFF0B0B0D),
    secondary = Color(0xFFFFB800),
    onSecondary = Color(0xFF0B0B0D),
    background = Color(0xFF0B0B0D),
    onBackground = Color.White,
    surface = Color(0xFF17171B),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF242329),
    onSurfaceVariant = Color(0xFF9A9AA2),
    outline = Color(0x55FFCC00)
)

private val ClassicYellow = darkColorScheme(
    primary = Color(0xFFFFCC00),
    onPrimary = Color(0xFF121212),
    secondary = Color(0xFFFFCC00),
    onSecondary = Color(0xFF121212),
    background = Color(0xFF121212),
    onBackground = Color.White,
    surface = Color(0xFF1E1E1E),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF292929),
    onSurfaceVariant = Color(0xFFBDBDBD),
    outline = Color(0xFF424242)
)

@Composable
fun TrackBoxTheme(classic: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (classic) ClassicYellow else PremiumBlackGold, content = content)
}
