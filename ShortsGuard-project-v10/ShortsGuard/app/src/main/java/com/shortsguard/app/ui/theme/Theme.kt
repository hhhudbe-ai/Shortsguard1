package com.shortsguard.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Semantic colours used for the three phases of the day.
val Mint = Color(0xFF5CE1B3)
val Amber = Color(0xFFFFB547)
val Coral = Color(0xFFFF6B6B)

private val DarkColors = darkColorScheme(
    primary = Mint,
    onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF12382F),
    onPrimaryContainer = Color(0xFFB8F5DF),
    secondary = Amber,
    tertiary = Coral,
    background = Color(0xFF0E1116),
    onBackground = Color(0xFFE8ECF1),
    surface = Color(0xFF0E1116),
    onSurface = Color(0xFFE8ECF1),
    surfaceVariant = Color(0xFF1E242D),
    onSurfaceVariant = Color(0xFF9AA4B2),
    surfaceContainer = Color(0xFF161B22),
    surfaceContainerHigh = Color(0xFF1E242D),
    outline = Color(0xFF2A313B),
    outlineVariant = Color(0xFF2A313B),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF00876A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCFF5E8),
    onPrimaryContainer = Color(0xFF00382A),
    secondary = Color(0xFFB36B00),
    tertiary = Color(0xFFD64545),
    background = Color(0xFFF4F6F8),
    onBackground = Color(0xFF11151A),
    surface = Color(0xFFF4F6F8),
    onSurface = Color(0xFF11151A),
    surfaceVariant = Color(0xFFE6EBF0),
    onSurfaceVariant = Color(0xFF5B6574),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFEDF1F5),
    outline = Color(0xFFD6DCE3),
    outlineVariant = Color(0xFFD6DCE3),
)

@Composable
fun ShortsGuardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
