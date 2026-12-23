package com.alam.phoneagent.ui

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import com.alam.phoneagent.PhoneAgentApp

// ============================================================
// Simple Antigravity Theme Colors
// ============================================================
val AG_BgDark = Color(0xFF02040A)
val AG_CardDark = Color(0xFF0F172A)
val AG_TextPrimary = Color(0xFFF8FAFC)
val AG_TextSecondary = Color(0xFFCBD5E1)
val AG_TextMuted = Color(0xFF94A3B8)
val AG_AccentCyan = Color(0xFF06B6D4)
val AG_SafeGreen = Color(0xFF10B981)
val AG_StopRed = Color(0xFFEF4444)
val AG_WarnAmber = Color(0xFFF59E0B)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = applicationContext as PhoneAgentApp
        setContent {
            AntigravityTheme {
                AntigravityRoot(app)
            }
        }
    }
}

@Composable
fun AntigravityTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = androidx.compose.material3.darkColorScheme(
            primary = AG_AccentCyan,
            background = AG_BgDark,
            surface = AG_CardDark,
            onPrimary = Color.Black,
            onBackground = AG_TextPrimary,
            onSurface = AG_TextPrimary,
        ),
        content = content
    )
}

@Composable
private fun AntigravityRoot(app: PhoneAgentApp) {
    val context = LocalContext.current
    val voice by app.voiceController.state.collectAsState()
    val agent by app.agentLoop.uiState.collectAsState()

    val keepAwake = agent.keepScreenAwake && (voice.liveSessionActive || voice.isListening || agent.isRunning)
    LaunchedEffect(keepAwake) {
        val window = (context as? ComponentActivity)?.window ?: return@LaunchedEffect
        if (keepAwake) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    var chatInput by remember { mutableStateOf<String>("") }
    var messages by remember { mutableStateListOf<ChatMessage>() }
    var showSidebar by remember { mutableStateOf<Boolean>(false) }
    var selectedSidebarItem by remember { mutableStateOf<Int>(0) }

    LaunchedEffect(Unit) {
        if (messages.isEmpty()) {
            messages.add(
                ChatMessage(
                    id = "welcome",
                    text = "नमस्ते! मैं Phone Agent हूँ। आप क्या ऑटोमेशन करना चाहेंगे?",
                    isUser = false,
                    timestamp = java.time.LocalTime.now().toString()
                )
            )
        }
    }

    Box(
        modifier = Modifier.fillMaxSize().background(AG_BgDark)
    ) {
        if (showSidebar) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.7f)
                    .fillMaxHeight()
                    .background(AG_CardDark)
                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(20.dp))
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                contentAlignment = Alignment.TopStart
            ) {
                SidebarMenu(
                    selectedItem = selectedSidebarItem,
                    onItemClick = { index ->
                        selectedSidebarItem = index
                        showSidebar = false
                    },
                    onClose = { showSidebar = false }
                )
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .statusBarsPadding()
            ) {
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "☰",
                        color = AG_TextPrimary,
                        fontSize = 24.sp,
                        modifier = Modifier.clickable { showSidebar = true }
                    )

                    Column {
                        Text(
                            text = "Phone Agent",
                            color = AG_TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                        )
                        Text(
                            text = if (agent.isRunning) "Active • ${agent.statusText}" else "Ready",
                            color = if (agent.isRunning) AG_AccentCyan else AG_TextMuted,
                            fontSize = 12.sp
                        )
                    }

                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (voice.isListening) "● Listening" else "○ Idle",
                            color = if (voice.isListening) AG_AccentCyan else AG_TextMuted,
                            fontSize = 12.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                        )
                        if (agent.pendingConfirmation != null) {
                            Text(
                                text = "⚠ Confirm",
                                color = AG_WarnAmber,
                                fontSize = 12.sp,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    ChatBubble(
                        message = msg.text,
                        isUser = msg.isUser,
                        timestamp = msg.timestamp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (agent.pendingConfirmation != null) {
                CountdownAlertCard(
                    title = "सुरक्षा पुष्टि (Safety Confirmation)",
                    message = agent.pendingConfirmation?.description ?: "कृपया इस कार्रवाई की पुष्टि करें।",
                    secondsLeft = ((agent.pendingConfirmation?.expiresAtMs ?: 0) - System.currentTimeMillis()) / 1000,
                    onAllow = { app.agentLoop.approvePending(true) },
                    onDeny = { app.agentLoop.approvePending(false) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            SlashCommandBar(
                command = chatInput,
                onCommandChange = { chatInput = it },
                onExecute = { cmd ->
                    if (cmd.isNotBlank()) {
                        messages.add(ChatMessage(cmd, isUser = true, timestamp = java.time.LocalTime.now().toString()))
                        chatInput = ""
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .navigationBarsPadding()
                    .imePadding()
            )
        }
    }
}

@Composable
private fun ChatBubble(
    message: String,
    isUser: Boolean = false,
    timestamp: String = "",
    modifier: Modifier = Modifier
) {
    val bubbleColor = if (isUser) Color(0xFF1E293B) else AG_CardDark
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
                .border(1.dp, if (isUser) AG_AccentCyan else Color(0xFF1E293B), RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .clickable(onClick = null)
        ) {
            Text(
                text = message,
                color = textColor,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
            )
            if (timestamp.isNotEmpty()) {
                Text(
                    text = timestamp,
                    color = AG_TextMuted,
                    fontSize = 10.sp,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}

@Composable
private fun SlashCommandBar(
    command: String,
    onCommandChange: (String) -> Unit,
    onExecute: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        androidx.compose.foundation.layout.Row(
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
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp, top = 4.dp)
            )
            androidx.compose.material3.OutlinedTextField(
                value = command,
                onValueChange = onCommandChange,
                modifier = Modifier.weight(1f).padding(top = 2.dp),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = AG_TextPrimary,
                    unfocusedTextColor = AG_TextPrimary,
                    cursorColor = AG_AccentCyan
                ),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 15.sp, color = AG_TextPrimary),
                singleLine = true,
                label = { },
                placeholder = { },
                leadingIcon = { },
                trailingIcon = {
                    androidx.compose.material3.IconButton(
                        onClick = { onExecute(command) },
                        enabled = command.isNotBlank()
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = androidx.compose.material3.Icons.Default.Send,
                            contentDescription = "Send command",
                            tint = if (command.isNotBlank()) AG_AccentCyan else AG_TextMuted
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun CountdownAlertCard(
    title: String,
    message: String,
    secondsLeft: Long,
    onAllow: (() -> Unit)? = null,
    onDeny: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(AG_CardDark)
            .border(1.dp, AG_WarnAmber.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            .padding(horizontal = 4.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp).fillMaxWidth()
        ) {
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(text = "⏳", color = AG_WarnAmber, fontSize = 20.sp)
                    Column {
                        Text(text = title, color = AG_TextPrimary, fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        Text(text = "Auto-denies in ${secondsLeft}s", color = AG_WarnAmber, fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    }
                }
            }
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(8.dp))
            Text(text = message, color = AG_TextSecondary, fontSize = 13.sp)
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(12.dp))
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                androidx.compose.material3.Button(
                    onClick = { onDeny?.invoke() },
                    shape = RoundedCornerShape(999.dp),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF0A0F1E),
                        contentColor = AG_TextMuted
                    ),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(text = "Deny", color = AG_TextMuted, fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                }
                androidx.compose.material3.Button(
                    onClick = { onAllow?.invoke() },
                    shape = RoundedCornerShape(999.dp),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = AG_WarnAmber,
                        contentColor = Color.Black
                    ),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(text = "Allow", color = Color.Black, fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SidebarMenu(
    selectedItem: Int,
    onItemClick: (Int) -> Unit,
    onClose: () -> Unit
) {
    val items = listOf(
        "Agent" to "✦",
        "Routines" to "↺",
        "Models" to "⚡",
        "Control" to "⚙",
        "Integrity" to "🔒"
    )

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        TextButton(onClick = onClose) {
            Text(text = "Close", color = AG_TextMuted, fontSize = 12.sp)
        }
        androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "Navigation",
            color = AG_TextMuted,
            fontSize = 11.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        items.forEachIndexed { index, (label, icon) ->
            val isSelected = selectedItem == index
            androidx.compose.foundation.layout.Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onItemClick(index) }
                    .padding(vertical = 10.dp)
                    .background(if (isSelected) AG_AccentCyan.copy(alpha = 0.24f) else Color.Transparent)
                    .border(if (isSelected) 1.dp else 0.dp, AG_AccentCyan, RoundedCornerShape(999.dp))
            ) {
                Text(text = icon, fontSize = 20.sp, color = if (isSelected) Color.White else AG_TextMuted)
                Text(
                    text = label,
                    color = if (isSelected) Color.White else AG_TextSecondary,
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal,
                    modifier = Modifier.padding(start = 12.dp)
                )
            }
        }
    }
}

data class ChatMessage(
    val id: String,
    val text: String,
    val isUser: Boolean,
    val timestamp: String
)
