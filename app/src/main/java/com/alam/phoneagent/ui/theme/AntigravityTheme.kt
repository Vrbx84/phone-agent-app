package com.alam.phoneagent.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// ============================================================
// Antigravity UI Theme — Cosmic Dark + Liquid Glass
// Inspired by Antigravity's rich, interactive AI-first interface
// ============================================================

// Background colors — deep obsidian space palette
val AG_BgDark = Color(0xFF02040A)      // Deep space black
val AG_BgMid = Color(0xFF0A0F1E)       // Slightly lighter for cards
val AG_BgSurface = Color(0xCC121930)   // Glass surface with alpha
val AG_BgSurfaceSoft = Color(0x9916213C) // Softer glass

// Border & glow colors
val AG_Border = Color(0xFF1E293B)          // Subtle glass border
val AG_BorderGlow = Color(0x4D38BDF8)      // Cyan glow border
val AG_BorderGlowViolet = Color(0x4D8B5CF6) // Violet glow border
val AG_BorderGlowAmber = Color(0x4DF59E0B)  // Amber glow border

// Accent colors
val AG_AccentCyan = Color(0xFF06B6D4)
val AG_AccentViolet = Color(0xFF8B5CF6)
val AG_AccentIndigo = Color(0xFF6366F1)
val AG_AccentBlue = Color(0xFF3B82F6)
val AG_AccentRose = Color(0xFFF43F5E)

// Status colors
val AG_SafeGreen = Color(0xFF10B981)
val AG_WarnAmber = Color(0xFFF59E0B)
val AG_StopRed = Color(0xFFEF4444)
val AG_InfoBlue = Color(0xFF3B82F6)

// Text colors
val AG_TextPrimary = Color(0xFFF8FAFC)
val AG_TextSecondary = Color(0xFFCBD5E1)
val AG_TextMuted = Color(0xFF94A3B8)
val AG_TextOnAccent = Color.Black

// Surface colors for cards
val AG_CardDark = Color(0xFF0F172A)
val AG_CardBorder = Color(0xFF1E293B)
val AG_CardHover = Color(0xFF1E293B)

// Chat bubble colors
val AG_ChatUserBubble = Color(0xFF1E293B)
val AG_ChatUserBorder = Color(0xFF3B82F6)
val AG_ChatAssistantBubble = Color(0xFF0F172A)
val AG_ChatAssistantBorder = Color(0xFF8B5CF6)
val AG_ChatTimestamp = Color(0xFF64748B)

// ============================================================
// Theme Composable
// ============================================================

private val AntigravityColors = darkColorScheme(
    primary = AG_AccentCyan,
    secondary = AG_AccentViolet,
    tertiary = AG_AccentIndigo,
    error = AG_StopRed,
    background = AG_BgDark,
    surface = AG_CardDark,
    surfaceVariant = AG_BgSurfaceSoft,
    onPrimary = AG_TextOnAccent,
    onSecondary = AG_TextOnAccent,
    onBackground = AG_TextPrimary,
    onSurface = AG_TextPrimary,
    onSurfaceVariant = AG_TextSecondary
)

@Composable
fun AntigravityTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AntigravityColors,
        content = content
    )
}

// ============================================================
// Helper extension: glass surface modifier
// ============================================================

fun Modifier.antigravityGlass(
    borderColor: Color = AG_Border,
    glow: Boolean = false
): Modifier = this
    .clip(RoundedCornerShape(20.dp))
    .background(AG_BgSurfaceSoft)
    .border(
        if (glow) 1.5.dp else 1.dp,
        if (glow) AG_BorderGlow else borderColor,
        RoundedCornerShape(20.dp)
    )

fun Modifier.antigravityCard(
    accent: Color = AG_AccentCyan,
    selected: Boolean = false
): Modifier = this
    .clip(RoundedCornerShape(20.dp))
    .background(AG_CardDark)
    .border(
        if (selected) 1.5.dp else 1.dp,
        if (selected) accent.copy(alpha = 0.72f) else AG_Border,
        RoundedCornerShape(20.dp)
    )
