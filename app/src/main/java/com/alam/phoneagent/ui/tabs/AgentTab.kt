package com.alam.phoneagent.ui.tabs

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.phoneagent.PhoneAgentApp
import com.alam.phoneagent.accessibility.AgentAccessibilityService
import com.alam.phoneagent.agent.AgentMode
import com.alam.phoneagent.agent.ApprovalDecision
import com.alam.phoneagent.agent.LogKind
import com.alam.phoneagent.agent.RiskLevel
import com.alam.phoneagent.agent.VisionMode
import com.alam.phoneagent.overlay.FloatingBubbleService
import com.alam.phoneagent.ui.components.GlassCard
import com.alam.phoneagent.ui.components.GlassToggleChip
import com.alam.phoneagent.ui.components.OrbVisualState
import com.alam.phoneagent.ui.components.SkydiveOrb
import com.alam.phoneagent.ui.components.StatusPill
import com.alam.phoneagent.ui.components.glassFieldColors
import com.alam.phoneagent.ui.theme.AccentBlue
import com.alam.phoneagent.ui.theme.AccentCyan
import com.alam.phoneagent.ui.theme.AccentIndigo
import com.alam.phoneagent.ui.theme.AccentViolet
import com.alam.phoneagent.ui.theme.GlassBorder
import com.alam.phoneagent.ui.theme.GlassSurface
import com.alam.phoneagent.ui.theme.SafeGreen
import com.alam.phoneagent.ui.theme.StopRed
import com.alam.phoneagent.ui.theme.TextMuted
import com.alam.phoneagent.ui.theme.TextPrimary
import com.alam.phoneagent.ui.theme.WarnAmber
import com.alam.phoneagent.voice.VoiceMode

