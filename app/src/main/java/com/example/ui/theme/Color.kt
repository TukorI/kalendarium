package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Dark Mode Palette
val KalenderBlack = Color(0xFF000000)
val KalenderSurfaceDark = Color(0xFF1C1C1E)
val KalenderSurfaceSecondaryDark = Color(0xFF2C2C2E)
val KalenderSurfaceTertiaryDark = Color(0xFF3A3A3C)
val KalenderSeparatorDark = Color(0xFF38383A)
val KalenderLabelPrimaryDark = Color(0xFFFFFFFF)
val KalenderLabelSecondaryDark = Color(0xFF8E8E93)
val KalenderLabelTertiaryDark = Color(0xFF636366)
val KalenderRedDark = Color(0xFFFF453A)

// Light Mode Palette
val KalenderWhite = Color(0xFFFFFFFF)
val KalenderGroupedLight = Color(0xFFF2F2F7)
val KalenderSurfaceSecondaryLight = Color(0xFFE5E5EA)
val KalenderSeparatorLight = Color(0xFFC6C6C8)
val KalenderLabelPrimaryLight = Color(0xFF000000)
val KalenderLabelSecondaryLight = Color(0xFF8E8E93)
val KalenderRedLight = Color(0xFFFF3B30)

// Calendar Tag Palette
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
