package com.hamdmr.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 应用主题调色板。
 * DEFAULT=蓝琥珀（深色）、WARM_WHITE=暖白（浅色）、NEW_YEAR_2027=2027新年羊年（红金）。
 */
data class HamDmrPalette(
    val ink: Color,
    val inkDeep: Color,
    val panel: Color,
    val panelHigh: Color,
    val panelHighest: Color,
    val stroke: Color,
    val amber: Color,
    val amberDeep: Color,
    val teal: Color,
    val tealDeep: Color,
    val signalGreen: Color,
    val pttRed: Color,
    val pttRedDeep: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val danger: Color,
    /** 浅色主题使用 lightColorScheme */
    val light: Boolean
)

/** 蓝琥珀主题（默认，深色） */
val DefaultPalette = HamDmrPalette(
    ink = Color(0xFF090E14),
    inkDeep = Color(0xFF060A0F),
    panel = Color(0xFF111A24),
    panelHigh = Color(0xFF182430),
    panelHighest = Color(0xFF1F2E3C),
    stroke = Color(0xFF243545),
    amber = Color(0xFFFFB454),
    amberDeep = Color(0xFFD98A2B),
    teal = Color(0xFF45D6C4),
    tealDeep = Color(0xFF1E9E91),
    signalGreen = Color(0xFF5BE38A),
    pttRed = Color(0xFFFF5D52),
    pttRedDeep = Color(0xFFB92E28),
    textPrimary = Color(0xFFF2F6FA),
    textSecondary = Color(0xFF93A7BA),
    textMuted = Color(0xFF607486),
    danger = Color(0xFFFF6B61),
    light = false
)

/** 暖白主题（浅色暖纸色） */
val WarmWhitePalette = HamDmrPalette(
    ink = Color(0xFFFAF6EF),
    inkDeep = Color(0xFFF3EDE2),
    panel = Color(0xFFFFFCF7),
    panelHigh = Color(0xFFF6F0E6),
    panelHighest = Color(0xFFEEE6D9),
    stroke = Color(0xFFDFD2BD),
    amber = Color(0xFFF0A44A),
    amberDeep = Color(0xFFC07E22),
    teal = Color(0xFF2E9E93),
    tealDeep = Color(0xFF1F7A70),
    signalGreen = Color(0xFF3FA968),
    pttRed = Color(0xFFE2544B),
    pttRedDeep = Color(0xFFB23A33),
    textPrimary = Color(0xFF33281A),
    textSecondary = Color(0xFF6E5F4B),
    textMuted = Color(0xFF9C8D77),
    danger = Color(0xFFC7473E),
    light = true
)

/** 2027 新年主题（羊年，红金配色） */
val NewYear2027Palette = HamDmrPalette(
    ink = Color(0xFF200A0E),
    inkDeep = Color(0xFF150609),
    panel = Color(0xFF2E1015),
    panelHigh = Color(0xFF3A161C),
    panelHighest = Color(0xFF471D23),
    stroke = Color(0xFF61282C),
    amber = Color(0xFFF7C948),
    amberDeep = Color(0xFFC9992B),
    teal = Color(0xFFE5A24B),
    tealDeep = Color(0xFFB57A32),
    signalGreen = Color(0xFF6FBF73),
    pttRed = Color(0xFFFF6F61),
    pttRedDeep = Color(0xFFC2413A),
    textPrimary = Color(0xFFF9EFE2),
    textSecondary = Color(0xFFD9BCA6),
    textMuted = Color(0xFFA98F7C),
    danger = Color(0xFFFF7B6E),
    light = false
)

/** 地图暗色瓦片源（国内可用的深色压罩方案：同一 OSM 源 + 深色遮罩） */
const val MAP_TILE_DARK_URL = "https://tile.openstreetmap.de/"
const val MAP_TILE_LIGHT_URL = "https://tile.openstreetmap.de/"

fun paletteFor(themeId: String): HamDmrPalette = when (themeId) {
    "WARM_WHITE" -> WarmWhitePalette
    "NEW_YEAR_2027" -> NewYear2027Palette
    else -> DefaultPalette
}

