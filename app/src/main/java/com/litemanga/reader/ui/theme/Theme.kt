package com.litemanga.reader.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Premium AMOLED dark + lavender. Palette: background 080808, surface 15141A, card 1D1B23,
// primary BCA7FF, secondary 9575E8, active 352B50, text F5F3FA / AAA6B2, divider 302E35.
// Colors marked "derived" are not in the palette; they are small lifts so menus and dialogs stay above cards.
private val Dark = darkColorScheme(
    primary = Color(0xFFBCA7FF), onPrimary = Color(0xFF1E1240),
    primaryContainer = Color(0xFF352B50), onPrimaryContainer = Color(0xFFF5F3FA),
    secondary = Color(0xFF9575E8), onSecondary = Color(0xFF140A33),
    secondaryContainer = Color(0xFF352B50), onSecondaryContainer = Color(0xFFF5F3FA),
    background = Color(0xFF080808), onBackground = Color(0xFFF5F3FA),
    surface = Color(0xFF15141A), onSurface = Color(0xFFF5F3FA),
    surfaceVariant = Color(0xFF1D1B23), onSurfaceVariant = Color(0xFFAAA6B2),
    surfaceContainerLowest = Color(0xFF080808),
    surfaceContainerLow = Color(0xFF15141A), surfaceContainer = Color(0xFF1D1B23),
    surfaceContainerHigh = Color(0xFF24222B), // derived
    surfaceContainerHighest = Color(0xFF2B2933), // derived
    outline = Color(0xFF55515E), // derived: borders of unselected chips and outlined buttons
    outlineVariant = Color(0xFF302E35),
    scrim = Color.Black,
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

private val base = Typography()
private val LiteTypography = Typography(
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.Medium, lineHeight = 18.sp),
    labelSmall = base.labelSmall.copy(fontWeight = FontWeight.Medium),
)

@Composable
fun LiteTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) Dark else Light,
        typography = LiteTypography,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(24.dp),
            extraLarge = RoundedCornerShape(28.dp),
        ),
        content = content,
    )
}
