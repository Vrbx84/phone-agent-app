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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alam.phoneagent.ui.theme.AccentBlue
import com.alam.phoneagent.ui.theme.AccentCyan
import com.alam.phoneagent.ui.theme.AccentIndigo
import com.alam.phoneagent.ui.theme.AccentViolet
import com.alam.phoneagent.ui.theme.SafeGreen
import com.alam.phoneagent.ui.theme.StopRed
import com.alam.phoneagent.ui.theme.WarnAmber
import kotlin.math.sin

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
 * Pure vector Canvas liquid-glass AI orb (zero emoji chrome).
 * Features dual counter-rotating orbital arcs, breathing nebula core,
 * expanding energy waves, and RMS-reactive audio equalizer bars.
 */
@Composable
fun SkydiveOrb(
    state: OrbVisualState,
    audioLevel: Float,
    size: Dp = 160.dp,
    onClick: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "skydive_orb")

    val breathe by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    val spinFast by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin_fast"
    )

    val spinSlow by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(6800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin_slow"
    )

    val wave by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave"
    )

    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    val rmsBoost by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = tween(75),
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

    val energized = state == OrbVisualState.LISTENING ||
        state == OrbVisualState.THINKING ||
        state == OrbVisualState.SPEAKING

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
            val minDim = minOf(this.size.width, this.size.height)
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val baseR = minDim * 0.29f
            val scale = breathe + (rmsBoost * 0.20f)
            val r = baseR * scale

            // 1. Deep ambient atmospheric aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        coreA.copy(alpha = if (energized) 0.45f else 0.30f),
                        coreB.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = minDim * 0.50f
                ),
                radius = minDim * 0.50f,
                center = Offset(cx, cy)
            )

            // 2. Dual concentric expanding pulse ripples when active
            if (state != OrbVisualState.IDLE) {
                val r1 = baseR * (1.05f + wave * 0.58f)
                drawCircle(
                    color = rim.copy(alpha = ((1f - wave) * 0.55f).coerceIn(0f, 0.55f)),
                    radius = r1,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.2f)
                )
                val w2 = (wave + 0.5f) % 1f
                val r2 = baseR * (1.05f + w2 * 0.58f)
                drawCircle(
                    color = coreB.copy(alpha = ((1f - w2) * 0.32f).coerceIn(0f, 0.32f)),
                    radius = r2,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.6f)
                )
            }

            // 3. Outer counter-rotating glass orbital ring
            rotate(degrees = if (energized) spinSlow else spinSlow * 0.4f, pivot = Offset(cx, cy)) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            coreB.copy(alpha = if (energized) 0.55f else 0.25f),
                            Color.Transparent,
                            rim.copy(alpha = if (energized) 0.45f else 0.18f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy)
                    ),
                    radius = baseR * 1.29f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2f, cap = StrokeCap.Round)
                )
            }

            // 4. Inner primary sweeping energy arc
            rotate(degrees = if (energized) spinFast else spinFast * 0.28f, pivot = Offset(cx, cy)) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            rim.copy(alpha = if (energized) 0.95f else 0.55f),
                            coreA.copy(alpha = if (energized) 0.85f else 0.35f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy)
                    ),
                    radius = baseR * 1.15f,
                    center = Offset(cx, cy),
                    style = Stroke(width = if (energized) 3.8f else 2.2f, cap = StrokeCap.Round)
                )
            }

            // 5. Liquid-glass sphere body
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.36f),
                        coreA.copy(alpha = 0.92f),
                        coreB.copy(alpha = 0.94f),
                        Color(0xFF05070D).copy(alpha = 0.78f)
                    ),
                    center = Offset(cx - r * 0.26f, cy - r * 0.30f),
                    radius = r * 1.50f
                ),
                radius = r,
                center = Offset(cx, cy)
            )

            // 6. Subtle drifting internal nebula lobe
            val lx = cx + sin(phase) * r * 0.24f
            val ly = cy + sin(phase * 0.7f + 1.2f) * r * 0.18f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(lx, ly),
                    radius = r * 0.65f
                ),
                radius = r * 0.60f,
                center = Offset(lx, ly)
            )

            // 7. Crisp glass rim + top-left specular sheen
            drawCircle(
                color = Color.White.copy(alpha = 0.36f),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = 1.5f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(cx - r * 0.32f, cy - r * 0.34f),
                    radius = r * 0.44f
                ),
                radius = r * 0.40f,
                center = Offset(cx - r * 0.32f, cy - r * 0.34f)
            )

            // 8. Minimalist custom vector glyph inside sphere
            when (state) {
                OrbVisualState.LISTENING,
                OrbVisualState.SPEAKING -> drawVoiceBars(cx, cy, r, phase, rmsBoost, state == OrbVisualState.SPEAKING)
                OrbVisualState.THINKING -> drawSparkle(cx, cy, r * 0.42f, spinFast)
                OrbVisualState.SHOW_GUIDE -> drawTargetReticle(cx, cy, r * 0.44f)
                OrbVisualState.LIVE_IDLE -> {
                    drawCircle(color = Color.White, radius = r * 0.16f, center = Offset(cx, cy))
                    drawCircle(color = Color.White.copy(alpha = 0.55f), radius = r * 0.32f, center = Offset(cx, cy), style = Stroke(width = 2.4f))
                }
                OrbVisualState.SAFETY_WAIT,
                OrbVisualState.ERROR -> drawAlertMark(cx, cy, r * 0.36f)
                OrbVisualState.IDLE -> drawMicGlyph(cx, cy, r * 0.34f)
            }
        }
    }
}

