package com.alam.phoneagent.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// ============================================================
// Legacy PhoneAgentTheme — re-exports from Colors.kt (single source of truth)
// ============================================================

// Background colors
val BgDark = AG_BgDark
val BgMid = AG_BgMid
val GlassSurface = AG_BgSurface
val GlassSurfaceSoft = AG_BgSurfaceSoft

// Border & glow colors
val GlassBorder = AG_Border
val GlassBorderGlow = AG_BorderGlow

// Card colors
val CardDark = AG_CardDark
val CardBorder = AG_CardBorder

// Accent colors
val AccentBlue = AG_AccentBlue
val AccentCyan = AG_AccentCyan
val AccentViolet = AG_AccentViolet
val AccentIndigo = AG_AccentIndigo

// Status colors
val SafeGreen = AG_SafeGreen
val WarnAmber = AG_WarnAmber
val StopRed = AG_StopRed

// Text colors
val TextPrimary = AG_TextPrimary
val TextMuted = AG_TextMuted

// Deprecated aliases for backward compatibility
@Deprecated("Use AG_AccentRose from Colors.kt", ReplaceWith("AG_AccentRose"))
val AccentRose = AG_AccentRose

@Deprecated("Use AG_InfoBlue from Colors.kt", ReplaceWith("AG_InfoBlue"))
val InfoBlue = AG_InfoBlue

@Deprecated("Use AG_TextSecondary from Colors.kt", ReplaceWith("AG_TextSecondary"))
val TextSecondary = AG_TextSecondary

@Deprecated("Use AG_TextOnAccent from Colors.kt", ReplaceWith("AG_TextOnAccent"))
val TextOnAccent = AG_TextOnAccent

@Deprecated("Use AG_CardHover from Colors.kt", ReplaceWith("AG_CardHover"))
val CardHover = AG_CardHover

@Deprecated("Use AG_BorderGlowViolet from Colors.kt", ReplaceWith("AG_BorderGlowViolet"))
val BorderGlowViolet = AG_BorderGlowViolet

@Deprecated("Use AG_BorderGlowAmber from Colors.kt", ReplaceWith("AG_BorderGlowAmber"))
val BorderGlowAmber = AG_BorderGlowAmber

@Deprecated("Use AG_ChatUserBubble from Colors.kt", ReplaceWith("AG_ChatUserBubble"))
val ChatUserBubble = AG_ChatUserBubble

@Deprecated("Use AG_ChatUserBorder from Colors.kt", ReplaceWith("AG_ChatUserBorder"))
val ChatUserBorder = AG_ChatUserBorder

@Deprecated("Use AG_ChatAssistantBubble from Colors.kt", ReplaceWith("AG_ChatAssistantBubble"))
val ChatAssistantBubble = AG_ChatAssistantBubble

@Deprecated("Use AG_ChatAssistantBorder from Colors.kt", ReplaceWith("AG_ChatAssistantBorder"))
val ChatAssistantBorder = AG_ChatAssistantBorder

@Deprecated("Use AG_ChatTimestamp from Colors.kt", ReplaceWith("AG_ChatTimestamp"))
val ChatTimestamp = AG_ChatTimestamp

// PhoneAgent color scheme for Material3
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