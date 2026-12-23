package com.alam.phoneagent.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Icons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.PaddingValues

val AG_TextPrimary = Color(0xFFF8FAFC)
val AG_TextSecondary = Color(0xFFCBD5E1)
val AG_TextMuted = Color(0xFF94A3B8)
val AG_AccentCyan = Color(0xFF06B6D4)
val AG_SafeGreen = Color(0xFF10B981)
val AG_StopRed = Color(0xFFEF4444)
val AG_WarnAmber = Color(0xFFF59E0B)
val AG_InfoBlue = Color(0xFF3B82F6)
val AG_CardDark = Color(0xFF0F172A)
val AG_BgDark = Color(0xFF02040A)
val AG_Border = Color(0xFF1E293B)
val AG_ChatUserBubble = Color(0xFF1E293B)
val AG_ChatAssistantBubble = Color(0xFF0F172A)
val AG_ChatUserBorder = Color(0xFF06B6D4)
val AG_ChatAssistantBorder = Color(0xFF1E293B)
val AG_ChatTimestamp = Color(0xFF94A3B8)
val AG_TextOnAccent = Color.Black

// ============================================================
// ChatBubble — Message bubble for user or assistant
// ============================================================

@Composable
fun ChatBubble(
    message: String,
    isUser: Boolean = false,
    timestamp: String = "",
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val bubbleColor = if (isUser) AG_ChatUserBubble else AG_ChatAssistantBubble
    val borderColor = if (isUser) AG_ChatUserBorder else AG_ChatAssistantBorder
    val textColor = if (isUser) Color.White else AG_TextPrimary
    val align = if (isUser) Alignment.End else Alignment.Start
    val horizPadding = if (isUser) 60.dp else 20.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizPadding, vertical = 6.dp),
        contentAlignment = align
    ) {
        Column(
            modifier = Modifier
                .background(bubbleColor)
                .border(1.dp, borderColor, RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .clickable(onClick = onClick)
        ) {
            Text(
                text = message,
                color = textColor,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
            )
            if (timestamp.isNotEmpty()) {
                Text(
                    text = timestamp,
                    color = AG_ChatTimestamp,
                    fontSize = 10.sp,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}

// ============================================================
// SlashCommandBar — /command input with suggestions
// ============================================================

@Composable
fun SlashCommandBar(
    command: String,
    onCommandChange: (String) -> Unit,
    onExecute: (String) -> Unit,
    suggestions: List<String> = listOf("/routine", "/stop", "/status", "/models", "/control", "/clear"),
    modifier: Modifier = Modifier
) {
    var showSuggestions by remember { mutableStateOf(command.startsWith("/")) }
    var filteredSuggestions by remember { mutableStateOf<List<String>>(suggestions) }

    // Simple filtering: show suggestions that start with the typed prefix
    val prefix = command.removePrefix("/")
    if (command.startsWith("/")) {
        filteredSuggestions = suggestions.filter { it.contains(prefix, ignoreCase = true) }
        showSuggestions = true
    } else {
        showSuggestions = false
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0A0F1E))
                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(999.dp))
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            Text(
                text = "/",
                color = AG_AccentCyan,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp, top = 4.dp)
            )
            OutlinedTextField(
                value = command,
                onValueChange = onCommandChange,
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 2.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = AG_TextPrimary,
                    unfocusedTextColor = AG_TextPrimary,
                    cursorColor = AG_AccentCyan
                ),
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontSize = 15.sp,
                    color = AG_TextPrimary
                ),
                singleLine = true,
                label = { },
                placeholder = { },
                leadingIcon = { },
                trailingIcon = {
                    IconButton(
                        onClick = { onExecute(command) },
                        enabled = command.isNotBlank()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Send,
                            contentDescription = "Send command",
                            tint = if (command.isNotBlank()) AG_AccentCyan else AG_TextMuted
                        )
                    }
                }
            )
        }

        if (showSuggestions && filteredSuggestions.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AG_CardDark.copy(alpha = 0.9f))
                    .border(1.dp, AG_Border, RoundedCornerShape(20.dp))
                    .padding(horizontal = 4.dp)
            ) {
                filteredSuggestions.take(5).forEach { suggestion: String ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onCommandChange(suggestion)
                                showSuggestions = false
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = suggestion,
                            color = AG_TextPrimary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

// ============================================================
// ActionCard — Rich action card with icon, title, description, buttons
// ============================================================

@Composable
fun ActionCard(
    icon: String,
    title: String,
    description: String,
    accent: Color = AG_AccentCyan,
    primaryAction: (() -> Unit)? = null,
    secondaryAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(AG_CardDark)
            .border(2.dp, accent, RoundedCornerShape(20.dp))
            .padding(horizontal = 4.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = icon,
                    fontSize = 20.sp,
                    color = accent
                )
                if (primaryAction != null || secondaryAction != null) {
                    Row(
                        modifier = Modifier,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (secondaryAction != null) {
                            TextButton(
                                onClick = secondaryAction,
                                colors = androidx.compose.material3.TextButtonDefaults.textButtonColors(
                                    contentColor = AG_TextMuted
                                )
                            ) {
                                Text(text = "More", color = AG_TextMuted, fontSize = 12.sp)
                            }
                        }
                        if (primaryAction != null) {
                            Button(
                                onClick = primaryAction,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent,
                                    contentColor = AG_TextOnAccent
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(text = "Go", color = AG_TextOnAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = title,
                color = AG_TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth()
            )

            if (description.isNotEmpty()) {
                androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    color = AG_TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

// ============================================================
// StatusCard — PASSED/FAILED integrity status with color indicators
// ============================================================

@Composable
fun StatusCard(
    label: String,
    status: String, // "PASSED", "FAILED", "WARNING", "PENDING"
    detail: String = "",
    modifier: Modifier = Modifier
) {
    val (statusColor, glowColor) = when (status.uppercase()) {
        "PASSED" -> Pair(AG_SafeGreen, AG_SafeGreen.copy(alpha = 0.3f))
        "FAILED" -> Pair(AG_StopRed, AG_StopRed.copy(alpha = 0.3f))
        "WARNING" -> Pair(AG_WarnAmber, AG_WarnAmber.copy(alpha = 0.3f))
        "PENDING" -> Pair(AG_InfoBlue, AG_InfoBlue.copy(alpha = 0.3f))
        else -> Pair(AG_TextMuted, AG_TextMuted.copy(alpha = 0.3f))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(AG_CardDark)
            .border(2.dp, statusColor, RoundedCornerShape(20.dp))
            .padding(horizontal = 4.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = label,
                        color = AG_TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = status,
                        color = statusColor,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(statusColor)
                        .clip(RoundedCornerShape(5.dp))
                )
            }

            if (detail.isNotEmpty()) {
                androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = detail,
                    color = AG_TextMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}