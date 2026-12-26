package com.example.offlinemusic.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val WinterColors = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF07152F),
    secondary = Color(0xFF2196F3),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFF07152F),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF14294A),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF1B3A61),
    onSurfaceVariant = Color(0xFFB7C8DF),
    outline = Color(0xFF41658B)
)

private val ClassicColors = darkColorScheme(
    primary = Color(0xFFFFCC00),
    onPrimary = Color(0xFF121212),
    secondary = Color(0xFFFFCC00),
    onSecondary = Color(0xFF121212),
    background = Color(0xFF121212),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF1E1E1E),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF292929),
    onSurfaceVariant = Color(0xFFBDBDBD),
    outline = Color(0xFF424242)
)

@Composable
fun TrackBoxTheme(classic: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (classic) ClassicColors else WinterColors,
        content = content
    )
}
