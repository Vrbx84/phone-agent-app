package com.alam.phoneagent.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.alam.phoneagent.PhoneAgentApp
import com.alam.phoneagent.accessibility.AgentAccessibilityService
import com.alam.phoneagent.agent.AgentMode
import com.alam.phoneagent.agent.LogKind
import com.alam.phoneagent.llm.ApiProviderProfile
import com.alam.phoneagent.llm.ProviderPreset
import com.alam.phoneagent.llm.ProviderPresets
import com.alam.phoneagent.llm.ProviderProtocol
import com.alam.phoneagent.overlay.FloatingBubbleService
import com.alam.phoneagent.ui.components.OrbVisualState
import com.alam.phoneagent.ui.components.SkydiveOrb
import com.alam.phoneagent.ui.theme.AccentBlue
import com.alam.phoneagent.ui.theme.AccentCyan
import com.alam.phoneagent.ui.theme.AccentIndigo
import com.alam.phoneagent.ui.theme.AccentViolet
import com.alam.phoneagent.ui.theme.BgDark
import com.alam.phoneagent.ui.theme.BgMid
import com.alam.phoneagent.ui.theme.CardDark
import com.alam.phoneagent.ui.theme.GlassBorder
import com.alam.phoneagent.ui.theme.GlassSurface
import com.alam.phoneagent.ui.theme.GlassSurfaceSoft
import com.alam.phoneagent.ui.theme.PhoneAgentTheme
import com.alam.phoneagent.ui.theme.SafeGreen
import com.alam.phoneagent.ui.theme.StopRed
import com.alam.phoneagent.ui.theme.TextMuted
import com.alam.phoneagent.ui.theme.TextPrimary
import com.alam.phoneagent.ui.theme.WarnAmber
import com.alam.phoneagent.voice.VoiceMode
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = applicationContext as PhoneAgentApp
        setContent {
            PhoneAgentTheme {
                PhoneAgentRoot(app)
            }
        }
    }
}

@Composable
private fun PhoneAgentRoot(app: PhoneAgentApp) {
    var selectedTab by remember { mutableIntStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(BgDark, BgMid, BgDark)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Subtle ambient cosmic glow in upper background
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            AccentIndigo.copy(alpha = 0.16f),
                            AccentCyan.copy(alpha = 0.06f),
                            Color.Transparent
                        ),
                        radius = 650f
                    )
                )
        )

        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (selectedTab) {
                    0 -> AgentTab(app = app, onOpenModels = { selectedTab = 1 }, onOpenSetup = { selectedTab = 3 })
                    1 -> ModelsTab(app = app)
                    2 -> SafetyTab(app = app)
                    3 -> SetupTab(app = app)
                }
            }

            // Floating Frosted Glass Dock Pill
            FloatingGlassNavDock(
                selectedTab = selectedTab,
                onSelect = { selectedTab = it }
            )
        }
    }
}