// 顶层颜色变量：由 applyAppTheme 按当前主题赋值，保持原 import 路径与用法不变
var Ink: Color = DefaultPalette.ink
var InkDeep: Color = DefaultPalette.inkDeep
var Panel: Color = DefaultPalette.panel
var PanelHigh: Color = DefaultPalette.panelHigh
var PanelHighest: Color = DefaultPalette.panelHighest
var Stroke: Color = DefaultPalette.stroke
var Amber: Color = DefaultPalette.amber
var AmberDeep: Color = DefaultPalette.amberDeep
var Teal: Color = DefaultPalette.teal
var TealDeep: Color = DefaultPalette.tealDeep
var SignalGreen: Color = DefaultPalette.signalGreen
var PttRed: Color = DefaultPalette.pttRed
var PttRedDeep: Color = DefaultPalette.pttRedDeep
var TextPrimary: Color = DefaultPalette.textPrimary
var TextSecondary: Color = DefaultPalette.textSecondary
var TextMuted: Color = DefaultPalette.textMuted
var Danger: Color = DefaultPalette.danger

/** 当前主题 ID，供非 Composable 组件（如 osmdroid）判断配色 */
var currentThemeId: String = "DEFAULT"
    private set

/** 按主题 ID 应用调色板到顶层颜色变量 */
fun applyAppTheme(themeId: String) {
    currentThemeId = themeId
    val p = paletteFor(themeId)
    Ink = p.ink
    InkDeep = p.inkDeep
    Panel = p.panel
    PanelHigh = p.panelHigh
    PanelHighest = p.panelHighest
    Stroke = p.stroke
    Amber = p.amber
    AmberDeep = p.amberDeep
    Teal = p.teal
    TealDeep = p.tealDeep
    SignalGreen = p.signalGreen
    PttRed = p.pttRed
    PttRedDeep = p.pttRedDeep
    TextPrimary = p.textPrimary
    TextSecondary = p.textSecondary
    TextMuted = p.textMuted
    Danger = p.danger
}

private fun colorSchemeFor(p: HamDmrPalette) = if (p.light) {
    lightColorScheme(
        primary = p.amber,
        onPrimary = Color(0xFF241500),
        primaryContainer = Color(0xFFFBE8C8),
        onPrimaryContainer = Color(0xFF4A3212),
        secondary = p.teal,
        onSecondary = Color(0xFF00201C),
        secondaryContainer = Color(0xFFD6F0EC),
        onSecondaryContainer = Color(0xFF113B37),
        tertiary = p.signalGreen,
        background = p.ink,
        onBackground = p.textPrimary,
        surface = p.panel,
        onSurface = p.textPrimary,
        surfaceVariant = p.panelHigh,
        onSurfaceVariant = p.textSecondary,
        outline = p.stroke,
        outlineVariant = Color(0xFFE8DFCE),
        error = p.danger,
        onError = Color(0xFFFFFFFF),
        scrim = Color(0x99000000)
    )
} else {
    darkColorScheme(
        primary = p.amber,
        onPrimary = Color(0xFF241500),
        primaryContainer = Color(0xFF4A3212),
        onPrimaryContainer = Color(0xFFFFDDB0),
        secondary = p.teal,
        onSecondary = Color(0xFF00201C),
        secondaryContainer = Color(0xFF113B37),
        onSecondaryContainer = Color(0xFFB6F4EB),
        tertiary = p.signalGreen,
        background = p.ink,
        onBackground = p.textPrimary,
        surface = p.panel,
        onSurface = p.textPrimary,
        surfaceVariant = p.panelHigh,
        onSurfaceVariant = p.textSecondary,
        outline = p.stroke,
        outlineVariant = Color(0xFF1B2B3A),
        error = p.danger,
        onError = Color(0xFF2B0705),
        scrim = Color(0xCC000000)
    )
}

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

/**
 * 应用主题入口。themeId 变化时先更新顶层颜色变量，
 * 再通过 key(themeId) 强制整棵 UI 子树重组，使所有颜色读取生效。
 */
@Composable
fun HamDmrTheme(themeId: String = "DEFAULT", content: @Composable () -> Unit) {
    applyAppTheme(themeId)
    key(themeId) {
        val selectionColors = androidx.compose.foundation.text.selection.TextSelectionColors(
            handleColor = TextPrimary,
            backgroundColor = TextPrimary.copy(alpha = 0.25f)
        )
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.foundation.text.selection.LocalTextSelectionColors provides selectionColors
        ) {
            MaterialTheme(
                colorScheme = colorSchemeFor(paletteFor(themeId)),
                typography = HamDmrTypography,
                content = content
            )
        }
    }
}
