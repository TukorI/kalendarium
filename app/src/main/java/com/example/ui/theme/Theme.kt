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
        separator = KalenderSeparatorDark,
        tertiaryText = KalenderLabelTertiaryDark,
        elevatedCard = KalenderSurfaceDark,
        secondaryCard = KalenderSurfaceSecondaryDark,
        accentRed = KalenderRedDark,
        bottomBarBackground = Color(0xFF161618),
        isDark = true
    )
}

private val KalenderDarkColorScheme = darkColorScheme(
    primary = KalenderRedDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A1614),
    onPrimaryContainer = KalenderRedDark,
    secondary = Color(0xFF0A84FF),
    onSecondary = Color.White,
    background = KalenderBlack,
    onBackground = KalenderLabelPrimaryDark,
    surface = KalenderBlack,
    onSurface = KalenderLabelPrimaryDark,
    surfaceVariant = KalenderSurfaceDark,
    onSurfaceVariant = KalenderLabelSecondaryDark,
    surfaceContainer = KalenderSurfaceDark,
    surfaceContainerHigh = KalenderSurfaceSecondaryDark,
    surfaceContainerHighest = KalenderSurfaceTertiaryDark,
    outline = KalenderSeparatorDark,
    outlineVariant = KalenderSeparatorDark,
    error = KalenderRedDark,
    onError = Color.White
)

private val KalenderLightColorScheme = lightColorScheme(
    primary = KalenderRedLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE5E5),
    onPrimaryContainer = KalenderRedLight,
    secondary = Color(0xFF007AFF),
    onSecondary = Color.White,
    background = KalenderWhite,
    onBackground = KalenderLabelPrimaryLight,
    surface = KalenderWhite,
    onSurface = KalenderLabelPrimaryLight,
    surfaceVariant = KalenderGroupedLight,
    onSurfaceVariant = KalenderLabelSecondaryLight,
    surfaceContainer = KalenderGroupedLight,
    surfaceContainerHigh = KalenderSurfaceSecondaryLight,
    surfaceContainerHighest = Color(0xFFD1D1D6),
    outline = KalenderSeparatorLight,
    outlineVariant = KalenderSeparatorLight,
    error = KalenderRedLight,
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
    val colorScheme = if (darkTheme) KalenderDarkColorScheme else KalenderLightColorScheme
    val extendedColors = if (darkTheme) {
        KalenderExtendedColors(
            separator = KalenderSeparatorDark,
            tertiaryText = KalenderLabelTertiaryDark,
            elevatedCard = KalenderSurfaceDark,
            secondaryCard = KalenderSurfaceSecondaryDark,
            accentRed = KalenderRedDark,
            bottomBarBackground = Color(0xFF141416),
            isDark = true
        )
    } else {
        KalenderExtendedColors(
            separator = KalenderSeparatorLight,
            tertiaryText = Color(0xFFAEAEB2),
            elevatedCard = KalenderGroupedLight,
            secondaryCard = KalenderSurfaceSecondaryLight,
            accentRed = KalenderRedLight,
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
