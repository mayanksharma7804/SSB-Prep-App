package com.ssbprep.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Brand palette — "Clean modern minimal": neutral surfaces, one bold accent (Command Blue).
object Palette {
    val Blue600 = Color(0xFF2563EB)
    val Blue700 = Color(0xFF1D4ED8)
    val Blue400 = Color(0xFF60A5FA)
    val Blue50 = Color(0xFFEFF4FF)
    val Blue950 = Color(0xFF0F1B3D)

    val Gray25 = Color(0xFFFCFCFD)
    val Gray50 = Color(0xFFF7F8FA)
    val Gray100 = Color(0xFFF1F3F6)
    val Gray200 = Color(0xFFE5E7EB)
    val Gray300 = Color(0xFFD1D5DB)
    val Gray400 = Color(0xFF9CA3AF)
    val Gray500 = Color(0xFF6B7280)
    val Gray700 = Color(0xFF374151)
    val Gray900 = Color(0xFF111827)

    val Night0 = Color(0xFF0B0F17)
    val Night1 = Color(0xFF141A24)
    val Night2 = Color(0xFF1C2431)
    val Night3 = Color(0xFF263042)
    val NightText = Color(0xFFE6EAF2)
    val NightMuted = Color(0xFF98A2B3)
    /** Switch/checkbox/text-field borders in dark theme: ≥3:1 against Night1/Night3 (Night3 alone vanished). */
    val NightOutline = Color(0xFF6B7588)

    val Green600 = Color(0xFF16A34A)
    val Green400 = Color(0xFF4ADE80)
    val Amber600 = Color(0xFFD97706)
    val Amber400 = Color(0xFFFBBF24)
    val Red600 = Color(0xFFDC2626)
    val Red400 = Color(0xFFF87171)
}

val LightColors: ColorScheme = lightColorScheme(
    primary = Palette.Blue600,
    onPrimary = Color.White,
    primaryContainer = Palette.Blue50,
    onPrimaryContainer = Palette.Blue700,
    secondary = Palette.Gray700,
    onSecondary = Color.White,
    // Selected chips / segmented buttons use secondaryContainer: keep them clearly blue-tinted.
    secondaryContainer = Palette.Blue50,
    onSecondaryContainer = Palette.Blue700,
    tertiary = Palette.Green600,
    background = Palette.Gray50,
    onBackground = Palette.Gray900,
    surface = Color.White,
    onSurface = Palette.Gray900,
    surfaceVariant = Palette.Gray100,
    onSurfaceVariant = Palette.Gray500,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Palette.Gray25,
    surfaceContainer = Palette.Gray50,
    surfaceContainerHigh = Palette.Gray100,
    surfaceContainerHighest = Palette.Gray200,
    outline = Palette.Gray300,
    outlineVariant = Palette.Gray200,
    error = Palette.Red600,
    onError = Color.White,
    inverseSurface = Palette.Gray900,
    inverseOnSurface = Color.White,
)

val DarkColors: ColorScheme = darkColorScheme(
    primary = Palette.Blue400,
    onPrimary = Palette.Blue950,
    primaryContainer = Color(0xFF1A2B55),
    onPrimaryContainer = Color(0xFFBFD4FF),
    secondary = Palette.NightMuted,
    onSecondary = Palette.Night0,
    secondaryContainer = Color(0xFF1A2B55),
    onSecondaryContainer = Color(0xFFBFD4FF),
    tertiary = Palette.Green400,
    background = Palette.Night0,
    onBackground = Palette.NightText,
    surface = Palette.Night1,
    onSurface = Palette.NightText,
    surfaceVariant = Palette.Night2,
    onSurfaceVariant = Palette.NightMuted,
    surfaceContainerLowest = Palette.Night0,
    surfaceContainerLow = Palette.Night1,
    surfaceContainer = Palette.Night1,
    surfaceContainerHigh = Palette.Night2,
    surfaceContainerHighest = Palette.Night3,
    outline = Palette.NightOutline,
    outlineVariant = Palette.Night2,
    error = Palette.Red400,
    onError = Palette.Night0,
    inverseSurface = Palette.NightText,
    inverseOnSurface = Palette.Night0,
)

