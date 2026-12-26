package com.example.offlinemusic.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val TrackBoxDarkColors = darkColorScheme(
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
fun TrackBoxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TrackBoxDarkColors,
        content = content
    )
}
