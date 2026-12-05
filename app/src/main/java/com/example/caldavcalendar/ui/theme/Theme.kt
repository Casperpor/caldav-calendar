package com.example.caldavcalendar.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF1976D2),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E3FD),
    onPrimaryContainer = Color(0xFF0A1E3C),
    secondary = Color(0xFF00897B),
    background = Color(0xFFFDFDFF),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFF2F4F7),
    error = Color(0xFFB3261E),
    outline = Color(0xFF757575)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF0A1E3C),
    primaryContainer = Color(0xFF1B3A5C),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFF7FD8CE),
    background = Color(0xFF121316),
    surface = Color(0xFF1B1D21),
    surfaceVariant = Color(0xFF2A2D33),
    error = Color(0xFFF2B8B5),
    outline = Color(0xFF9E9E9E)
)

@Composable
fun CalDavTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}