package com.alam.phoneagent.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.phoneagent.ui.theme.AccentCyan
import com.alam.phoneagent.ui.theme.AccentIndigo
import com.alam.phoneagent.ui.theme.GlassBorder
import com.alam.phoneagent.ui.theme.GlassSurface
import com.alam.phoneagent.ui.theme.GlassSurfaceSoft
import com.alam.phoneagent.ui.theme.TextMuted
import com.alam.phoneagent.ui.theme.TextPrimary

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color = GlassBorder,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val clickMod = if (onClick != null) modifier.clickable { onClick() } else modifier
    Surface(
        modifier = clickMod,
        shape = RoundedCornerShape(20.dp),
        color = GlassSurfaceSoft,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Box(modifier = Modifier.padding(contentPadding)) {
            content()
        }
    }
}

@Composable
fun GlassToggleChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Text(
        text = label,
        color = if (selected) Color.White else TextMuted,
        fontSize = 11.5.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) accent.copy(alpha = 0.24f) else GlassSurface)
            .border(
                1.dp,
                if (selected) accent.copy(alpha = 0.72f) else GlassBorder,
                RoundedCornerShape(999.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

@Composable
fun StatusPill(text: String, color: Color, onClick: (() -> Unit)? = null) {
    val base = Modifier
        .clip(RoundedCornerShape(999.dp))
        .background(color.copy(alpha = 0.14f))
        .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
    val mod = if (onClick != null) base.clickable { onClick() } else base
    Text(
        text = text,
        color = color,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        modifier = mod.padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

@Composable
fun glassFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = AccentCyan,
    unfocusedBorderColor = GlassBorder,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = AccentCyan
)

@Composable
fun FloatingGlassNavDock(
    selectedTab: Int,
    onSelect: (Int) -> Unit
) {
    val items = listOf(
        "Agent" to "✦",
        "Routines" to "↺",
        "Models" to "⚡",
        "Control" to "⚙"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .background(GlassSurface)
                .border(1.dp, GlassBorder, RoundedCornerShape(999.dp))
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { idx, (label, icon) ->
                val active = selectedTab == idx
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (active) {
                                Brush.horizontalGradient(
                                    listOf(AccentIndigo.copy(alpha = 0.48f), AccentCyan.copy(alpha = 0.36f))
                                )
                            } else {
                                Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                            }
                        )
                        .clickable { onSelect(idx) }
                        .padding(vertical = 9.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(icon, fontSize = 12.5.sp, color = if (active) Color.White else TextMuted)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        label,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) Color.White else TextMuted
                    )
                }
            }
        }
    }
}
