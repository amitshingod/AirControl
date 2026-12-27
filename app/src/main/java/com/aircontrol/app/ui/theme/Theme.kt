package com.aircontrol.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object AirColors {
    val Bg = Color(0xFF070A11)
    val SurfaceDark = Color(0xFF0E1420)
    val Card = Color(0xFF141C2B)
    val CardElevated = Color(0xFF1B2538)
    val Border = Color(0xFF23314A)
    val BorderSoft = Color(0xFF1D283D)

    val Accent = Color(0xFF7FA6FF)
    val AccentDeep = Color(0xFF4F7CFF)
    val Cyan = Color(0xFF46DCFF)
    val Mint = Color(0xFF39E09B)
    val Amber = Color(0xFFFFB547)
    val Rose = Color(0xFFFF6B81)

    val TextPrimary = Color(0xFFF2F6FC)
    val TextSecondary = Color(0xFFC2CEE0)
    val TextMuted = Color(0xFF8C9BB5)
}

private val AirDarkScheme = darkColorScheme(
    primary = AirColors.Accent,
    onPrimary = Color(0xFF061024),
    primaryContainer = Color(0xFF1D2E55),
    onPrimaryContainer = AirColors.TextPrimary,
    secondary = AirColors.Cyan,
    onSecondary = Color(0xFF041A24),
    secondaryContainer = Color(0xFF143140),
    onSecondaryContainer = AirColors.Cyan,
    tertiary = AirColors.Mint,
    background = AirColors.Bg,
    onBackground = AirColors.TextPrimary,
    surface = AirColors.Card,
    onSurface = AirColors.TextPrimary,
    surfaceVariant = AirColors.CardElevated,
    onSurfaceVariant = AirColors.TextMuted,
    outline = AirColors.Border,
    error = AirColors.Rose
)

private val AirTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
        color = AirColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        color = AirColors.TextPrimary
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        color = AirColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 19.sp,
        color = AirColors.TextSecondary
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = AirColors.TextMuted
    ),
    labelSmall = TextStyle(
        fontSize = 10.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        color = AirColors.TextMuted
    )
)

@Composable
fun AirControlTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AirDarkScheme,
        typography = AirTypography,
        content = content
    )
}
