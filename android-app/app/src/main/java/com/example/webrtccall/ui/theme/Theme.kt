package com.example.webrtccall.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

// Wasl Signature Palette — Obsidian Teal & Emerald Gold
val MidnightBg = Color(0xFF07111A)
val SurfaceDark = Color(0xFF0E1B26)
val CardDark = Color(0xFF132433)
val TgOutgoingBubble = Color(0xFF0F4C5C)
val TgIncomingBubble = Color(0xFF132433)
val TgDivider = Color(0xFF0B1620)
val TgBlue = Color(0xFF14B8A6)       // Wasl Primary Emerald-Teal
val AccentCyan = Color(0xFF2DD4BF)   // Wasl Bright Teal
val AccentIndigo = Color(0xFF0EA5E9) // Wasl Ocean Accent
val WaslGold = Color(0xFFFBBF24)     // Wasl E2E Gold Accent
val AcceptGreen = Color(0xFF22C55E)
val RejectRed = Color(0xFFEF4444)
val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF8FA3B5)

data class WaslColors(
    val bg: Color,
    val surface: Color,
    val card: Color,
    val outgoingBubble: Color,
    val incomingBubble: Color,
    val divider: Color,
    val primary: Color,
    val accent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val isDark: Boolean
)

val WaslDarkColors = WaslColors(
    bg = MidnightBg,
    surface = SurfaceDark,
    card = CardDark,
    outgoingBubble = TgOutgoingBubble,
    incomingBubble = TgIncomingBubble,
    divider = TgDivider,
    primary = TgBlue,
    accent = AccentCyan,
    textPrimary = TextPrimary,
    textSecondary = TextSecondary,
    isDark = true
)

val WaslLightColors = WaslColors(
    bg = Color(0xFFF1F5F9),
    surface = Color(0xFFFFFFFF),
    card = Color(0xFFFFFFFF),
    outgoingBubble = Color(0xFFD1FAE5),
    incomingBubble = Color(0xFFFFFFFF),
    divider = Color(0xFFE2E8F0),
    primary = Color(0xFF0D9488),
    accent = Color(0xFF0F766E),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF64748B),
    isDark = false
)

val LocalWaslColors = staticCompositionLocalOf { WaslDarkColors }

private val DarkPalette = darkColorScheme(
    primary = AccentCyan,
    secondary = TgBlue,
    background = MidnightBg,
    surface = SurfaceDark,
    onPrimary = MidnightBg,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    error = RejectRed
)

private val LightPalette = lightColorScheme(
    primary = Color(0xFF0D9488),
    secondary = Color(0xFF0EA5E9),
    background = Color(0xFFF1F5F9),
    surface = Color(0xFFFFFFFF),
    onPrimary = Color.White,
    onBackground = Color(0xFF0F172A),
    onSurface = Color(0xFF0F172A),
    error = RejectRed
)

@Composable
fun WebRtcCallTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkPalette else LightPalette
    val waslColors = if (darkTheme) WaslDarkColors else WaslLightColors

    CompositionLocalProvider(
        LocalWaslColors provides waslColors,
        LocalLayoutDirection provides LayoutDirection.Rtl
    ) {
        MaterialTheme(
            colorScheme = palette,
            content = content
        )
    }
}
