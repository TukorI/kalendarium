package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Apple Calendar Dark Mode Palette
val AppleBlack = Color(0xFF000000)
val AppleSurfaceDark = Color(0xFF1C1C1E)
val AppleSurfaceSecondaryDark = Color(0xFF2C2C2E)
val AppleSurfaceTertiaryDark = Color(0xFF3A3A3C)
val AppleSeparatorDark = Color(0xFF38383A)
val AppleLabelPrimaryDark = Color(0xFFFFFFFF)
val AppleLabelSecondaryDark = Color(0xFF8E8E93)
val AppleLabelTertiaryDark = Color(0xFF636366)
val AppleRedDark = Color(0xFFFF453A)

// Apple Calendar Light Mode Palette
val AppleWhite = Color(0xFFFFFFFF)
val AppleGroupedLight = Color(0xFFF2F2F7)
val AppleSurfaceSecondaryLight = Color(0xFFE5E5EA)
val AppleSeparatorLight = Color(0xFFC6C6C8)
val AppleLabelPrimaryLight = Color(0xFF000000)
val AppleLabelSecondaryLight = Color(0xFF8E8E93)
val AppleRedLight = Color(0xFFFF3B30)

// Apple Calendar Tag Colors (iOS System Palette)
enum class CalendarColorOption(
    val id: String,
    val labelDe: String,
    val hex: Long
) {
    RED("red", "Rot", 0xFFFF453A),
    ORANGE("orange", "Orange", 0xFFFF9F0A),
    YELLOW("yellow", "Gelb", 0xFFFFD60A),
    GREEN("green", "Grün", 0xFF30D158),
    MINT("mint", "Mint", 0xFF63E6E2),
    BLUE("blue", "Blau", 0xFF0A84FF),
    INDIGO("indigo", "Indigo", 0xFF5E5CE6),
    PURPLE("purple", "Violett", 0xFFBF5AF2);

    companion object {
        fun fromHex(hex: Long): CalendarColorOption =
            entries.firstOrNull { it.hex == hex } ?: BLUE
    }
}