/** A category colour: strong tone for icons/text + soft container for badges/backgrounds. */
@Immutable
data class Accent(val color: Color, val container: Color)

/**
 * Category palette — gives each part of the app its own identity so screens don't feel monotone.
 * TAT violet · WAT teal · SRT orange · SDT pink · services green · streak amber ·
 * Army red · Navy blue · Air Force sky.
 */
@Immutable
data class Accents(
    val blue: Accent,
    val violet: Accent,
    val teal: Accent,
    val orange: Accent,
    val pink: Accent,
    val green: Accent,
    val amber: Accent,
    val army: Accent,
    val navy: Accent,
    val sky: Accent,
)

/** Semantic colours Material 3 doesn't model directly. */
@Immutable
data class ExtendedColors(
    val success: Color,
    val warning: Color,
    val danger: Color,
    val successContainer: Color,
    val warningContainer: Color,
    val accents: Accents,
    /** Gradient stops for hero cards (countdown, full dossier). */
    val heroStart: Color,
    val heroEnd: Color,
    val dossierStart: Color,
    val dossierEnd: Color,
)

val LightExtended = ExtendedColors(
    success = Palette.Green600,
    warning = Palette.Amber600,
    danger = Palette.Red600,
    successContainer = Color(0xFFE8F7EE),
    warningContainer = Color(0xFFFEF3E2),
    accents = Accents(
        blue = Accent(Palette.Blue600, Palette.Blue50),
        violet = Accent(Color(0xFF7C3AED), Color(0xFFF3EEFF)),
        teal = Accent(Color(0xFF0D9488), Color(0xFFE6F6F4)),
        orange = Accent(Color(0xFFEA580C), Color(0xFFFFF0E6)),
        pink = Accent(Color(0xFFDB2777), Color(0xFFFDEBF3)),
        green = Accent(Palette.Green600, Color(0xFFE8F7EE)),
        amber = Accent(Color(0xFFD97706), Color(0xFFFEF3E2)),
        army = Accent(Color(0xFFB3202A), Color(0xFFFCEBEC)),
        navy = Accent(Color(0xFF0B2A5B), Color(0xFFE8EDF6)),
        sky = Accent(Color(0xFF2F80D1), Color(0xFFE7F1FB)),
    ),
    heroStart = Color(0xFF2563EB),
    heroEnd = Color(0xFF6D28D9),
    dossierStart = Color(0xFF0B2A5B),
    dossierEnd = Color(0xFF2F80D1),
)

val DarkExtended = ExtendedColors(
    success = Palette.Green400,
    warning = Palette.Amber400,
    danger = Palette.Red400,
    successContainer = Color(0xFF12291C),
    warningContainer = Color(0xFF2E2210),
    accents = Accents(
        blue = Accent(Palette.Blue400, Color(0xFF1A2B55)),
        violet = Accent(Color(0xFFA78BFA), Color(0xFF2A1F45)),
        teal = Accent(Color(0xFF2DD4BF), Color(0xFF0F2E2B)),
        orange = Accent(Color(0xFFFB923C), Color(0xFF33200F)),
        pink = Accent(Color(0xFFF472B6), Color(0xFF36172A)),
        green = Accent(Palette.Green400, Color(0xFF12291C)),
        amber = Accent(Palette.Amber400, Color(0xFF2E2210)),
        army = Accent(Color(0xFFF87171), Color(0xFF3A1517)),
        navy = Accent(Color(0xFF93B4E8), Color(0xFF15233D)),
        sky = Accent(Color(0xFF7DD3FC), Color(0xFF0E2A3D)),
    ),
    heroStart = Color(0xFF1E40AF),
    heroEnd = Color(0xFF5B21B6),
    dossierStart = Color(0xFF0B2A5B),
    dossierEnd = Color(0xFF1D6FBF),
)

val LocalExtendedColors = staticCompositionLocalOf { LightExtended }
