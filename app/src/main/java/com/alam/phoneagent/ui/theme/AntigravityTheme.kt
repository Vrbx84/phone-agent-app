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

// Import all color constants from Colors.kt (single source of truth)
// Colors.kt defines: AG_BgDark, AG_BgMid, AG_BgSurface, AG_BgSurfaceSoft,
// AG_Border, AG_BorderGlow, AG_BorderGlowViolet, AG_BorderGlowAmber,
// AG_AccentCyan, AG_AccentViolet, AG_AccentIndigo, AG_AccentBlue, AG_AccentRose,
// AG_SafeGreen, AG_WarnAmber, AG_StopRed, AG_InfoBlue,
// AG_TextPrimary, AG_TextSecondary, AG_TextMuted, AG_TextOnAccent,
// AG_CardDark, AG_CardBorder, AG_CardHover,
// AG_ChatUserBubble, AG_ChatUserBorder, AG_ChatAssistantBubble, AG_ChatAssistantBorder, AG_ChatTimestamp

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
