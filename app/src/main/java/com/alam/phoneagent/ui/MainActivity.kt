package com.alam.phoneagent.ui

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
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
import com.alam.phoneagent.ui.components.*
import com.alam.phoneagent.ui.theme.AntigravityTheme
import com.alam.phoneagent.ui.theme.AG_AccentCyan
import com.alam.phoneagent.ui.theme.AG_BgDark
import com.alam.phoneagent.ui.theme.AG_TextMuted
import com.alam.phoneagent.ui.theme.AG_TextPrimary
import com.alam.phoneagent.ui.theme.AG_WarnAmber
import com.alam.phoneagent.ui.theme.AG_TextSecondary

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
private fun AntigravityRoot(app: PhoneAgentApp) {
    val context = LocalContext.current
    val voice by app.voiceController.state.collectAsState()
    val agent by app.agentLoop.uiState.collectAsState()

    // Keep screen awake
    val keepAwake = agent.keepScreenAwake && (voice.liveSessionActive || voice.isListening || agent.isRunning)
    LaunchedEffect(keepAwake) {
        val window = (context as? ComponentActivity)?.window ?: return@LaunchedEffect
        if (keepAwake) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Chat state
    var chatInput by remember { mutableStateOf<String>("") }
    var messages by remember { mutableStateListOf<ChatMessage>() }
    var showSidebar by remember { mutableStateOf<Boolean>(false) }
    var selectedSidebarItem by remember { mutableStateOf<Int>(0) }

    // Initialize with welcome message
    LaunchedEffect(Unit) {
        if (messages.isEmpty()) {
            messages.add(
                ChatMessage(
                    id = "welcome",
                    text = "नमस्ते! मैं Phone Agent हूँ। आप क्या ऑटोमेशन करना चाहेंगे? आप /routine, /stop, /status, /models या /control कमांड का उपयोग कर सकते हैं।",
                    isUser = false,
                    timestamp = java.time.LocalTime.now().toString()
                )
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AG_BgDark)
    ) {
        // Sidebar (slide-in)
        if (showSidebar) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.7f)
                    .fillMaxHeight()
                    .antigravityCard()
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

        // Main content - Chat-first layout
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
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
                    // Menu button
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

                    // Status pills
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusPill(
                            text = if (voice.isListening) "Listening" else "Idle",
                            color = if (voice.isListening) AG_AccentCyan else AG_TextMuted
                        )
                        if (agent.pendingConfirmation != null) {
                            StatusPill(
                                text = "⚠ Confirm",
                                color = AG_WarnAmber
                            )
                        }
                    }
                }
            }

            // Chat area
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

            // Generative widget area (dynamic, based on AI response)
            if (agent.pendingConfirmation != null) {
                CountdownAlertCard(
                    title = "सुरक्षा पुष्टि (Safety Confirmation)",
                    message = agent.pendingConfirmation?.description ?: "कृपया इस कार्रवाई की पुष्टि करें।",
                    secondsLeft = ((agent.pendingConfirmation?.expiresAtMs ?: 0) - System.currentTimeMillis()) / 1000,
                    onAllow = {
                        app.agentLoop.approvePending(true)
                    },
                    onDeny = {
                        app.agentLoop.approvePending(false)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            // Slash command bar
            SlashCommandBar(
                command = chatInput,
                onCommandChange = { chatInput = it },
                onExecute = { cmd ->
                    if (cmd.isNotBlank()) {
                        messages.add(ChatMessage(cmd, isUser = true, timestamp = java.time.LocalTime.now().toString()))
                        chatInput = ""
                        // TODO: Send command to agent loop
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

// ============================================================
// SidebarMenu — Navigation sidebar
// ============================================================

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
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        androidx.compose.material3.TextButton(onClick = onClose) {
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onItemClick(index) }
                    .padding(vertical = 10.dp)
                    .antigravityCard(accent = AG_AccentCyan, selected = isSelected)
            ) {
                Text(
                    text = icon,
                    fontSize = 20.sp,
                    color = if (isSelected) Color.White else AG_TextMuted
                )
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

// ============================================================
// ChatMessage data class
// ============================================================

data class ChatMessage(
    val id: String,
    val text: String,
    val isUser: Boolean,
    val timestamp: String
)
