package com.bloombrew.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.bloombrew.core.ProfileSource

val Espresso = Color(0xFF2B1A12)
val Crema = Color(0xFFF2C9A0)
val LabYellow = Color(0xFFF2C200)

private val light = lightColorScheme(
    primary = Color(0xFF7A4A2A), onPrimary = Color.White,
    secondary = Color(0xFF5E6B3A), background = Color(0xFFFBF6F1), surface = Color(0xFFFBF6F1),
    surfaceVariant = Color(0xFFF1E6DC), onSurfaceVariant = Color(0xFF4E3B30),
)
private val dark = darkColorScheme(
    primary = Crema, onPrimary = Espresso,
    secondary = Color(0xFFB9C48F), background = Color(0xFF1A110C), surface = Color(0xFF1A110C),
    surfaceVariant = Color(0xFF33241B), onSurfaceVariant = Color(0xFFE8D6C8),
)

@Composable
fun BloomTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light, content = content)
}

/** Badge colours: green = Fellow's own, purple = Claude, grey = Bloom's starter. */
fun sourceColor(s: ProfileSource): Color = when (s) {
    ProfileSource.FELLOW -> Color(0xFF2E7D32)
    ProfileSource.CLAUDE -> Color(0xFF6A3FB5)
    ProfileSource.STARTER -> Color(0xFF757575)
}
