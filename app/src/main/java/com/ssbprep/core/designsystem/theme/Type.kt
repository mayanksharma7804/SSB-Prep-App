package com.ssbprep.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ssbprep.R

private fun inter(weight: Int) = Font(
    resId = R.font.inter_variable,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Inter = FontFamily(inter(400), inter(500), inter(600), inter(700), inter(800))

private val Trim = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private fun style(size: Int, line: Int, weight: Int, tracking: Double = 0.0) = TextStyle(
    fontFamily = Inter,
    fontWeight = FontWeight(weight),
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.em,
    lineHeightStyle = Trim,
)

val AppTypography = Typography(
    displayLarge = style(40, 48, 700, -0.02),
    displayMedium = style(34, 42, 700, -0.02),
    displaySmall = style(30, 38, 700, -0.02),
    headlineLarge = style(28, 36, 700, -0.015),
    headlineMedium = style(24, 32, 700, -0.01),
    headlineSmall = style(20, 28, 600, -0.01),
    titleLarge = style(18, 26, 600, -0.005),
    titleMedium = style(16, 24, 600),
    titleSmall = style(14, 20, 600),
    bodyLarge = style(16, 24, 400),
    bodyMedium = style(14, 21, 400),
    bodySmall = style(12, 18, 400),
    labelLarge = style(14, 20, 600),
    labelMedium = style(12, 16, 600, 0.01),
    labelSmall = style(11, 14, 600, 0.04),
)

/** Timers and counters: tabular figures so digits don't jitter while counting down. */
val TimerStyle = TextStyle(
    fontFamily = Inter,
    fontWeight = FontWeight(700),
    fontSize = 44.sp,
    lineHeight = 52.sp,
    fontFeatureSettings = "tnum",
    letterSpacing = (-0.02).em,
)
