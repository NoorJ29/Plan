package com.borealis.planner.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.borealis.planner.R
import com.borealis.planner.data.Priority

/**
 * "Quiet ink": a near-black ground, solid surfaces with hairline edges, one green accent,
 * and each list's own colour for its dot. No gradients, no glow.
 */
object Aurora {
    /** The ground. */
    val Night = Color(0xFF0F1012)
    /** Rows and cards. */
    val Deep = Color(0xFF17191D)
    /** Sheets, pressed and selected states. */
    val Panel = Color(0xFF1F2228)
    /** Hairlines and outlines. */
    val Line = Color(0xFF2B2E35)
    /** The one accent: ticks, primary buttons, today's progress. */
    val Borealis = Color(0xFF63D2A1)
    val Glacier = Color(0xFF6BB8E8)
    val Ion = Color(0xFFA79BF0)
    /** Warning: overdue, couldn't finish. */
    val Ember = Color(0xFFE9B45C)
    /** Danger: delete, high priority. */
    val Flare = Color(0xFFF07A6A)
    /** Text. */
    val Frost = Color(0xFFECEDEF)
    /** Secondary text (8:1 on the ground). */
    val Mist = Color(0xFFA3A8B1)
    /** Tertiary text and disabled (5:1 on the ground). */
    val Haze = Color(0xFF7F858F)

    val spectrum = listOf(Borealis, Borealis, Borealis)
}

fun priorityColor(p: Priority): Color = when (p) {
    Priority.HIGH -> Aurora.Flare
    Priority.MEDIUM -> Aurora.Ember
    Priority.LOW -> Aurora.Haze
    Priority.NONE -> Color.Transparent
}

/** The app's only typeface. */
val Onest = FontFamily(
    Font(R.font.onest_regular, FontWeight.Normal),
    Font(R.font.onest_medium, FontWeight.Medium),
    Font(R.font.onest_semibold, FontWeight.SemiBold),
)

/** Older names for the same family, kept so every screen uses one typeface. */
val Unbounded = Onest
val Mono = Onest

private val type = Typography(
    displayLarge = TextStyle(fontFamily = Onest, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.6).sp),
    displayMedium = TextStyle(fontFamily = Onest, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.4).sp),
    headlineMedium = TextStyle(fontFamily = Onest, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.2).sp),
    headlineSmall = TextStyle(fontFamily = Onest, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    titleLarge = TextStyle(fontFamily = Onest, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = Onest, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Onest, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Onest, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = Onest, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Onest, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = Onest, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = Onest, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = Onest, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
)

/** Times and counts: tabular figures so columns line up. */
val Readout = TextStyle(fontFamily = Onest, fontWeight = FontWeight.Medium, fontSize = 12.sp, fontFeatureSettings = "tnum")

private val scheme = darkColorScheme(
    primary = Aurora.Borealis,
    onPrimary = Aurora.Night,
    primaryContainer = Color(0xFF1C3B2F),
    onPrimaryContainer = Aurora.Frost,
    secondary = Aurora.Glacier,
    onSecondary = Aurora.Night,
    secondaryContainer = Aurora.Panel,
    onSecondaryContainer = Aurora.Frost,
    tertiary = Aurora.Ion,
    onTertiary = Aurora.Night,
    background = Aurora.Night,
    onBackground = Aurora.Frost,
    surface = Aurora.Deep,
    onSurface = Aurora.Frost,
    surfaceVariant = Aurora.Panel,
    onSurfaceVariant = Aurora.Mist,
    surfaceContainerLowest = Aurora.Night,
    surfaceContainerLow = Color(0xFF131518),
    surfaceContainer = Aurora.Deep,
    surfaceContainerHigh = Aurora.Panel,
    surfaceContainerHighest = Color(0xFF262930),
    outline = Color(0xFF3A3E46),
    outlineVariant = Aurora.Line,
    error = Aurora.Flare,
    onError = Aurora.Night,
    scrim = Color(0xCC000000),
)

@Composable
fun BorealisTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}
