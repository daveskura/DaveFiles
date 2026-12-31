package io.github.daveskura.davefiles.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Neutral greys with a blue accent, close to Windows 11's File Explorer.
private val DarkColorScheme = darkColorScheme(
    primary = Blue80,
    onPrimary = Color(0xFF00344A),
    secondaryContainer = Color(0xFF1F4257),
    onSecondaryContainer = Color(0xFFE3F4FF),
    background = Color(0xFF191919),
    surface = Color(0xFF191919),
    onSurface = Color(0xFFF3F3F3),
    surfaceVariant = Color(0xFF383838),
    onSurfaceVariant = Color(0xFFC0C0C0),
    surfaceContainerLow = Color(0xFF202020),
    surfaceContainer = Color(0xFF262626),
    surfaceContainerHigh = Color(0xFF2C2C2C),
    surfaceContainerHighest = Color(0xFF353535),
    outlineVariant = Color(0xFF3A3A3A),
)

private val LightColorScheme = lightColorScheme(
    primary = Blue40,
    onPrimary = Color.White,
    secondaryContainer = Color(0xFFCCE4F7),
    onSecondaryContainer = Color(0xFF002B52),
    background = Color.White,
    surface = Color.White,
    onSurface = Color(0xFF1B1B1B),
    surfaceVariant = Color(0xFFE8E8E8),
    onSurfaceVariant = Color(0xFF5C5C5C),
    surfaceContainerLow = Color(0xFFF7F7F7),
    surfaceContainer = Color(0xFFF3F3F3),
    surfaceContainerHigh = Color(0xFFF0F0F0),
    surfaceContainerHighest = Color(0xFFE6E6E6),
    outlineVariant = Color(0xFFE0E0E0),
)

@Composable
fun DaveFilesTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography,
        content = content
    )
}
