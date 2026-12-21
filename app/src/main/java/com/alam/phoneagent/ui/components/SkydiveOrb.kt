package com.alam.phoneagent.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.phoneagent.ui.theme.AccentBlue
import com.alam.phoneagent.ui.theme.AccentCyan
import com.alam.phoneagent.ui.theme.AccentIndigo
import com.alam.phoneagent.ui.theme.AccentViolet
import com.alam.phoneagent.ui.theme.SafeGreen
import com.alam.phoneagent.ui.theme.StopRed
import com.alam.phoneagent.ui.theme.WarnAmber

enum class OrbVisualState {
    IDLE,
    LISTENING,
    LIVE_IDLE,
    THINKING,
    SPEAKING,
    SHOW_GUIDE,
    SAFETY_WAIT,
    ERROR
}

/**
 * Skydive-inspired liquid-glass voice & agent orb.
 * Reacts smoothly to microphone RMS audio levels, thinking spin, and speaking ripples.
 */
@Composable
fun SkydiveOrb(
    state: OrbVisualState,
    audioLevel: Float,
    size: Dp = 152.dp,
    onClick: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "orb_transition")

    val breathe by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    val spin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin"
    )

    val ripple by infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ripple"
    )

    val rmsBoost by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f) * 0.22f,
        animationSpec = tween(durationMillis = 90),
        label = "rms"
    )

    val (coreA, coreB, rim) = when (state) {
        OrbVisualState.LISTENING -> Triple(AccentCyan, SafeGreen, Color(0xFF67E8F9))
        OrbVisualState.LIVE_IDLE -> Triple(AccentCyan, AccentBlue, Color(0xFF38BDF8))
        OrbVisualState.THINKING -> Triple(AccentViolet, AccentCyan, Color(0xFFC084FC))
        OrbVisualState.SPEAKING -> Triple(AccentIndigo, AccentViolet, Color(0xFFA78BFA))
        OrbVisualState.SHOW_GUIDE -> Triple(SafeGreen, AccentCyan, Color(0xFF6EE7B7))
        OrbVisualState.SAFETY_WAIT -> Triple(WarnAmber, StopRed, Color(0xFFFCD34D))
        OrbVisualState.ERROR -> Triple(StopRed, WarnAmber, Color(0xFFFCA5A5))
        OrbVisualState.IDLE -> Triple(AccentIndigo, AccentBlue, Color(0xFF93C5FD))
    }

    val glyph = when (state) {
        OrbVisualState.LISTENING -> "🎙"
        OrbVisualState.LIVE_IDLE -> "●"
        OrbVisualState.THINKING -> "✦"
        OrbVisualState.SPEAKING -> "∿"
        OrbVisualState.SHOW_GUIDE -> "◎"
        OrbVisualState.SAFETY_WAIT -> "!"
        OrbVisualState.ERROR -> "!"
        OrbVisualState.IDLE -> "🎙"
    }

    Box(
        modifier = Modifier
            .size(size)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val baseR = (minOf(w, h) * 0.30f)
            val activeScale = breathe + rmsBoost

            // Ambient outer glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(coreA.copy(alpha = 0.42f), coreB.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = w * 0.50f
                ),
                radius = w * 0.50f,
                center = Offset(cx, cy)
            )

            // Expanding wave ripple when listening / live / speaking / thinking
            if (state != OrbVisualState.IDLE) {
                val rr = baseR * (1.0f + ripple * 0.62f)
                val alpha = ((1f - ripple) * 0.65f).coerceIn(0f, 0.65f)
                drawCircle(
                    color = rim.copy(alpha = alpha),
                    radius = rr,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.5f)
                )
            }

            // Rotating orbital arc (Skydive live energy feel)
            val arcDurationActive = state == OrbVisualState.THINKING ||
                state == OrbVisualState.LISTENING ||
                state == OrbVisualState.SPEAKING
            rotate(degrees = if (arcDurationActive) spin else spin * 0.35f, pivot = Offset(cx, cy)) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            rim.copy(alpha = if (arcDurationActive) 0.9f else 0.45f),
                            coreB.copy(alpha = if (arcDurationActive) 0.8f else 0.25f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy)
                    ),
                    radius = baseR * 1.18f,
                    center = Offset(cx, cy),
                    style = Stroke(width = if (arcDurationActive) 4f else 2.2f, cap = StrokeCap.Round)
                )
            }

            // Main liquid-glass sphere
            val r = baseR * activeScale
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.34f),
                        coreA.copy(alpha = 0.88f),
                        coreB.copy(alpha = 0.92f),
                        Color(0xFF05070D).copy(alpha = 0.72f)
                    ),
                    center = Offset(cx - r * 0.28f, cy - r * 0.30f),
                    radius = r * 1.45f
                ),
                radius = r,
                center = Offset(cx, cy)
            )

            // Crisp frosted inner rim highlight
            drawCircle(
                color = Color.White.copy(alpha = 0.35f),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = 1.6f)
            )

            // Top-left specular glass reflection
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(cx - r * 0.30f, cy - r * 0.35f),
                    radius = r * 0.45f
                ),
                radius = r * 0.42f,
                center = Offset(cx - r * 0.30f, cy - r * 0.35f)
            )
        }

        Text(
            text = glyph,
            color = Color.White,
            fontSize = if (state == OrbVisualState.LIVE_IDLE) 20.sp else 26.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
