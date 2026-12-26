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

// Wasl Refined Brand Palette — Neutral Obsidian Slate & Crisp Emerald (WCAG-AA contrast)
val MidnightBg = Color(0xFF0B1218)
val SurfaceDark = Color(0xFF121C24)
val CardDark = Color(0xFF18242F)
val TgOutgoingBubble = Color(0xFF114B57)
val TgIncomingBubble = Color(0xFF18242F)
val TgDivider = Color(0xFF1E2D3A)
val TgBlue = Color(0xFF0D9488)       // Wasl Primary Deep Teal
val AccentCyan = Color(0xFF2DD4BF)   // Wasl Crisp Emerald Accent
val AccentIndigo = Color(0xFF0284C7) // Wasl Secondary Ocean
val WaslGold = Color(0xFFEAB308)     // Wasl Verified Gold
val AcceptGreen = Color(0xFF22C55E)
val RejectRed = Color(0xFFEF4444)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)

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
    bg = Color(0xFFF8FAFC),
    surface = Color(0xFFFFFFFF),
    card = Color(0xFFFFFFFF),
    outgoingBubble = Color(0xFFD1FAE5),
    incomingBubble = Color(0xFFFFFFFF),
    divider = Color(0xFFE2E8F0),
    primary = Color(0xFF0F766E),
    accent = Color(0xFF0D9488),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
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

enum class WaslAccentPalette(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val primaryDark: Color,
    val accentDark: Color,
    val primaryLight: Color,
    val accentLight: Color,
    val outgoingDark: Color
) {
    EMERALD("emerald", "زمردي وَصل", "Wasl Emerald", Color(0xFF0D9488), Color(0xFF2DD4BF), Color(0xFF0F766E), Color(0xFF0D9488), Color(0xFF114B57)),
    OCEAN("ocean", "أزرق ملكي", "Royal Ocean", Color(0xFF2563EB), Color(0xFF60A5FA), Color(0xFF1D4ED8), Color(0xFF2563EB), Color(0xFF1E3A5F)),
    VIOLET("violet", "بنفسجي هادئ", "Calm Violet", Color(0xFF7C3AED), Color(0xFFA78BFA), Color(0xFF6D28D9), Color(0xFF7C3AED), Color(0xFF312456)),
    AMBER("amber", "عنبري دافئ", "Warm Amber", Color(0xFFD97706), Color(0xFFFBBF24), Color(0xFFB45309), Color(0xFFD97706), Color(0xFF4A3416));

    companion object {
        @Volatile
        var current: WaslAccentPalette = EMERALD
        fun fromId(id: String?): WaslAccentPalette =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: EMERALD
    }
}

@Composable
fun WebRtcCallTheme(
    darkTheme: Boolean = true,
    appLanguage: com.example.webrtccall.ui.AppLanguage = com.example.webrtccall.ui.WaslLocale.currentPreference,
    accentPalette: WaslAccentPalette = WaslAccentPalette.current,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) {
        DarkPalette.copy(primary = accentPalette.accentDark, secondary = accentPalette.primaryDark)
    } else {
        LightPalette.copy(primary = accentPalette.primaryLight, secondary = accentPalette.accentLight)
    }
    val waslColors = if (darkTheme) {
        WaslDarkColors.copy(
            primary = accentPalette.primaryDark,
            accent = accentPalette.accentDark,
            outgoingBubble = accentPalette.outgoingDark
        )
    } else {
        WaslLightColors.copy(
            primary = accentPalette.primaryLight,
            accent = accentPalette.accentLight
        )
    }
    val isArabic = com.example.webrtccall.ui.WaslLocale.isArabic(appLanguage)
    val direction = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalWaslColors provides waslColors,
        com.example.webrtccall.ui.LocalWaslIsArabic provides isArabic,
        LocalLayoutDirection provides direction
    ) {
        MaterialTheme(
            colorScheme = palette,
            typography = WaslTypography,
            content = content
        )
    }
}
