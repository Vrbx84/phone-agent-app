package com.alam.phoneagent.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val AG_TextPrimary = Color(0xFFF8FAFC)
val AG_TextSecondary = Color(0xFFCBD5E1)
val AG_TextMuted = Color(0xFF94A3B8)
val AG_AccentCyan = Color(0xFF06B6D4)
val AG_AccentViolet = Color(0xFF8B5CF6)
val AG_AccentBlue = Color(0xFF3B82F6)
val AG_SafeGreen = Color(0xFF10B981)
val AG_StopRed = Color(0xFFEF4444)
val AG_WarnAmber = Color(0xFFF59E0B)
val AG_InfoBlue = Color(0xFF3B82F6)
val AG_BgDark = Color(0xFF02040A)
val AG_BgSurfaceSoft = Color(0x9916213C)
val AG_Border = Color(0xFF1E293B)
val AG_BorderGlow = Color(0x4D38BDF8)
val AG_CardDark = Color(0xFF0F172A)
val AG_TextOnAccent = Color.Black

// ============================================================
// LiveScreenCanvas — Overlay showing captured screen with Set-of-Mark
// ============================================================

data class ScreenElement(
    val id: Int,
    val label: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val elementType: String // "BUTTON", "TEXT", "INPUT", "IMAGE", "LINK"
)

@Composable
fun LiveScreenCanvas(
    screenBitmap: androidx.compose.ui.graphics.ImageBitmap? = null,
    elements: List<ScreenElement> = emptyList(),
    highlightedElementId: Int? = null,
    onElementClick: ((ScreenElement) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AG_CardDark)
            .border(1.dp, AG_Border, RoundedCornerShape(20.dp))
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .clickable(onClick = { /* Dismiss or reset */ })
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Live Screen Canvas",
                    color = AG_TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                )
                Row(
                    modifier = Modifier,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    androidx.compose.material3.TextButton(onClick = { zoom = 1f; panOffset = Offset.Zero }) {
                        Text(text = "Reset", color = AG_TextMuted, fontSize = 12.sp)
                    }
                }
            }

            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(8.dp))

            // Canvas area
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .antigravityGlass(borderColor = AG_Border)
            ) {
                Canvas(
                    modifier = Modifier.fillMaxSize(),
                    onSizeChange = { }
                ) {
                    // Draw screen background (placeholder if no bitmap)
                    if (screenBitmap == null) {
                        drawRect(
                            color = AG_BgDark,
                            size = size
                        )
                        drawText(
                            text = "No screen capture available",
                            x = size.width / 2f - 60f,
                            y = size.height / 2f,
                            style = androidx.compose.ui.text.TextStyle(
                                fontSize = 14.sp,
                                color = AG_TextMuted
                            )
                        )
                    } else {
                        // Draw the screen bitmap (scaled)
                        drawImage(
                            image = screenBitmap,
                            size = size,
                            alignment = Alignment.Center
                        )
                    }

                    // Draw Set-of-Mark elements
                    elements.forEach { element ->
                        val isHighlighted = highlightedElementId == element.id
                        val markColor = if (isHighlighted) AG_AccentCyan else AG_AccentViolet

                        // Draw numbered badge
                        drawCircle(
                            color = markColor,
                            center = Offset(element.x, element.y - element.height / 2f - 10f),
                            radius = 12f
                        )
                        drawText(
                            text = element.id.toString(),
                            x = element.x - 4f,
                            y = element.y - element.height / 2f - 6f,
                            style = androidx.compose.ui.text.TextStyle(
                                fontSize = 10.sp,
                                color = Color.Black,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                            )
                        )

                        // Draw bounding box
                        drawRect(
                            color = markColor.copy(alpha = 0.3f),
                            topLeft = Offset(element.x - element.width / 2f, element.y - element.height / 2f),
                            size = Size(element.width, element.height),
                            style = Stroke(width = if (isHighlighted) 3f else 2f)
                        )

                        // Draw label
                        drawText(
                            text = element.label,
                            x = element.x - element.width / 2f,
                            y = element.y - element.height / 2f - 20f,
                            style = androidx.compose.ui.text.TextStyle(
                                fontSize = 10.sp,
                                color = markColor,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                            )
                        )
                    }
                }

                // Click overlay for elements
                elements.forEach { element ->
                    Box(
                        modifier = Modifier
                            .size(element.width.dp, element.height.dp)
                            .offset(
                                x = (element.x - element.width / 2f).dp,
                                y = (element.y - element.height / 2f).dp
                            )
                            .clickable(onClick = { onElementClick?.invoke(element) })
                            .border(
                                if (highlightedElementId == element.id) 2.dp else 0.dp,
                                if (highlightedElementId == element.id) AG_AccentCyan else Color.Transparent,
                                RoundedCornerShape(4.dp)
                            )
                    )
                }
            }
        }
    }
}

