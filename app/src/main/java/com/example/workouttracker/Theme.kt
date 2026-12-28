package com.example.workouttracker

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Text on top of any [BodyPart.color], in both themes. */
val Ink = Color(0xFF14171F)

// The body parts carry all the color, so everything else stays neutral.
private val Light = lightColorScheme(
    primary = Ink,
    onPrimary = Color.White,
    background = Color(0xFFF5F6F8),
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Color(0xFFEEF0F4),
    onSurfaceVariant = Color(0xFF626978),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFF1F3F7),
    onPrimary = Ink,
    background = Color(0xFF0E1014),
    onBackground = Color(0xFFF1F3F7),
    surface = Color(0xFF181B21),
    onSurface = Color(0xFFF1F3F7),
    surfaceVariant = Color(0xFF252932),
    onSurfaceVariant = Color(0xFF9BA2B0),
)

@Composable
fun WorkoutTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