@Composable
private fun FloatingGlassNavDock(
    selectedTab: Int,
    onSelect: (Int) -> Unit
) {
    val items = listOf(
        "Agent" to "✦",
        "Models" to "⚡",
        "Safety" to "🛡",
        "Setup" to "⚙"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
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
                                    listOf(AccentIndigo.copy(alpha = 0.45f), AccentCyan.copy(alpha = 0.35f))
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
                    Text(icon, fontSize = 13.sp, color = if (active) Color.White else TextMuted)
                    Spacer(Modifier.width(5.dp))
                    Text(
                        label,
                        fontSize = 11.5.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) Color.White else TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassCard(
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
private fun AgentTab(
    app: PhoneAgentApp,
    onOpenModels: () -> Unit,
    onOpenSetup: () -> Unit
) {
    val state by app.agentLoop.uiState.collectAsState()
    val voice by app.voiceController.state.collectAsState()
    val profiles by app.providerRepository.profiles.collectAsState()
    val activeId by app.providerRepository.activeId.collectAsState()
    val a11yOn by AgentAccessibilityService.isConnected.collectAsState()
    val bubbleOn by FloatingBubbleService.isRunning.collectAsState()
    val context = LocalContext.current

    val activeProfile = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
    val hasKey = activeProfile != null && app.providerRepository.hasApiKey(activeProfile.id)

    var command by remember { mutableStateOf("") }
    var steerText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            app.voiceController.toggleListening()
        }
    }

    fun triggerVoice() {
        if (app.voiceController.hasAudioPermission()) {
            app.voiceController.toggleListening()
        } else {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(state.logs.size) {
        if (state.logs.isNotEmpty()) {
            listState.animateScrollToItem(state.logs.lastIndex)
        }
    }

    val orbState = when {
        state.pendingConfirmation != null -> OrbVisualState.SAFETY_WAIT
        voice.isListening -> OrbVisualState.LISTENING
        voice.isSpeaking -> OrbVisualState.SPEAKING
        state.isRunning && state.mode == AgentMode.SHOW -> OrbVisualState.SHOW_GUIDE
        state.isRunning -> OrbVisualState.THINKING
        voice.liveSessionActive -> OrbVisualState.LIVE_IDLE
        state.pausedReason.isNotBlank() -> OrbVisualState.SAFETY_WAIT
        voice.errorText.isNotBlank() -> OrbVisualState.ERROR
        else -> OrbVisualState.IDLE
    }

    val orbCaption = when {
        state.pendingConfirmation != null -> "बोलें \"हाँ\" या \"नहीं\""
        voice.isListening && voice.partialText.isNotBlank() -> "“${voice.partialText}”"
        voice.isListening -> if (voice.mode == VoiceMode.LIVE) "लाइव सुन रहा हूँ…" else "बोलिए…"
        voice.isSpeaking -> "जवाब बोल रहा हूँ…"
        state.isRunning -> "Step ${state.currentStep}/${state.maxSteps} · ${state.mode.shortLabel}"
        voice.liveSessionActive -> "लाइव मोड चालू — कभी भी बोलें"
        voice.errorText.isNotBlank() -> voice.errorText
        else -> if (voice.mode == VoiceMode.LIVE) "लाइव वॉइस चालू करने के लिए टैप करें" else "बोलने के लिए ऑर्ब टैप करें"
    }

    val hasLogs = state.logs.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Minimal Glass Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                voice.isListening -> AccentCyan
                                state.isRunning -> AccentViolet
                                a11yOn -> SafeGreen
                                else -> StopRed
                            }
                        )
                )
                Text(
                    "PhoneAgent",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    letterSpacing = 0.3.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusPill(
                    text = if (voice.speakReplies) "🔊 TTS" else "🔇 Mute",
                    color = if (voice.speakReplies) AccentCyan else TextMuted,
                    onClick = { app.voiceController.setSpeakReplies(!voice.speakReplies) }
                )
                StatusPill(
                    text = if (a11yOn) "A11y ON" else "Setup",
                    color = if (a11yOn) SafeGreen else StopRed,
                    onClick = onOpenSetup
                )
            }
        }

        // Hero Skydive Glowing Orb Section (compact when logs are active)
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SkydiveOrb(
                state = orbState,
                audioLevel = voice.audioLevel,
                size = if (hasLogs) 108.dp else 166.dp,
                onClick = { triggerVoice() }
            )

            Text(
                text = orbCaption,
                color = if (voice.errorText.isNotBlank()) StopRed else TextPrimary,
                fontSize = if (voice.partialText.isNotBlank()) 14.sp else 12.5.sp,
                fontWeight = if (voice.isListening || voice.partialText.isNotBlank()) FontWeight.Medium else FontWeight.Normal,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Spacer(Modifier.height(8.dp))

            // Voice Mode Segmented Glass Pill: Tap | Live
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(GlassSurface)
                    .border(1.dp, GlassBorder, RoundedCornerShape(999.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                VoiceMode.entries.forEach { mode ->
                    val selected = voice.mode == mode
                    Text(
                        text = if (mode == VoiceMode.TAP) "🎙 Tap to Talk" else "◉ Live Mode",
                        color = if (selected) Color.White else TextMuted,
                        fontSize = 11.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (selected) {
                                    if (mode == VoiceMode.LIVE) AccentCyan.copy(alpha = 0.35f)
                                    else AccentIndigo.copy(alpha = 0.45f)
                                } else Color.Transparent
                            )
                            .clickable {
                                app.voiceController.setMode(mode)
                                if (mode == VoiceMode.LIVE && app.voiceController.hasAudioPermission()) {
                                    app.voiceController.toggleListening()
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Active Model + Control Chips Row
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            onClick = onOpenModels
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        activeProfile?.name ?: "No AI model added",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Text(
                        activeProfile?.modelId?.ifBlank { "Tap to pick any model" } ?: "Tap to connect any API",
                        fontSize = 11.sp,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusPill(
                    text = if (hasKey) "KEY OK" else "ADD KEY",
                    color = if (hasKey) SafeGreen else WarnAmber,
                    onClick = onOpenModels
                )
            }
        }

        // Skydive Action Mode Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassToggleChip("⚡ Do", state.mode == AgentMode.DO, AccentBlue) {
                app.agentLoop.setMode(AgentMode.DO)
            }
            GlassToggleChip("◎ Show", state.mode == AgentMode.SHOW, SafeGreen) {
                app.agentLoop.setMode(AgentMode.SHOW)
            }
            GlassToggleChip("📸 Vision", state.useVisionSoM, AccentViolet) {
                app.agentLoop.setUseVisionSoM(!state.useVisionSoM)
            }
            GlassToggleChip(if (bubbleOn) "Bubble ON" else "Bubble", bubbleOn, AccentCyan) {
                if (bubbleOn) {
                    FloatingBubbleService.stop(context)
                } else if (Settings.canDrawOverlays(context)) {
                    FloatingBubbleService.start(context)
                } else {
                    onOpenSetup()
                }
            }
        }

        // Mandatory Safety Gate Confirmation Card
        AnimatedVisibility(visible = state.pendingConfirmation != null) {
            state.pendingConfirmation?.let { pending ->
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = WarnAmber,
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "🛡 Approval Required · ${pending.risk.label}",
                            color = WarnAmber,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(pending.actionDescription, color = TextPrimary, fontSize = 12.sp)
                        Text("App: ${pending.packageName}  (बोलें \"हाँ\" या \"नहीं\")", color = TextMuted, fontSize = 11.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { app.agentLoop.approvePending(false) },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, StopRed)
                            ) { Text("Deny", color = StopRed) }
                            Button(
                                onClick = { app.agentLoop.approvePending(true) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = SafeGreen)
                            ) { Text("Allow", color = Color.Black, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        }

        // Sleek Live Timeline Feed (or quick starter chips when idle)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (!hasLogs) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Try saying or tapping",
                        color = TextMuted,
                        fontSize = 11.5.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "Set alarm 7 AM",
                            "Open YouTube",
                            "Open Settings",
                            "Where is Wi-Fi?"
                        ).forEach { sample ->
                            Text(
                                sample,
                                color = Color(0xFFBAE6FD),
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(GlassSurface)
                                    .border(1.dp, GlassBorder, RoundedCornerShape(999.dp))
                                    .clickable { command = sample }
                                    .padding(horizontal = 13.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            } else {
                GlassCard(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(10.dp)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("LIVE ACTIVITY", fontSize = 10.sp, color = TextMuted, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            Text(
                                "Clear",
                                fontSize = 10.5.sp,
                                color = AccentCyan,
                                modifier = Modifier.clickable { app.agentLoop.clearLogs() }
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(state.logs) { entry ->
                                val dotColor = when (entry.kind) {
                                    LogKind.ACTION -> AccentCyan
                                    LogKind.SAFETY -> WarnAmber
                                    LogKind.ERROR -> StopRed
                                    LogKind.DONE -> SafeGreen
                                    LogKind.INFO -> AccentIndigo
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 5.dp)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Text(
                                        entry.message,
                                        color = if (entry.kind == LogKind.ERROR) StopRed else TextPrimary,
                                        fontSize = 11.5.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        entry.timeText.take(5),
                                        color = TextMuted,
                                        fontSize = 9.5.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Mid-Task Live Steer Input while running
        AnimatedVisibility(visible = state.isRunning) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = steerText,
                    onValueChange = { steerText = it },
                    placeholder = { Text("Steer mid-task (or speak)...", fontSize = 12.sp, color = TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    colors = glassFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        app.agentLoop.steer(steerText)
                        steerText = ""
                    },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentViolet)
                ) { Text("Steer", color = Color.White, fontSize = 12.sp) }
            }
        }

        // Frosted Glass Prompt Bar + Mic + Run / STOP
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .background(GlassSurface)
                .border(1.dp, GlassBorder, RoundedCornerShape(999.dp))
                .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = command,
                onValueChange = { command = it },
                placeholder = { Text("Ask or command...", fontSize = 13.sp, color = TextMuted) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = AccentCyan
                ),
                modifier = Modifier.weight(1f)
            )

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (voice.isListening) AccentCyan else Color(0xFF1E293B))
                    .clickable { triggerVoice() },
                contentAlignment = Alignment.Center
            ) {
                Text(if (voice.isListening) "●" else "🎙", fontSize = 15.sp, color = Color.White)
            }

            if (state.isRunning) {
                Button(
                    onClick = {
                        app.voiceController.stopAll()
                        app.agentLoop.stop("Stopped by user")
                    },
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StopRed)
                ) { Text("STOP", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
            } else {
                Button(
                    onClick = {
                        if (Settings.canDrawOverlays(context) && !bubbleOn) {
                            FloatingBubbleService.start(context)
                        }
                        app.agentLoop.start(command)
                        command = ""
                    },
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                ) { Text("Run", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun GlassToggleChip(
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
            .background(if (selected) accent.copy(alpha = 0.25f) else GlassSurface)
            .border(1.dp, if (selected) accent.copy(alpha = 0.7f) else GlassBorder, RoundedCornerShape(999.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

@Composable
private fun glassFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = AccentCyan,
    unfocusedBorderColor = GlassBorder,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = AccentCyan
)

@Composable
private fun ModelsTab(app: PhoneAgentApp) {
    val profiles by app.providerRepository.profiles.collectAsState()
    val activeId by app.providerRepository.activeId.collectAsState()
    val scope = rememberCoroutineScope()

    var editingProfile by remember { mutableStateOf<ApiProviderProfile?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var testMessage by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("AI Models & APIs", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text("Connect any current or future model", fontSize = 12.sp, color = TextMuted)
            }
            Button(
                onClick = {
                    editingProfile = null
                    showAddDialog = true
                },
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
            ) { Text("+ Add", color = Color.White, fontWeight = FontWeight.SemiBold) }
        }

        if (testMessage.isNotBlank()) {
            GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = AccentCyan.copy(alpha = 0.5f)) {
                Text(testMessage, fontSize = 12.sp, color = TextPrimary)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(profiles, key = { it.id }) { profile ->
                val isActive = profile.id == activeId
                val hasKey = app.providerRepository.hasApiKey(profile.id)

                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (isActive) AccentCyan.copy(alpha = 0.7f) else GlassBorder,
                    onClick = { app.providerRepository.setActive(profile.id) }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${if (isActive) "● " else ""}${profile.name}",
                                    color = if (isActive) AccentCyan else TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    profile.modelId,
                                    color = Color(0xFFBAE6FD),
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            StatusPill(
                                text = if (hasKey) "AES-256" else "No Key",
                                color = if (hasKey) SafeGreen else WarnAmber,
                                onClick = {
                                    editingProfile = profile
                                    showAddDialog = true
                                }
                            )
                        }
                        Text(
                            "${profile.protocol.displayName} · ${profile.baseUrl}",
                            color = TextMuted,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val key = app.providerRepository.getApiKey(profile.id)
                                    testMessage = "Testing ${profile.modelId}..."
                                    scope.launch {
                                        val res = app.llmClient.testConnection(profile, key)
                                        testMessage = res.fold(
                                            onSuccess = { "✅ ${profile.name} OK in ${it.latencyMs}ms: ${it.text.take(60)}" },
                                            onFailure = { "❌ ${profile.name} failed: ${it.message}" }
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(999.dp)
                            ) { Text("Test", fontSize = 12.sp) }

                            OutlinedButton(
                                onClick = {
                                    editingProfile = profile
                                    showAddDialog = true
                                },
                                shape = RoundedCornerShape(999.dp)
                            ) { Text("Edit", fontSize = 12.sp) }

                            if (profiles.size > 1) {
                                TextButton(
                                    onClick = { app.providerRepository.deleteProfile(profile.id) }
                                ) { Text("Delete", color = StopRed, fontSize = 12.sp) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        ProviderEditorDialog(
            app = app,
            existing = editingProfile,
            onDismiss = { showAddDialog = false },
            onSave = { profile, apiKey ->
                app.providerRepository.upsertProfile(profile, apiKey)
                app.providerRepository.setActive(profile.id)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun ProviderEditorDialog(
    app: PhoneAgentApp,
    existing: ApiProviderProfile?,
    onDismiss: () -> Unit,
    onSave: (ApiProviderProfile, String?) -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(existing?.name ?: "OpenRouter (Any Model)") }
    var protocol by remember { mutableStateOf(existing?.protocol ?: ProviderProtocol.OPENAI_COMPATIBLE) }
    var baseUrl by remember { mutableStateOf(existing?.baseUrl ?: "https://openrouter.ai/api/v1") }
    var modelId by remember { mutableStateOf(existing?.modelId ?: "") }
    var apiKey by remember { mutableStateOf(existing?.let { app.providerRepository.getApiKey(it.id) } ?: "") }
    var showKey by remember { mutableStateOf(false) }
    var supportsVision by remember { mutableStateOf(existing?.supportsVision ?: true) }
    var authHeaderName by remember { mutableStateOf(existing?.authHeaderName ?: "Authorization") }
    var authPrefix by remember { mutableStateOf(existing?.authPrefix ?: "Bearer ") }
    var customHeaders by remember { mutableStateOf(existing?.customHeadersJson ?: "") }
    var fetchedModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var fetchStatus by remember { mutableStateOf("") }

    fun applyPreset(p: ProviderPreset) {
        name = p.name
        protocol = p.protocol
        baseUrl = p.baseUrl
        modelId = p.defaultModel
        supportsVision = p.supportsVision
        authHeaderName = p.authHeaderName
        authPrefix = p.authPrefix
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardDark,
        title = {
            Text(if (existing == null) "Add Any Model / API" else "Edit Model / API", color = TextPrimary)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("1-Tap Presets:", fontSize = 11.sp, color = TextMuted)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ProviderPresets.ALL.forEach { preset ->
                        FilterChip(
                            selected = baseUrl == preset.baseUrl && protocol == preset.protocol,
                            onClick = { applyPreset(preset) },
                            label = { Text(preset.name.substringBefore(" "), fontSize = 11.sp) }
                        )
                    }
                }

                Text("Protocol:", fontSize = 11.sp, color = TextMuted)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ProviderProtocol.entries.forEach { proto ->
                        FilterChip(
                            selected = protocol == proto,
                            onClick = { protocol = proto },
                            label = { Text(proto.name.substringBefore("_"), fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AccentBlue.copy(alpha = 0.25f))
                        )
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL (https://...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key (AES-256 encrypted)") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Text(
                            if (showKey) "Hide" else "Show",
                            fontSize = 11.sp,
                            color = AccentCyan,
                            modifier = Modifier
                                .clickable { showKey = !showKey }
                                .padding(8.dp)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = modelId,
                    onValueChange = { modelId = it },
                    label = { Text("Model ID (any new model)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = supportsVision, onCheckedChange = { supportsVision = it })
                        Text("Vision", fontSize = 12.sp, color = TextPrimary)
                    }
                    OutlinedButton(onClick = {
                        val temp = ApiProviderProfile(
                            name = name,
                            protocol = protocol,
                            baseUrl = baseUrl,
                            modelId = modelId,
                            supportsVision = supportsVision,
                            authHeaderName = authHeaderName,
                            authPrefix = authPrefix,
                            customHeadersJson = customHeaders
                        )
                        fetchStatus = "Fetching models..."
                        scope.launch {
                            val res = app.llmClient.fetchAvailableModels(temp, apiKey)
                            if (res.error != null) {
                                fetchStatus = "Error: ${res.error}"
                            } else {
                                fetchedModels = res.models
                                fetchStatus = "Loaded ${res.models.size} models"
                            }
                        }
                    }) { Text("Load Models", fontSize = 11.sp) }
                }

                if (fetchStatus.isNotBlank()) {
                    Text(fetchStatus, fontSize = 11.sp, color = AccentCyan)
                }
                if (fetchedModels.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        fetchedModels.take(40).forEach { m ->
                            FilterChip(
                                selected = modelId == m,
                                onClick = { modelId = m },
                                label = { Text(m.take(28), fontSize = 10.sp) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = authHeaderName,
                    onValueChange = { authHeaderName = it },
                    label = { Text("Auth Header (advanced)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = authPrefix,
                    onValueChange = { authPrefix = it },
                    label = { Text("Auth Prefix (e.g. \"Bearer \")") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customHeaders,
                    onValueChange = { customHeaders = it },
                    label = { Text("Extra Headers JSON (optional)") },
                    placeholder = { Text("{\"HTTP-Referer\":\"https://...\"}") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val profile = ApiProviderProfile(
                        id = existing?.id ?: java.util.UUID.randomUUID().toString(),
                        name = name.trim().ifBlank { modelId.ifBlank { "Custom Model" } },
                        protocol = protocol,
                        baseUrl = baseUrl.trim(),
                        modelId = modelId.trim(),
                        supportsVision = supportsVision,
                        authHeaderName = authHeaderName.trim(),
                        authPrefix = authPrefix,
                        customHeadersJson = customHeaders.trim()
                    )
                    onSave(profile, apiKey)
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun SafetyTab(app: PhoneAgentApp) {
    val guardOn by app.targetAppGuard.isEnabled.collectAsState()
    val blocked by app.targetAppGuard.blockedPackages.collectAsState()
    var newPkg by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Safety & Guardrails", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("TargetAppGuard", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    Text("Auto-pauses on banking, UPI & password apps", color = TextMuted, fontSize = 11.sp)
                }
                Switch(checked = guardOn, onCheckedChange = { app.targetAppGuard.setEnabled(it) })
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = SafeGreen.copy(alpha = 0.45f)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("ConfirmPolicyGate (Always On)", color = SafeGreen, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(
                    "Asks Allow / Deny (touch or voice) before: Payments/UPI, Delete/Reset, Send/Post, or Password/OTP actions.",
                    color = TextMuted,
                    fontSize = 11.5.sp
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = newPkg,
                onValueChange = { newPkg = it },
                placeholder = { Text("com.example.bankapp", fontSize = 12.sp, color = TextMuted) },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                colors = glassFieldColors(),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    app.targetAppGuard.addPackage(newPkg)
                    newPkg = ""
                },
                shape = RoundedCornerShape(999.dp)
            ) { Text("Block") }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Blocked Packages (${blocked.size})", color = TextMuted, fontSize = 12.sp)
            TextButton(onClick = { app.targetAppGuard.resetDefaults() }) { Text("Reset Defaults", fontSize = 11.sp) }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(blocked.toList()) { pkg ->
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(pkg, color = TextPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        Text(
                            "Remove",
                            color = StopRed,
                            fontSize = 11.sp,
                            modifier = Modifier.clickable { app.targetAppGuard.removePackage(pkg) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupTab(app: PhoneAgentApp) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val a11yOn by AgentAccessibilityService.isConnected.collectAsState()
    val bubbleOn by FloatingBubbleService.isRunning.collectAsState()
    val voice by app.voiceController.state.collectAsState()

    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var micGranted by remember { mutableStateOf(app.voiceController.hasAudioPermission()) }
    var notifGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var treeDump by remember { mutableStateOf("") }

    // Auto-refresh permission badges whenever user returns from Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayGranted = Settings.canDrawOverlays(context)
                micGranted = app.voiceController.hasAudioPermission()
                notifGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notifGranted = granted }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> micGranted = granted }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Setup & Voice Settings", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)

        SetupStepCard(
            title = "1. Accessibility Service",
            subtitle = "Required for reading screen, Show highlights & Do taps.",
            ok = a11yOn,
            buttonLabel = "Open",
            onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        )

        SetupStepCard(
            title = "2. Draw Over Other Apps",
            subtitle = "Floating pill, mic trigger, tap ring & STOP button.",
            ok = overlayGranted,
            buttonLabel = "Grant",
            onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                )
            }
        )

        SetupStepCard(
            title = "3. Microphone (Free Voice)",
            subtitle = "Enables Tap-to-Talk & Live continuous voice commands.",
            ok = micGranted,
            buttonLabel = "Allow",
            onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
        )

        SetupStepCard(
            title = "4. Notifications (Android 13+)",
            subtitle = "Shows foreground agent & voice status.",
            ok = notifGranted,
            buttonLabel = "Allow",
            onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        )

        // Voice Language Selector
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Voice Language (Speech + TTS)", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("hi-IN" to "हिंदी / Hinglish", "en-IN" to "English (IN)", "en-US" to "English (US)").forEach { (tag, label) ->
                        GlassToggleChip(
                            label = label,
                            selected = voice.languageTag == tag,
                            accent = AccentCyan
                        ) {
                            app.voiceController.setLanguage(tag)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Speak Replies Aloud (TTS)", color = TextMuted, fontSize = 12.sp)
                    Switch(
                        checked = voice.speakReplies,
                        onCheckedChange = { app.voiceController.setSpeakReplies(it) }
                    )
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = WarnAmber.copy(alpha = 0.5f)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Android 13+ Restricted Settings Tip", color = WarnAmber, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                Text(
                    "If Accessibility toggle is greyed out after sideloading: App Info → ⋮ (top right) → Allow restricted settings → enable PhoneAgent.",
                    color = TextMuted,
                    fontSize = 11.5.sp
                )
                OutlinedButton(
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                        )
                    },
                    shape = RoundedCornerShape(999.dp)
                ) { Text("Open App Info", fontSize = 12.sp) }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    overlayGranted = Settings.canDrawOverlays(context)
                    if (bubbleOn) {
                        FloatingBubbleService.stop(context)
                    } else if (overlayGranted) {
                        FloatingBubbleService.start(context)
                    }
                },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.weight(1f)
            ) { Text(if (bubbleOn) "Stop Bubble" else "Start Bubble") }

            OutlinedButton(
                onClick = {
                    val svc = AgentAccessibilityService.instance
                    treeDump = svc?.snapshot()?.treeText ?: "Accessibility Service is OFF."
                },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.weight(1f)
            ) { Text("Inspect Screen") }
        }

        if (treeDump.isNotBlank()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    treeDump,
                    color = Color(0xFF93C5FD),
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun SetupStepCard(
    title: String,
    subtitle: String,
    ok: Boolean,
    buttonLabel: String,
    onClick: () -> Unit
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (ok) SafeGreen.copy(alpha = 0.55f) else GlassBorder
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("${if (ok) "● " else "○ "}$title", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(subtitle, color = TextMuted, fontSize = 11.sp)
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onClick,
                shape = RoundedCornerShape(999.dp)
            ) { Text(buttonLabel, fontSize = 11.sp) }
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color, onClick: () -> Unit) {
    Text(
        text = text,
        color = color,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}
