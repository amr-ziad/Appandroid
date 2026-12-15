package com.example.webrtccall.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val MidnightBg = Color(0xFF0B1020)
val SurfaceDark = Color(0xFF141B34)
val CardDark = Color(0xFF1B2444)
val AccentCyan = Color(0xFF38BDF8)
val AccentIndigo = Color(0xFF6366F1)
val AcceptGreen = Color(0xFF22C55E)
val RejectRed = Color(0xFFEF4444)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)

private val DarkPalette = darkColorScheme(
    primary = AccentCyan,
    secondary = AccentIndigo,
    background = MidnightBg,
    surface = SurfaceDark,
    onPrimary = MidnightBg,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    error = RejectRed
)

@Composable
fun WebRtcCallTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkPalette,
        content = content
    )
}
