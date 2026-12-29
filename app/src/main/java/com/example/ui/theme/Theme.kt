package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class KalenderExtendedColors(
    val separator: Color,
    val tertiaryText: Color,
    val elevatedCard: Color,
    val secondaryCard: Color,
    val accentRed: Color,
    val bottomBarBackground: Color,
    val isDark: Boolean
)

val LocalKalenderColors = staticCompositionLocalOf {
    KalenderExtendedColors(
        separator = AppleSeparatorDark,
        tertiaryText = AppleLabelTertiaryDark,
        elevatedCard = AppleSurfaceDark,
        secondaryCard = AppleSurfaceSecondaryDark,
        accentRed = AppleRedDark,
        bottomBarBackground = Color(0xFF161618),
        isDark = true
    )
}

private val AppleDarkColorScheme = darkColorScheme(
    primary = AppleRedDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A1614),
    onPrimaryContainer = AppleRedDark,
    secondary = Color(0xFF0A84FF),
    onSecondary = Color.White,
    background = AppleBlack,
    onBackground = AppleLabelPrimaryDark,
    surface = AppleBlack,
    onSurface = AppleLabelPrimaryDark,
    surfaceVariant = AppleSurfaceDark,
    onSurfaceVariant = AppleLabelSecondaryDark,
    surfaceContainer = AppleSurfaceDark,
    surfaceContainerHigh = AppleSurfaceSecondaryDark,
    surfaceContainerHighest = AppleSurfaceTertiaryDark,
    outline = AppleSeparatorDark,
    outlineVariant = AppleSeparatorDark,
    error = AppleRedDark,
    onError = Color.White
)

private val AppleLightColorScheme = lightColorScheme(
    primary = AppleRedLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE5E5),
    onPrimaryContainer = AppleRedLight,
    secondary = Color(0xFF007AFF),
    onSecondary = Color.White,
    background = AppleWhite,
    onBackground = AppleLabelPrimaryLight,
    surface = AppleWhite,
    onSurface = AppleLabelPrimaryLight,
    surfaceVariant = AppleGroupedLight,
    onSurfaceVariant = AppleLabelSecondaryLight,
    surfaceContainer = AppleGroupedLight,
    surfaceContainerHigh = AppleSurfaceSecondaryLight,
    surfaceContainerHighest = Color(0xFFD1D1D6),
    outline = AppleSeparatorLight,
    outlineVariant = AppleSeparatorLight,
    error = AppleRedLight,
    onError = Color.White
)

private val KalenderShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun KalenderTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) AppleDarkColorScheme else AppleLightColorScheme
    val extendedColors = if (darkTheme) {
        KalenderExtendedColors(
            separator = AppleSeparatorDark,
            tertiaryText = AppleLabelTertiaryDark,
            elevatedCard = AppleSurfaceDark,
            secondaryCard = AppleSurfaceSecondaryDark,
            accentRed = AppleRedDark,
            bottomBarBackground = Color(0xFF141416),
            isDark = true
        )
    } else {
        KalenderExtendedColors(
            separator = AppleSeparatorLight,
            tertiaryText = Color(0xFFAEAEB2),
            elevatedCard = AppleGroupedLight,
            secondaryCard = AppleSurfaceSecondaryLight,
            accentRed = AppleRedLight,
            bottomBarBackground = Color(0xFFF9F9FB),
            isDark = false
        )
    }

    CompositionLocalProvider(LocalKalenderColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = KalenderTypography,
            shapes = KalenderShapes,
            content = content
        )
    }
}