@Composable
fun AgentTab(
    app: PhoneAgentApp,
    onOpenModels: () -> Unit,
    onOpenControl: () -> Unit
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
    var answerText by remember { mutableStateOf("") }
    var routineSaved by remember { mutableStateOf(false) }
    val onboardingPrefs = remember { context.getSharedPreferences("onboarding_prefs", Context.MODE_PRIVATE) }
    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var micGranted by remember { mutableStateOf(app.voiceController.hasAudioPermission()) }
    var privacyAcked by remember { mutableStateOf(onboardingPrefs.getBoolean("privacy_acked", false)) }
    var guideHidden by remember { mutableStateOf(onboardingPrefs.getBoolean("guide_hidden", false)) }
    var approvalSecsLeft by remember { mutableStateOf(0L) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val listState = rememberLazyListState()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayGranted = Settings.canDrawOverlays(context)
                micGranted = app.voiceController.hasAudioPermission()
                guideHidden = onboardingPrefs.getBoolean("guide_hidden", false)
                privacyAcked = onboardingPrefs.getBoolean("privacy_acked", false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.pendingConfirmation?.expiresAtMs) {
        val exp = state.pendingConfirmation?.expiresAtMs ?: 0L
        if (exp <= 0L) {
            approvalSecsLeft = 0L
        } else {
            while (true) {
                val secs = ((exp - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                approvalSecsLeft = secs
                if (secs <= 0L) break
                delay(1000L)
            }
        }
    }

    val needsSetup = !a11yOn || !overlayGranted || !hasKey || !privacyAcked
    val showSetupGuide = needsSetup || !guideHidden

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        micGranted = granted
        if (granted) app.voiceController.toggleListening()
    }

    fun triggerVoice() {
        if (app.voiceController.hasAudioPermission()) {
            app.voiceController.toggleListening()
        } else {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(state.logs.size) {
        if (state.logs.isNotEmpty()) listState.animateScrollToItem(state.logs.lastIndex)
    }

    LaunchedEffect(state.isRunning) {
        if (state.isRunning) routineSaved = false
    }

    val orbState = when {
        state.pendingConfirmation != null || state.pendingQuestion != null -> OrbVisualState.SAFETY_WAIT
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
        state.pendingConfirmation != null -> "Tap Allow, Always, or Deny"
        state.pendingQuestion != null -> state.pendingQuestion?.question.orEmpty()
        voice.isTranscribing -> "Understanding…"
        voice.isListening && voice.partialText.isNotBlank() -> "“${voice.partialText}”"
        voice.isListening -> if (voice.mode == VoiceMode.LIVE) "Hearing you…" else "Listening…"
        voice.isSpeaking -> "Speaking…"
        state.isPaused -> "Paused — tap Resume to continue"
        state.isRunning -> state.statusText
        voice.mediaStandby -> "Media Standby — tap mic to talk"
        voice.isVadStandby -> if (voice.lastHeard.isNotBlank()) "Live Standby · Last: “${voice.lastHeard.take(26)}”" else "Live Standby (silent) — just speak"
        voice.liveSessionActive -> "Live mode ON — speak anytime"
        voice.errorText.isNotBlank() -> voice.errorText
        else -> if (voice.mode == VoiceMode.LIVE) "Tap orb to start Live voice" else "Tap orb to speak"
    }

    val hasLogs = state.logs.isNotEmpty()
    val orbSize by animateDpAsState(
        targetValue = if (hasLogs) 104.dp else 168.dp,
        animationSpec = tween(280),
        label = "orb_size"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Minimal Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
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
                Text("PhoneAgent", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = TextPrimary, letterSpacing = 0.2.sp)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusPill(
                    text = if (voice.speakReplies) "TTS ON" else "Muted",
                    color = if (voice.speakReplies) AccentCyan else TextMuted,
                    onClick = { app.voiceController.setSpeakReplies(!voice.speakReplies) }
                )
                StatusPill(
                    text = if (a11yOn) "READY" else "SETUP",
                    color = if (a11yOn) SafeGreen else StopRed,
                    onClick = onOpenControl
                )
            }
        }

        // Hero Liquid-Glass Orb
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SkydiveOrb(
                state = orbState,
                audioLevel = voice.audioLevel,
                size = orbSize,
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
                modifier = Modifier.padding(horizontal = 10.dp)
            )

            Spacer(Modifier.height(8.dp))

            // Tap | Live Segmented Pill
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
                        text = if (mode == VoiceMode.TAP) "Tap to Talk" else "● Live Mode",
                        color = if (selected) Color.White else TextMuted,
                        fontSize = 11.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (selected) {
                                    if (mode == VoiceMode.LIVE) AccentCyan.copy(alpha = 0.34f)
                                    else AccentIndigo.copy(alpha = 0.45f)
                                } else Color.Transparent
                            )
                            .clickable {
                                app.voiceController.setMode(mode)
                                if (mode == VoiceMode.LIVE && app.voiceController.hasAudioPermission()) {
                                    app.voiceController.toggleListening()
                                }
                            }
                            .padding(horizontal = 15.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // First-Run Step-by-Step Setup Checklist (hides automatically once done & acknowledged)
        AnimatedVisibility(visible = showSetupGuide && !state.isRunning && !hasLogs) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = AccentCyan.copy(alpha = 0.45f),
                contentPadding = PaddingValues(11.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Quick Setup Checklist",
                            color = AccentCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (!needsSetup) {
                            Text(
                                "Hide",
                                color = TextMuted,
                                fontSize = 10.5.sp,
                                modifier = Modifier.clickable {
                                    guideHidden = true
                                    onboardingPrefs.edit().putBoolean("guide_hidden", true).apply()
                                }
                            )
                        }
                    }
                    ChecklistMiniRow("1. Accessibility Service", a11yOn, "Enable") {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                    ChecklistMiniRow("2. Overlay Bubble", overlayGranted, "Grant") {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                        )
                    }
                    ChecklistMiniRow("3. AI Model & API Key", hasKey, "Add Key", onOpenModels)
                    ChecklistMiniRow("4. Mic (optional voice)", micGranted, "Allow") {
                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${if (privacyAcked) "✓" else "○"} Data Notice: Screen text (and screenshots in Vision) goes only to your chosen AI API. Passwords masked.",
                            color = TextMuted,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (!privacyAcked) {
                            Text(
                                "Got it",
                                color = SafeGreen,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .clickable {
                                        privacyAcked = true
                                        onboardingPrefs.edit().putBoolean("privacy_acked", true).apply()
                                    }
                            )
                        }
                    }
                }
            }
        }

        // Active Model Pill
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
            onClick = onOpenModels
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        activeProfile?.name ?: "Add an AI Model",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Text(
                        buildString {
                            append(activeProfile?.modelId?.ifBlank { "Tap to configure" } ?: "Tap to connect any API")
                            if (activeProfile != null && activeProfile.lastLatencyMs > 0) {
                                append(" · ${activeProfile.lastLatencyMs}ms")
                            }
                        },
                        fontSize = 10.5.sp,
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
        if (privacyAcked) {
            Text(
                "Privacy: Screen data goes only to your selected AI API · Passwords masked locally.",
                color = TextMuted.copy(alpha = 0.78f),
                fontSize = 9.5.sp,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        // Compact Mode Chips: Do | Show | Vision (Off/Auto/On) | Bubble
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            GlassToggleChip("Do", state.mode == AgentMode.DO, AccentBlue) {
                app.agentLoop.setMode(AgentMode.DO)
            }
            GlassToggleChip("Show Guide", state.mode == AgentMode.SHOW, SafeGreen) {
                app.agentLoop.setMode(AgentMode.SHOW)
            }
            GlassToggleChip(
                label = "Vision: ${state.visionMode.shortLabel}",
                selected = state.visionMode != VisionMode.OFF,
                accent = AccentViolet
            ) {
                val next = when (state.visionMode) {
                    VisionMode.OFF -> VisionMode.AUTO
                    VisionMode.AUTO -> VisionMode.ALWAYS
                    VisionMode.ALWAYS -> VisionMode.OFF
                }
                app.agentLoop.setVisionMode(next)
            }
            GlassToggleChip(if (bubbleOn) "Bubble ON" else "Bubble", bubbleOn, AccentCyan) {
                if (bubbleOn) FloatingBubbleService.stop(context)
                else if (Settings.canDrawOverlays(context)) FloatingBubbleService.start(context)
                else onOpenControl()
            }
        }

        // Safety Approval Card
        AnimatedVisibility(visible = state.pendingConfirmation != null) {
            state.pendingConfirmation?.let { pending ->
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = WarnAmber,
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (pending.expiresAtMs > 0L) {
                                "Approval Required · ${pending.risk.label} · Auto-deny ${approvalSecsLeft}s"
                            } else {
                                "Approval Required · ${pending.risk.label}"
                            },
                            color = WarnAmber,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        )
                        Text(pending.actionDescription, color = TextPrimary, fontSize = 12.sp)
                        Text("${pending.packageName} · Tap or say Allow / Always / Deny", color = TextMuted, fontSize = 10.5.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { app.agentLoop.decidePending(ApprovalDecision.DENY) },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, StopRed),
                                shape = RoundedCornerShape(999.dp)
                            ) { Text("Deny", color = StopRed, fontSize = 12.sp) }
                            if (pending.risk != RiskLevel.MONEY && pending.risk != RiskLevel.SECURITY) {
                                Button(
                                    onClick = { app.agentLoop.decidePending(ApprovalDecision.ALLOW_ALWAYS_APP) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                                ) { Text("Always", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                            }
                            Button(
                                onClick = { app.agentLoop.decidePending(ApprovalDecision.ALLOW_ONCE) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SafeGreen)
                            ) { Text("Allow", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                        }
                    }
                }
            }
        }

        // Agent `ask_user` Collaboration Card
        AnimatedVisibility(visible = state.pendingQuestion != null) {
            state.pendingQuestion?.let { q ->
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = AccentCyan,
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Agent Needs Input", color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                            Text(
                                "✕ Cancel",
                                color = StopRed,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { app.agentLoop.cancelQuestion() }
                            )
                        }
                        Text(q.question, color = TextPrimary, fontSize = 12.5.sp)
                        val realOpts = q.options.filterNot {
                            val l = it.lowercase()
                            l.contains("naam bata") || l.contains("type here") || l.contains("name here")
                        }
                        if (realOpts.isNotEmpty()) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                realOpts.forEach { opt ->
                                    GlassToggleChip(opt, false, AccentCyan) {
                                        app.agentLoop.answerQuestion(opt)
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = answerText,
                                onValueChange = { answerText = it },
                                placeholder = { Text("Type or speak answer...", fontSize = 12.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(999.dp),
                                colors = glassFieldColors(),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    app.agentLoop.answerQuestion(answerText)
                                    answerText = ""
                                },
                                shape = RoundedCornerShape(999.dp)
                            ) { Text("Send") }
                        }
                    }
                }
            }
        }

        // Live Timeline or Quick Starter Chips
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
                    Text("Quick Actions", color = TextMuted, fontSize = 11.sp, letterSpacing = 0.8.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "Set alarm 7 AM",
                            "Open Wi-Fi settings",
                            "Open YouTube",
                            "Where is Bluetooth?"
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
                    contentPadding = PaddingValues(11.dp)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("TIMELINE", fontSize = 10.sp, color = TextMuted, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (!state.isRunning && state.lastRunSucceeded && state.lastRecordedSteps.isNotEmpty() && !routineSaved) {
                                    Text(
                                        "+ Save Routine",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = SafeGreen,
                                        modifier = Modifier.clickable {
                                            if (app.agentLoop.saveLastAsRoutine()) routineSaved = true
                                        }
                                    )
                                }
                                Text(
                                    "Clear",
                                    fontSize = 10.5.sp,
                                    color = AccentCyan,
                                    modifier = Modifier.clickable { app.agentLoop.clearLogs() }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            items(state.logs) { entry ->
                                val dotColor = when (entry.kind) {
                                    LogKind.ACTION -> AccentCyan
                                    LogKind.SAFETY -> WarnAmber
                                    LogKind.ERROR -> StopRed
                                    LogKind.DONE -> SafeGreen
                                    LogKind.ROUTINE -> AccentViolet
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
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            entry.message,
                                            color = if (entry.kind == LogKind.ERROR) StopRed else TextPrimary,
                                            fontSize = 11.5.sp
                                        )
                                    }
                                    if (entry.badge.isNotBlank()) {
                                        Text(
                                            entry.badge,
                                            color = dotColor,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(dotColor.copy(alpha = 0.14f))
                                                .padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Mid-Task Live Steer + Pause Bar
        AnimatedVisibility(visible = state.isRunning) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = steerText,
                    onValueChange = { steerText = it },
                    placeholder = { Text("Steer mid-task...", fontSize = 12.sp, color = TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    colors = glassFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = { app.agentLoop.togglePause() },
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) { Text(if (state.isPaused) "Resume" else "Pause", fontSize = 11.5.sp) }
                Button(
                    onClick = {
                        app.agentLoop.steer(steerText)
                        steerText = ""
                    },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentViolet),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) { Text("Steer", color = Color.White, fontSize = 11.5.sp) }
            }
        }

        // Floating Prompt Bar + Mic + Run/Stop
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
                placeholder = { Text("Type or speak a task...", fontSize = 13.sp, color = TextMuted) },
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
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (voice.isListening) AccentCyan else Color(0xFF1E293B))
                    .clickable { triggerVoice() },
                contentAlignment = Alignment.Center
            ) {
                Text(if (voice.isListening) "●" else "🎙", fontSize = 14.sp, color = Color.White)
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
private fun ChecklistMiniRow(
    title: String,
    done: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "${if (done) "✓" else "○"} $title",
            color = if (done) SafeGreen else TextPrimary,
            fontSize = 11.sp,
            fontWeight = if (done) FontWeight.Medium else FontWeight.Normal
        )
        if (!done) {
            Text(
                actionLabel,
                color = AccentCyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(AccentCyan.copy(alpha = 0.14f))
                    .clickable { onAction() }
                    .padding(horizontal = 9.dp, vertical = 2.dp)
            )
        }
    }
}
