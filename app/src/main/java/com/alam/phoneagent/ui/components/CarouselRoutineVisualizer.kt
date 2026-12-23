package com.alam.phoneagent.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight

val AG_TextPrimary = Color(0xFFF8FAFC)
val AG_TextSecondary = Color(0xFFCBD5E1)
val AG_TextMuted = Color(0xFF94A3B8)
val AG_AccentCyan = Color(0xFF06B6D4)
val AG_AccentBlue = Color(0xFF3B82F6)
val AG_AccentViolet = Color(0xFF8B5CF6)
val AG_AccentIndigo = Color(0xFF6366F1)
val AG_SafeGreen = Color(0xFF10B981)
val AG_WarnAmber = Color(0xFFF59E0B)
val AG_CardDark = Color(0xFF0F172A)
val AG_BgDark = Color(0xFF02040A)
val AG_Border = Color(0xFF1E293B)

// ============================================================
// CarouselRoutineVisualizer — Step-by-step routine slides
// ============================================================

data class RoutineStep(
    val id: String,
    val title: String,
    val description: String,
    val targetApp: String?,
    val actionType: String, // "CLICK", "TYPE", "WAIT", "SCROLL", "SPEAK"
    val expectedResult: String?,
    val isCompleted: Boolean = false
)

@Composable
fun CarouselRoutineVisualizer(
    steps: List<RoutineStep>,
    onStepClick: ((RoutineStep) -> Unit)? = null,
    onPlayPause: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var currentPage by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(AG_CardDark)
            .border(1.dp, AG_Border, RoundedCornerShape(20.dp))
            .padding(horizontal = 4.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Routine Execution Plan",
                    color = AG_TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onPlayPause != null) {
                        IconButton(onClick = onPlayPause) {
                            Text(text = "▶", color = AG_SafeGreen, fontSize = 18.sp)
                        }
                    }
                    if (onEdit != null) {
                        TextButton(onClick = onEdit) {
                            Text(text = "Edit", color = AG_AccentCyan, fontSize = 12.sp)
                        }
                    }
                }
            }

            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(16.dp))

            // Progress indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                steps.forEachIndexed { index, step ->
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (index < currentPage) AG_SafeGreen
                                else if (index == currentPage) AG_AccentCyan
                                else AG_TextMuted.copy(alpha = 0.3f)
                            )
                    )
                }
            }

            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(20.dp))

            // Current step card
            if (steps.isNotEmpty()) {
                val step = steps[currentPage]
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AG_CardDark.copy(alpha = 0.8f))
                        .border(1.dp, if (step.isCompleted) AG_SafeGreen else AG_Border, RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                        .clickable(onClick = { onStepClick?.invoke(step) })
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Step ${currentPage + 1} / ${steps.size}",
                                color = AG_TextMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                            if (step.isCompleted) {
                                Text(
                                    text = "✓ Done",
                                    color = AG_SafeGreen,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Text(
                            text = step.title,
                            color = AG_TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )

                        if (step.description.isNotEmpty()) {
                            Text(
                                text = step.description,
                                color = AG_TextSecondary,
                                fontSize = 13.sp
                            )
                        }

                        if (step.targetApp != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Target: ${step.targetApp}",
                                    color = AG_AccentCyan,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                CarouselStatusPill(
                                    text = step.actionType,
                                    color = when (step.actionType.uppercase()) {
                                        "CLICK" -> AG_AccentBlue
                                        "TYPE" -> AG_AccentViolet
                                        "WAIT" -> AG_WarnAmber
                                        "SCROLL" -> AG_AccentIndigo
                                        "SPEAK" -> AG_SafeGreen
                                        else -> AG_TextMuted
                                    }
                                )
                            }
                        }

                        if (step.expectedResult != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "→ ",
                                    color = AG_SafeGreen,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = step.expectedResult,
                                    color = AG_TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }

            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(16.dp))

            // Navigation dots
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                steps.forEachIndexed { index, _ ->
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                if (index == currentPage) AG_AccentCyan
                                else AG_TextMuted.copy(alpha = 0.4f)
                            )
                            .clickable { currentPage = index }
                    )
                }
            }
        }
    }
}

// ============================================================
// CarouselStatusPill (renamed to avoid overload ambiguity)
// ============================================================

@Composable
fun CarouselStatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}