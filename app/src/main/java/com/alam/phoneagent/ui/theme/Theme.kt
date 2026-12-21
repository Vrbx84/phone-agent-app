package com.alam.phoneagent.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Cosmic obsidian + liquid-glass Skydive palette
val BgDark = Color(0xFF05070D)
val BgMid = Color(0xFF0B1120)
val GlassSurface = Color(0xCC0F172A)
val GlassSurfaceSoft = Color(0x99131C31)
val GlassBorder = Color(0x1FFFFFFF)
val GlassBorderGlow = Color(0x4D38BDF8)

val CardDark = Color(0xFF0F172A)
val CardBorder = Color(0xFF1E293B)

val AccentBlue = Color(0xFF3B82F6)
val AccentCyan = Color(0xFF06B6D4)
val AccentViolet = Color(0xFF8B5CF6)
val AccentIndigo = Color(0xFF6366F1)
val SafeGreen = Color(0xFF10B981)
val WarnAmber = Color(0xFFF59E0B)
val StopRed = Color(0xFFEF4444)
val TextPrimary = Color(0xFFF1F5F9)
val TextMuted = Color(0xFF94A3B8)

private val PhoneAgentColors = darkColorScheme(
    primary = AccentCyan,
    secondary = SafeGreen,
    tertiary = AccentViolet,
    error = StopRed,
    background = BgDark,
    surface = CardDark,
    surfaceVariant = Color(0xFF162036),
    onPrimary = Color.Black,
    onSecondary = Color.Black,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextMuted
)

@Composable
fun PhoneAgentTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PhoneAgentColors,
        content = content
    )
}
