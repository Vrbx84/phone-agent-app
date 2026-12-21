package com.alam.phoneagent.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF0B0E14)
val CardDark = Color(0xFF141923)
val CardBorder = Color(0xFF232C3D)
val AccentBlue = Color(0xFF3B82F6)
val SafeGreen = Color(0xFF10B981)
val WarnAmber = Color(0xFFF59E0B)
val StopRed = Color(0xFFEF4444)
val TextMuted = Color(0xFF94A3B8)

private val PhoneAgentColors = darkColorScheme(
    primary = AccentBlue,
    secondary = SafeGreen,
    tertiary = WarnAmber,
    error = StopRed,
    background = BgDark,
    surface = CardDark,
    surfaceVariant = Color(0xFF1B2332),
    onPrimary = Color.White,
    onSecondary = Color.Black,
    onBackground = Color(0xFFE2E8F0),
    onSurface = Color(0xFFE2E8F0),
    onSurfaceVariant = TextMuted
)

@Composable
fun PhoneAgentTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PhoneAgentColors,
        content = content
    )
}