// ============================================================
// GenWidget — Dynamic generative widget based on AI response type
// ============================================================

enum class GenWidgetType {
    Text, List, Toggle, Form, Button, Divider, Image
}

data class GenWidgetItem(
    val type: GenWidgetType,
    val title: String?,
    val value: String?,
    val options: List<String> = emptyList(),
    val isSelected: Boolean = false,
    val onToggle: (() -> Unit)? = null,
    val onClick: (() -> Unit)? = null
)

@Composable
fun GenWidget(
    items: List<GenWidgetItem>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth()
    ) {
        items.forEachIndexed { index, item ->
            when (item.type) {
                GenWidgetType.Text -> {
                    if (item.value != null) {
                        Text(
                            text = item.value,
                            color = AG_TextPrimary,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
                GenWidgetType.List -> {
                    if (item.title != null) {
                        Text(
                            text = item.title,
                            color = AG_TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                        )
                    }
                    item.options.forEachIndexed { optIndex, option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = { })
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "• $option",
                                color = AG_TextPrimary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
                GenWidgetType.Toggle -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(AG_BgSurfaceSoft)
                            .border(1.dp, AG_Border, RoundedCornerShape(20.dp))
                            .clickable(onClick = { item.onToggle?.invoke() })
                    ) {
                        Text(
                            text = item.title ?: "Toggle",
                            color = AG_TextPrimary,
                            fontSize = 14.sp
                        )
                        androidx.compose.material3.Switch(
                            checked = item.isSelected,
                            onCheckedChange = { item.onToggle?.invoke() },
                            colors = androidx.compose.material3.SwitchDefaults.colors(
                                checkedThumbColor = if (item.isSelected) AG_AccentCyan else AG_TextMuted,
                                uncheckedThumbColor = if (item.isSelected) AG_TextMuted else AG_TextMuted.copy(alpha = 0.5f),
                                checkedTrackColor = if (item.isSelected) AG_AccentCyan.copy(alpha = 0.5f) else AG_TextMuted.copy(alpha = 0.3f),
                                uncheckedTrackColor = AG_TextMuted.copy(alpha = 0.3f)
                            )
                        )
                    }
                }
                GenWidgetType.Button -> {
                    androidx.compose.material3.Button(
                        onClick = { item.onClick?.invoke() },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(999.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = AG_AccentCyan,
                            contentColor = AG_TextOnAccent
                        )
                    ) {
                        Text(text = item.title ?: "Action", color = AG_TextOnAccent, fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    }
                }
                GenWidgetType.Divider -> {
                    androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(AG_Border.copy(alpha = 0.3f))
                    )
                    androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(8.dp))
                }
                GenWidgetType.Image -> {
                    // Placeholder for image rendering
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(AG_BgSurfaceSoft)
                            .border(1.dp, AG_Border, RoundedCornerShape(20.dp))
                    ) {
                        Text(
                            text = "🖼 Image placeholder",
                            color = AG_TextMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
                GenWidgetType.Form -> {
                    // Form placeholder — render as text field list
                    if (item.title != null) {
                        Text(
                            text = item.title,
                            color = AG_TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                        )
                    }
                    if (item.value != null) {
                        Text(
                            text = item.value,
                            color = AG_TextPrimary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (index < items.size - 1) {
                GenWidgetType.Divider // Add divider between items
            }
        }
    }
}
