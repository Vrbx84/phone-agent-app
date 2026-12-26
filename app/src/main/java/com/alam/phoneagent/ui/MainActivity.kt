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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.phoneagent.PhoneAgentApp
import com.alam.phoneagent.mcp.McpServerService
import com.alam.phoneagent.ui.tabs.ControlTab
import com.alam.phoneagent.ui.tabs.ModelsTab
import com.alam.phoneagent.ui.tabs.RoutinesTab
import com.alam.phoneagent.ui.theme.AG_AccentCyan
import com.alam.phoneagent.ui.theme.AG_BgDark
import com.alam.phoneagent.ui.theme.AG_CardDark
import com.alam.phoneagent.ui.theme.AG_SafeGreen
import com.alam.phoneagent.ui.theme.AG_TextMuted
import com.alam.phoneagent.ui.theme.AG_TextPrimary
import com.alam.phoneagent.ui.theme.AG_TextSecondary
import com.alam.phoneagent.ui.theme.AG_WarnAmber
import com.alam.phoneagent.ui.theme.AntigravityTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = applicationContext as PhoneAgentApp
        if (app.mcpConfigStore.autoStart.value && !app.mcpConfigStore.serverState.value.isRunning) {
            runCatching { McpServerService.start(this) }
        }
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
    val mcpState by app.mcpConfigStore.serverState.collectAsState()

    val keepAwake = agent.keepScreenAwake && (voice.liveSessionActive || voice.isListening || agent.isRunning)
    LaunchedEffect(keepAwake) {
        val window = (context as? ComponentActivity)?.window ?: return@LaunchedEffect
        if (keepAwake) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    var chatInput by remember { mutableStateOf("") }
    val messages = remember { mutableStateListOf<ChatMessage>() }
    var showSidebar by remember { mutableStateOf(false) }
    var selectedSidebarItem by remember { mutableIntStateOf(0) }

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
        modifier = Modifier
            .fillMaxSize()
            .background(AG_BgDark)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "☰",
                    color = AG_TextPrimary,
                    fontSize = 24.sp,
                    modifier = Modifier.clickable { showSidebar = true }
                )

                Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        text = when (selectedSidebarItem) {
                            1 -> "Routines"
                            2 -> "Models"
                            3 -> "Control & MCP"
                            else -> "Phone Agent"
                        },
                        color = AG_TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (agent.isRunning) "Active • ${agent.statusText}" else "Ready",
                        color = if (agent.isRunning) AG_AccentCyan else AG_TextMuted,
                        fontSize = 12.sp
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (mcpState.isRunning) "● MCP" else "○ MCP",
                        color = if (mcpState.isRunning) AG_SafeGreen else AG_TextMuted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .border(
                                1.dp,
                                if (mcpState.isRunning) AG_SafeGreen.copy(alpha = 0.6f) else Color(0xFF1E293B),
                                RoundedCornerShape(999.dp)
                            )
                            .clickable { selectedSidebarItem = 3 }
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                    Text(
                        text = if (voice.isListening) "● Mic" else "○ Idle",
                        color = if (voice.isListening) AG_AccentCyan else AG_TextMuted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Main screen content
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedSidebarItem) {
                    1 -> RoutinesTab(app, onJumpToAgent = { selectedSidebarItem = 0 })
                    2 -> ModelsTab(app)
                    3 -> ControlTab(app)
                    else -> {
                        Column(modifier = Modifier.fillMaxSize()) {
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

                            val pending = agent.pendingConfirmation
                            if (pending != null) {
                                val secsLeft = ((pending.expiresAtMs - System.currentTimeMillis()) / 1000L)
                                    .coerceAtLeast(0L)
                                CountdownAlertCard(
                                    title = "सुरक्षा पुष्टि (Safety Confirmation)",
                                    message = pending.actionDescription.ifBlank { "कृपया इस कार्रवाई की पुष्टि करें।" },
                                    secondsLeft = secsLeft,
                                    onAllow = { app.agentLoop.approvePending(true) },
                                    onDeny = { app.agentLoop.approvePending(false) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }

                            SlashCommandBar(
                                command = chatInput,
                                onCommandChange = { chatInput = it },
                                onExecute = { cmd ->
                                    if (cmd.isNotBlank()) {
                                        messages.add(
                                            ChatMessage(
                                                id = "user-${System.currentTimeMillis()}",
                                                text = cmd,
                                                isUser = true,
                                                timestamp = java.time.LocalTime.now().toString()
                                            )
                                        )
                                        chatInput = ""
                                        app.agentLoop.start(cmd)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .imePadding()
                            )
                        }
                    }
                }
            }
        }

        // Sidebar overlay (rendered above main content so tapping outside closes it)
        if (showSidebar) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable { showSidebar = false }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .fillMaxHeight()
                        .background(AG_CardDark)
                        .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp))
                        .padding(horizontal = 4.dp, vertical = 8.dp)
                        .clickable(enabled = false) {},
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
    val align = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    val horizPadding = if (isUser) 48.dp else 8.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizPadding, vertical = 6.dp),
        contentAlignment = align
    ) {
        Column(
            modifier = Modifier
                .background(bubbleColor, RoundedCornerShape(20.dp))
                .border(1.dp, if (isUser) AG_AccentCyan else Color(0xFF1E293B), RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp)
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
fun SlashCommandBar(
    command: String,
    onCommandChange: (String) -> Unit,
    onExecute: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0A0F1E), RoundedCornerShape(999.dp))
                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(999.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "/",
                color = AG_AccentCyan,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp)
            )
            OutlinedTextField(
                value = command,
                onValueChange = onCommandChange,
                modifier = Modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = AG_TextPrimary,
                    unfocusedTextColor = AG_TextPrimary,
                    cursorColor = AG_AccentCyan
                ),
                textStyle = TextStyle(fontSize = 15.sp, color = AG_TextPrimary),
                singleLine = true,
                placeholder = { Text("Ask Phone Agent...", color = AG_TextMuted, fontSize = 14.sp) },
                trailingIcon = {
                    IconButton(
                        onClick = { onExecute(command) },
                        enabled = command.isNotBlank()
                    ) {
                        Text(
                            text = "➤",
                            color = if (command.isNotBlank()) AG_AccentCyan else AG_TextMuted,
                            fontSize = 18.sp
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
            .background(AG_CardDark, RoundedCornerShape(20.dp))
            .border(1.dp, AG_WarnAmber.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            .padding(horizontal = 4.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(text = "⏳", color = AG_WarnAmber, fontSize = 20.sp)
                Column {
                    Text(text = title, color = AG_TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Auto-denies in ${secondsLeft}s",
                        color = AG_WarnAmber,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = message, color = AG_TextSecondary, fontSize = 13.sp)
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onDeny?.invoke() },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF0A0F1E),
                        contentColor = AG_TextMuted
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(text = "Deny", color = AG_TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { onAllow?.invoke() },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AG_WarnAmber,
                        contentColor = Color.Black
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(text = "Allow", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
        "Control & MCP" to "⚙"
    )

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        TextButton(onClick = onClose) {
            Text(text = "Close", color = AG_TextMuted, fontSize = 12.sp)
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Navigation",
            color = AG_TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        items.forEachIndexed { index, (label, icon) ->
            val isSelected = selectedItem == index
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isSelected) AG_AccentCyan.copy(alpha = 0.24f) else Color.Transparent)
                    .border(
                        if (isSelected) 1.dp else 0.dp,
                        if (isSelected) AG_AccentCyan else Color.Transparent,
                        RoundedCornerShape(999.dp)
                    )
                    .clickable { onItemClick(index) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = icon, fontSize = 18.sp, color = if (isSelected) Color.White else AG_TextMuted)
                Text(
                    text = label,
                    color = if (isSelected) Color.White else AG_TextSecondary,
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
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
