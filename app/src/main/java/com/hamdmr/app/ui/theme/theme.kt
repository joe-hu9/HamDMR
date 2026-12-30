package com.hamdmr.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Ink = Color(0xFF090E14)
val InkDeep = Color(0xFF060A0F)
val Panel = Color(0xFF111A24)
val PanelHigh = Color(0xFF182430)
val PanelHighest = Color(0xFF1F2E3C)
val Stroke = Color(0xFF243545)
val Amber = Color(0xFFFFB454)
val AmberDeep = Color(0xFFD98A2B)
val Teal = Color(0xFF45D6C4)
val TealDeep = Color(0xFF1E9E91)
val SignalGreen = Color(0xFF5BE38A)
val PttRed = Color(0xFFFF5D52)
val PttRedDeep = Color(0xFFB92E28)
val TextPrimary = Color(0xFFF2F6FA)
val TextSecondary = Color(0xFF93A7BA)
val TextMuted = Color(0xFF607486)
val Danger = Color(0xFFFF6B61)

private val HamDmrColors = darkColorScheme(
    primary = Amber,
    onPrimary = Color(0xFF241500),
    primaryContainer = Color(0xFF4A3212),
    onPrimaryContainer = Color(0xFFFFDDB0),
    secondary = Teal,
    onSecondary = Color(0xFF00201C),
    secondaryContainer = Color(0xFF113B37),
    onSecondaryContainer = Color(0xFFB6F4EB),
    tertiary = SignalGreen,
    background = Ink,
    onBackground = TextPrimary,
    surface = Panel,
    onSurface = TextPrimary,
    surfaceVariant = PanelHigh,
    onSurfaceVariant = TextSecondary,
    outline = Stroke,
    outlineVariant = Color(0xFF1B2B3A),
    error = Danger,
    onError = Color(0xFF2B0705),
    scrim = Color(0xCC000000)
)

val HamDmrTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        letterSpacing = 0.2.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.5.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 0.8.sp
    )
)

@Composable
fun HamDmrTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HamDmrColors,
        typography = HamDmrTypography,
        content = content
    )
}