private fun DrawScope.drawVoiceBars(
    cx: Float,
    cy: Float,
    r: Float,
    phase: Float,
    rms: Float,
    speaking: Boolean
) {
    val barCount = 5
    val barW = r * 0.10f
    val gap = r * 0.08f
    val totalW = barCount * barW + (barCount - 1) * gap
    val startX = cx - totalW / 2f
    val energy = if (speaking) 0.72f else (0.35f + rms * 0.9f).coerceIn(0.30f, 1.0f)

    for (i in 0 until barCount) {
        val centerWeight = 1f - kotlin.math.abs(i - 2) * 0.22f
        val osc = (0.5f + 0.5f * sin(phase * 1.4f + i * 1.15f))
        val h = r * (0.18f + osc * 0.58f * energy * centerWeight)
        drawRoundRect(
            color = Color.White.copy(alpha = 0.94f),
            topLeft = Offset(startX + i * (barW + gap), cy - h / 2f),
            size = Size(barW, h),
            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
        )
    }
}

private fun DrawScope.drawMicGlyph(cx: Float, cy: Float, s: Float) {
    val stroke = (s * 0.16f).coerceAtLeast(2.2f)
    // Capsule body
    drawRoundRect(
        color = Color.White.copy(alpha = 0.95f),
        topLeft = Offset(cx - s * 0.26f, cy - s * 0.72f),
        size = Size(s * 0.52f, s * 0.88f),
        cornerRadius = CornerRadius(s * 0.26f, s * 0.26f)
    )
    // Stand arc
    drawArc(
        color = Color.White.copy(alpha = 0.90f),
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(cx - s * 0.50f, cy - s * 0.36f),
        size = Size(s * 1.0f, s * 0.84f),
        style = Stroke(width = stroke, cap = StrokeCap.Round)
    )
    // Stem
    drawLine(
        color = Color.White.copy(alpha = 0.90f),
        start = Offset(cx, cy + s * 0.48f),
        end = Offset(cx, cy + s * 0.78f),
        strokeWidth = stroke,
        cap = StrokeCap.Round
    )
    drawLine(
        color = Color.White.copy(alpha = 0.90f),
        start = Offset(cx - s * 0.28f, cy + s * 0.78f),
        end = Offset(cx + s * 0.28f, cy + s * 0.78f),
        strokeWidth = stroke,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawSparkle(cx: Float, cy: Float, s: Float, spin: Float) {
    rotate(degrees = spin * 0.25f, pivot = Offset(cx, cy)) {
        val stroke = (s * 0.15f).coerceAtLeast(2.5f)
        drawLine(Color.White, Offset(cx, cy - s), Offset(cx, cy + s), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(Color.White, Offset(cx - s, cy), Offset(cx + s, cy), strokeWidth = stroke, cap = StrokeCap.Round)
        val d = s * 0.48f
        drawLine(Color.White.copy(alpha = 0.75f), Offset(cx - d, cy - d), Offset(cx + d, cy + d), strokeWidth = stroke * 0.7f, cap = StrokeCap.Round)
        drawLine(Color.White.copy(alpha = 0.75f), Offset(cx + d, cy - d), Offset(cx - d, cy + d), strokeWidth = stroke * 0.7f, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawTargetReticle(cx: Float, cy: Float, s: Float) {
    val st = (s * 0.14f).coerceAtLeast(2.5f)
    drawCircle(Color.White, radius = s * 0.72f, center = Offset(cx, cy), style = Stroke(width = st))
    drawCircle(Color.White, radius = s * 0.24f, center = Offset(cx, cy))
}

private fun DrawScope.drawAlertMark(cx: Float, cy: Float, s: Float) {
    val st = (s * 0.24f).coerceAtLeast(3.2f)
    drawLine(Color.White, Offset(cx, cy - s * 0.72f), Offset(cx, cy + s * 0.18f), strokeWidth = st, cap = StrokeCap.Round)
    drawCircle(Color.White, radius = st * 0.56f, center = Offset(cx, cy + s * 0.62f))
}
