package com.alam.phoneagent.ui.tabs

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.alam.phoneagent.PhoneAgentApp
import com.alam.phoneagent.accessibility.AgentAccessibilityService
import com.alam.phoneagent.mcp.McpConfigStore
import com.alam.phoneagent.mcp.McpServerService
import com.alam.phoneagent.mcp.McpToolRegistry
import com.alam.phoneagent.overlay.FloatingBubbleService
import com.alam.phoneagent.ui.components.GlassCard
import com.alam.phoneagent.ui.components.GlassToggleChip
import com.alam.phoneagent.ui.components.StatusPill
import com.alam.phoneagent.ui.components.glassFieldColors
import com.alam.phoneagent.ui.theme.AccentCyan
import com.alam.phoneagent.ui.theme.AccentIndigo
import com.alam.phoneagent.ui.theme.GlassBorder
import com.alam.phoneagent.ui.theme.GlassSurface
import com.alam.phoneagent.ui.theme.SafeGreen
import com.alam.phoneagent.ui.theme.StopRed
import com.alam.phoneagent.ui.theme.TextMuted
import com.alam.phoneagent.ui.theme.TextPrimary
import com.alam.phoneagent.ui.theme.WarnAmber

@Composable
fun ControlTab(app: PhoneAgentApp) {
    var section by remember { mutableIntStateOf(0) }
    val sections = listOf("Setup", "Safety", "MCP", "Privacy")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Control Center", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)

        // Clean segmented pill switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .background(GlassSurface)
                .border(1.dp, GlassBorder, RoundedCornerShape(999.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            sections.forEachIndexed { idx, label ->
                val selected = section == idx
                Text(
                    text = label,
                    color = if (selected) Color.White else TextMuted,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) AccentIndigo.copy(alpha = 0.45f) else Color.Transparent)
                        .clickable { section = idx }
                        .padding(vertical = 8.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }

        when (section) {
            0 -> SetupSection(app)
            1 -> SafetySection(app)
            2 -> McpServerSection(app)
            3 -> PrivacyPermissionsSection()
        }
    }
}

@Composable
private fun SetupSection(app: PhoneAgentApp) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val a11yOn by AgentAccessibilityService.isConnected.collectAsState()
    val bubbleOn by FloatingBubbleService.isRunning.collectAsState()
    val voice by app.voiceController.state.collectAsState()
    val agentState by app.agentLoop.uiState.collectAsState()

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
    ) { notifGranted = it }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { micGranted = it }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SetupStepRow("1. Accessibility Service", "Screen reading, Show highlights & Do taps.", a11yOn, "Open") {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        SetupStepRow("2. Overlay Bubble", "Floating pill, mic, tap ring & red STOP.", overlayGranted, "Grant") {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            )
        }
        SetupStepRow("3. Microphone (Free Voice)", "Tap-to-Talk & Live continuous voice.", micGranted, "Allow") {
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
        SetupStepRow("4. Notifications", "Live foreground status & safety alerts.", notifGranted, "Allow") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Voice Language (Speech + TTS)", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("en-IN" to "English (IN)", "en-US" to "English (US)", "hi-IN" to "Hindi").forEach { (tag, label) ->
                        GlassToggleChip(label, voice.languageTag == tag, AccentCyan) {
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
                    Switch(checked = voice.speakReplies, onCheckedChange = { app.voiceController.setSpeakReplies(it) })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Keep Screen Awake (Live/Active)", color = TextMuted, fontSize = 12.sp)
                        Text("Prevents screen sleep during Live mode or tasks", color = TextMuted.copy(alpha = 0.7f), fontSize = 10.sp)
                    }
                    Switch(checked = agentState.keepScreenAwake, onCheckedChange = { app.agentLoop.setKeepScreenAwake(it) })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Max Steps per Task: ${agentState.maxSteps}", color = TextMuted, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { app.agentLoop.setMaxSteps(agentState.maxSteps - 5) },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)
                        ) { Text("-") }
                        OutlinedButton(
                            onClick = { app.agentLoop.setMaxSteps(agentState.maxSteps + 5) },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)
                        ) { Text("+") }
                    }
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = WarnAmber.copy(alpha = 0.45f)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Android 13+ Restricted Settings", color = WarnAmber, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                Text(
                    "If Accessibility is greyed out after sideloading: App Info → ⋮ (top right) → Allow restricted settings → enable PhoneAgent.",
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
                    if (bubbleOn) FloatingBubbleService.stop(context)
                    else if (overlayGranted) FloatingBubbleService.start(context)
                },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.weight(1f)
            ) { Text(if (bubbleOn) "Stop Bubble" else "Start Bubble") }

            OutlinedButton(
                onClick = {
                    treeDump = AgentAccessibilityService.instance?.snapshot()?.treeText
                        ?: "Accessibility Service is OFF."
                },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.weight(1f)
            ) { Text("Inspect Screen") }
        }

        OutlinedButton(
            onClick = {
                context.getSharedPreferences("onboarding_prefs", android.content.Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean("guide_hidden", false)
                    .apply()
            },
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Show Quick Setup Checklist on Home", fontSize = 12.sp) }

        if (treeDump.isNotBlank()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(treeDump, color = Color(0xFF93C5FD), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun SafetySection(app: PhoneAgentApp) {
    val guardOn by app.targetAppGuard.isEnabled.collectAsState()
    val blocked by app.targetAppGuard.blockedPackages.collectAsState()
    val autoSend by app.trustPreferences.autoApproveSend.collectAsState()
    val autoDelete by app.trustPreferences.autoApproveDelete.collectAsState()
    val allowPhoneDialer by app.trustPreferences.allowPhoneDialer.collectAsState()
    val trustedApps by app.trustPreferences.trustedPackages.collectAsState()
    var newPkg by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("TargetAppGuard", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                        Text("Auto-stops on banking, UPI & password apps", color = TextMuted, fontSize = 11.sp)
                    }
                    Switch(checked = guardOn, onCheckedChange = { app.targetAppGuard.setEnabled(it) })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Approve Send / Share / Dial", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                        Text("Skip repeated prompts once you trust this mode", color = TextMuted, fontSize = 10.5.sp)
                    }
                    Switch(checked = autoSend, onCheckedChange = { app.trustPreferences.setAutoApproveSend(it) })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Approve Delete Actions", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                        Text("Payments, UPI & OTP still always ask", color = TextMuted, fontSize = 10.5.sp)
                    }
                    Switch(checked = autoDelete, onCheckedChange = { app.trustPreferences.setAutoApproveDelete(it) })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Allow Auto-Open Phone / Dialer", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                        Text("OFF blocks unrequested Phone, Dialer & Contacts jumps", color = TextMuted, fontSize = 10.5.sp)
                    }
                    Switch(checked = allowPhoneDialer, onCheckedChange = { app.trustPreferences.setAllowPhoneDialer(it) })
                }
            }
        }

        if (trustedApps.isNotEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = AccentCyan.copy(alpha = 0.4f), contentPadding = PaddingValues(11.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Trusted Apps (${trustedApps.size})", color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    trustedApps.forEach { pkg ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(pkg, color = TextPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            Text(
                                "Revoke",
                                color = StopRed,
                                fontSize = 10.5.sp,
                                modifier = Modifier.clickable { app.trustPreferences.untrustPackage(pkg) }
                            )
                        }
                    }
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = SafeGreen.copy(alpha = 0.45f)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("ConfirmPolicyGate + Password Shield", color = SafeGreen, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(
                    "• Password fields are masked locally ([HIDDEN_PASSWORD]) and never sent to any AI.\n" +
                        "• Unanswered Allow/Deny prompts auto-deny after 75 seconds so the agent never gets stuck.\n" +
                        "• Screen text is treated strictly as untrusted data (<screen_data>) to block prompt injection.",
                    color = TextMuted,
                    fontSize = 11.5.sp
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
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

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
private fun McpServerSection(app: PhoneAgentApp) {
    val context = LocalContext.current
    val state by app.mcpConfigStore.serverState.collectAsState()
    val configuredPort by app.mcpConfigStore.port.collectAsState()
    val requireAuth by app.mcpConfigStore.requireAuth.collectAsState()
    val autoStart by app.mcpConfigStore.autoStart.collectAsState()
    val token by app.mcpConfigStore.bearerToken.collectAsState()
    val a11yOn by AgentAccessibilityService.isConnected.collectAsState()

    var portText by remember(configuredPort) { mutableStateOf(configuredPort.toString()) }
    var showToken by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }

    fun copyText(label: String, value: String) {
        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText(label, value))
        notice = "Copied $label"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = if (state.isRunning) SafeGreen.copy(alpha = 0.55f) else GlassBorder
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Local MCP Server", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            "No-root, no-Shizuku bridge for Antigravity, Hermes & any MCP client.",
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    StatusPill(
                        text = if (state.isRunning) "RUNNING" else "STOPPED",
                        color = if (state.isRunning) SafeGreen else TextMuted
                    )
                }

                Text(
                    text = "Endpoint: ${state.endpointUrl}",
                    color = AccentCyan,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace
                )

                if (!a11yOn) {
                    Text(
                        "Accessibility Service is OFF — enable it in Setup so MCP tools can read/tap apps.",
                        color = WarnAmber,
                        fontSize = 11.sp
                    )
                }
                if (state.lastError.isNotBlank()) {
                    Text("Last error: ${state.lastError}", color = StopRed, fontSize = 11.sp)
                }
                if (notice.isNotBlank()) {
                    Text(notice, color = SafeGreen, fontSize = 11.sp)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            notice = ""
                            if (state.isRunning) {
                                McpServerService.stop(context)
                            } else {
                                val parsed = portText.toIntOrNull() ?: McpConfigStore.DEFAULT_PORT
                                app.mcpConfigStore.setPort(parsed)
                                McpServerService.start(context)
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (state.isRunning) "Stop Server" else "Start Server", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { copyText("MCP URL", state.endpointUrl) },
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text("Copy URL", fontSize = 11.5.sp)
                    }
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Server Config & Security", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { raw -> portText = raw.filter { it.isDigit() }.take(5) },
                        label = { Text("Loopback Port", fontSize = 11.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = glassFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            val parsed = portText.toIntOrNull() ?: McpConfigStore.DEFAULT_PORT
                            app.mcpConfigStore.setPort(parsed)
                            portText = app.mcpConfigStore.port.value.toString()
                            notice = if (state.isRunning) "Saved. Restart server to apply port." else "Port saved."
                        },
                        shape = RoundedCornerShape(999.dp)
                    ) { Text("Save", fontSize = 11.5.sp) }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Require Bearer Token", color = TextPrimary, fontSize = 12.5.sp)
                        Text("Recommended even on 127.0.0.1 loopback", color = TextMuted, fontSize = 10.5.sp)
                    }
                    Switch(checked = requireAuth, onCheckedChange = { app.mcpConfigStore.setRequireAuth(it) })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Start on App Open", color = TextPrimary, fontSize = 12.5.sp)
                        Text("Starts MCP server automatically when PhoneAgent opens", color = TextMuted, fontSize = 10.5.sp)
                    }
                    Switch(checked = autoStart, onCheckedChange = { app.mcpConfigStore.setAutoStart(it) })
                }

                val maskedToken = if (showToken || token.length < 12) token
                else "${token.take(8)}••••••••••••••••${token.takeLast(6)}"
                Text(
                    text = "Token: $maskedToken",
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { showToken = !showToken },
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) { Text(if (showToken) "Hide" else "Show", fontSize = 11.sp) }
                    OutlinedButton(
                        onClick = { copyText("Bearer Token", token) },
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) { Text("Copy Token", fontSize = 11.sp) }
                    OutlinedButton(
                        onClick = {
                            app.mcpConfigStore.rotateToken()
                            notice = "Rotated Bearer token."
                        },
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) { Text("Rotate", fontSize = 11.sp) }
                }

                Button(
                    onClick = { copyText("mcp_config.json", app.mcpConfigStore.buildClientConfigJson()) },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Copy MCP Config JSON (Antigravity / Hermes)", fontSize = 11.5.sp)
                }

                Text(
                    "• Loopback only (127.0.0.1) — unreachable from Wi-Fi/LAN.\n" +
                        "• Foreign browser Origin headers rejected (anti-CSRF).\n" +
                        "• TargetAppGuard, Password Shield & Phone/Dialer guard all apply.",
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Exposed Tools (${McpToolRegistry.toolSummaries.size})",
                    color = AccentCyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp
                )
                McpToolRegistry.toolSummaries.forEach { (name, desc) ->
                    Text(
                        text = "• $name — $desc",
                        color = TextMuted,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Recent Calls (${state.requestCount})",
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp
                    )
                    if (state.recentCalls.isNotEmpty()) {
                        Text(
                            "Clear",
                            color = StopRed,
                            fontSize = 11.sp,
                            modifier = Modifier.clickable { app.mcpConfigStore.clearLogs() }
                        )
                    }
                }
                if (state.recentCalls.isEmpty()) {
                    Text("No MCP tool calls yet.", color = TextMuted, fontSize = 11.sp)
                } else {
                    state.recentCalls.take(8).forEach { entry ->
                        Text(
                            text = "[${entry.time}] ${if (entry.ok) "✓" else "✕"} ${entry.tool}: ${entry.summary}",
                            color = if (entry.ok) SafeGreen else StopRed,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyPermissionsSection() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = WarnAmber.copy(alpha = 0.55f)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Clear Data Notice (Read First)", color = WarnAmber, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                Text(
                    "When you run an AI task, visible screen layout text (and screenshots when Vision mode is Auto/On) is sent directly from your phone to the AI model/API provider you configured in Models. No developer server sees your data, and password inputs are masked on-device as [HIDDEN_PASSWORD]. Fast local commands (open app, back, scroll, alarm) send nothing online.",
                    color = TextPrimary,
                    fontSize = 11.5.sp
                )
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = AccentCyan.copy(alpha = 0.45f)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Zero-Trust Local Security", color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                Text(
                    "• All API keys encrypted with Android Keystore AES-256-GCM.\n" +
                        "• HTTPS enforced (no cleartext traffic).\n" +
                        "• Cloud backup disabled (allowBackup=false).\n" +
                        "• Password inputs masked as [HIDDEN_PASSWORD] on-device.",
                    color = TextMuted,
                    fontSize = 12.sp
                )
            }
        }

        listOf(
            "BIND_ACCESSIBILITY_SERVICE" to "Reads visible screen layout & runs gestures in Do/Show modes. Blocked on banking/UPI apps.",
            "SYSTEM_ALERT_WINDOW" to "Shows floating control pill, magnetic STOP button & highlight ring.",
            "RECORD_AUDIO + FGS_MICROPHONE" to "Optional free voice commands (Tap-to-Talk or Live Mode).",
            "FOREGROUND_SERVICE_SPECIAL_USE" to "Keeps automation loop alive while switching apps.",
            "POST_NOTIFICATIONS" to "Displays persistent status notification while active.",
            "INTERNET" to "Connects directly to your chosen AI model API endpoint."
        ).forEach { (perm, why) ->
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(perm, color = TextPrimary, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    Text(why, color = TextMuted, fontSize = 11.5.sp)
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = SafeGreen.copy(alpha = 0.4f)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("NOT Requested", color = SafeGreen, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    StatusPill("CLEAN", SafeGreen)
                }
                Text(
                    "No REQUEST_INSTALL_PACKAGES, READ_SMS, SEND_SMS, READ_CONTACTS, CALL_PHONE, or ACCESS_BACKGROUND_LOCATION.",
                    color = TextMuted,
                    fontSize = 11.5.sp
                )
            }
        }
    }
}

@Composable
private fun SetupStepRow(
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
            OutlinedButton(onClick = onClick, shape = RoundedCornerShape(999.dp)) {
                Text(buttonLabel, fontSize = 11.sp)
            }
        }
    }
}
