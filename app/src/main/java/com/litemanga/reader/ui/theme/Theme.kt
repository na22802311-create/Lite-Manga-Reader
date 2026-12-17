package com.litemanga.reader.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val Dark = darkColorScheme(
    primary = Color(0xFFB9A7FF), onPrimary = Color(0xFF21005E),
    primaryContainer = Color(0xFF3A2E6E), onPrimaryContainer = Color(0xFFE6DEFF),
    background = Color.Black, onBackground = Color(0xFFE8E6EC),
    surface = Color(0xFF0B0B0D), onSurface = Color(0xFFE8E6EC),
    surfaceVariant = Color(0xFF1B1B20), onSurfaceVariant = Color(0xFFC9C5D0),
    surfaceContainerLow = Color(0xFF0F0F12), surfaceContainer = Color(0xFF131317),
    surfaceContainerHigh = Color(0xFF1B1B20), surfaceContainerHighest = Color(0xFF232329),
    secondaryContainer = Color(0xFF332D4F), onSecondaryContainer = Color(0xFFE6DEFF),
)

private val Light = lightColorScheme(
    primary = Color(0xFF5B4BC4), onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E0FF), onPrimaryContainer = Color(0xFF1B0A66),
    background = Color.White, onBackground = Color(0xFF1B1B1F),
    surface = Color.White, onSurface = Color(0xFF1B1B1F),
    surfaceVariant = Color(0xFFF1EFF6), onSurfaceVariant = Color(0xFF48454E),
    surfaceContainerLow = Color(0xFFF7F5FB), surfaceContainer = Color(0xFFF3F1F8),
    surfaceContainerHigh = Color(0xFFEDEBF3), surfaceContainerHighest = Color(0xFFE7E5EE),
    secondaryContainer = Color(0xFFE6E0FF), onSecondaryContainer = Color(0xFF1B0A66),
)

@Composable
fun LiteTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) Dark else Light,
        shapes = Shapes(
            small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp),
        ),
        content = content,
    )
}
