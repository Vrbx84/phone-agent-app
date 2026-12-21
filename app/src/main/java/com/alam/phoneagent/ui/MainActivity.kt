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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.alam.phoneagent.PhoneAgentApp
import com.alam.phoneagent.accessibility.AgentAccessibilityService
import com.alam.phoneagent.agent.AgentMode
import com.alam.phoneagent.agent.LogKind
import com.alam.phoneagent.llm.ApiProviderProfile
import com.alam.phoneagent.llm.ProviderPreset
import com.alam.phoneagent.llm.ProviderPresets
import com.alam.phoneagent.llm.ProviderProtocol
import com.alam.phoneagent.overlay.FloatingBubbleService
import com.alam.phoneagent.ui.theme.AccentBlue
import com.alam.phoneagent.ui.theme.BgDark
import com.alam.phoneagent.ui.theme.CardBorder
import com.alam.phoneagent.ui.theme.CardDark
import com.alam.phoneagent.ui.theme.PhoneAgentTheme
import com.alam.phoneagent.ui.theme.SafeGreen
import com.alam.phoneagent.ui.theme.StopRed
import com.alam.phoneagent.ui.theme.TextMuted
import com.alam.phoneagent.ui.theme.WarnAmber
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
    val tabs = listOf("Agent" to "⚡", "Models" to "🔌", "Safety" to "🛡", "Setup" to "⚙")

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .imePadding(),
        containerColor = BgDark,
        bottomBar = {
            NavigationBar(containerColor = CardDark) {
                tabs.forEachIndexed { index, (title, emoji) ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Text(emoji, fontSize = 18.sp) },
                        label = { Text(title, fontSize = 11.sp) }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (selectedTab) {
                0 -> AgentTab(app = app, onOpenModels = { selectedTab = 1 }, onOpenSetup = { selectedTab = 3 })
                1 -> ModelsTab(app = app)
                2 -> SafetyTab(app = app)
                3 -> SetupTab(app = app)
            }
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

    LaunchedEffect(state.logs.size) {
        if (state.logs.isNotEmpty()) {
            listState.animateScrollToItem(state.logs.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("PhoneAgent", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(state.statusText, fontSize = 12.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            StatusPill(
                text = if (a11yOn) "A11y ON" else "A11y OFF",
                color = if (a11yOn) SafeGreen else StopRed,
                onClick = onOpenSetup
            )
        }

        // Active Model Pill
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenModels() },
            colors = CardDefaults.cardColors(containerColor = CardDark),
            border = BorderStroke(1.dp, CardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        activeProfile?.name ?: "No model configured",
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Text(
                        activeProfile?.modelId?.ifBlank { "Tap to set model ID" } ?: "Tap to add any API",
                        color = TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    if (hasKey) "KEY OK" else "ADD KEY",
                    color = if (hasKey) SafeGreen else WarnAmber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Mode toggles: Do vs Show + Vision SoM + Bubble
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = state.mode == AgentMode.DO,
                onClick = { app.agentLoop.setMode(AgentMode.DO) },
                label = { Text("⚡ Do Mode", fontSize = 12.sp) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AccentBlue.copy(alpha = 0.25f))
            )
            FilterChip(
                selected = state.mode == AgentMode.SHOW,
                onClick = { app.agentLoop.setMode(AgentMode.SHOW) },
                label = { Text("👁 Show Mode", fontSize = 12.sp) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SafeGreen.copy(alpha = 0.25f))
            )
            FilterChip(
                selected = state.useVisionSoM,
                onClick = { app.agentLoop.setUseVisionSoM(!state.useVisionSoM) },
                label = { Text("📸 Vision SoM", fontSize = 12.sp) }
            )
            FilterChip(
                selected = bubbleOn,
                onClick = {
                    if (bubbleOn) {
                        FloatingBubbleService.stop(context)
                    } else if (Settings.canDrawOverlays(context)) {
                        FloatingBubbleService.start(context)
                    } else {
                        onOpenSetup()
                    }
                },
                label = { Text(if (bubbleOn) "Bubble ON" else "Bubble OFF", fontSize = 12.sp) }
            )
        }

        // Mandatory Safety Gate Confirmation Card
        state.pendingConfirmation?.let { pending ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WarnAmber.copy(alpha = 0.14f)),
                border = BorderStroke(1.dp, WarnAmber)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "🛡 Approval Required · ${pending.risk.label}",
                        color = WarnAmber,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(pending.actionDescription, color = Color.White, fontSize = 12.sp)
                    Text("App: ${pending.packageName}", color = TextMuted, fontSize = 11.sp)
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

        // Live Step Log Console
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            colors = CardDefaults.cardColors(containerColor = CardDark),
            border = BorderStroke(1.dp, CardBorder)
        ) {
            if (state.logs.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Skydive-style No-Root Automation", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "• Do Mode: AI taps & navigates automatically\n• Show Mode: Highlights where to tap (no clicks)\n• Universal API: Plug in any LLM model",
                        color = TextMuted,
                        fontSize = 12.sp
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(state.logs) { entry ->
                        val color = when (entry.kind) {
                            LogKind.ACTION -> Color(0xFF93C5FD)
                            LogKind.SAFETY -> WarnAmber
                            LogKind.ERROR -> StopRed
                            LogKind.DONE -> SafeGreen
                            LogKind.INFO -> Color(0xFFCBD5E1)
                        }
                        Text(
                            "[${entry.timeText}] ${entry.message}",
                            color = color,
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        // Quick example chips
        if (!state.isRunning) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "Set an alarm for 7:00 AM",
                    "Open YouTube and search news",
                    "Open Settings",
                    "Where is Wi-Fi?"
                ).forEach { sample ->
                    Text(
                        sample,
                        color = Color(0xFFBFDBFE),
                        fontSize = 11.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(CardDark)
                            .clickable { command = sample }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Live mid-task steering bar while running (Skydive style!)
        if (state.isRunning) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = steerText,
                    onValueChange = { steerText = it },
                    placeholder = { Text("Steer mid-task (e.g. skip ads)...", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        app.agentLoop.steer(steerText)
                        steerText = ""
                    }
                ) { Text("Steer") }
            }
        }

        // Command Input + Run / STOP
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = command,
                onValueChange = { command = it },
                placeholder = { Text("Give a task in Hindi or English...", fontSize = 13.sp) },
                maxLines = 2,
                modifier = Modifier.weight(1f)
            )
            if (state.isRunning) {
                Button(
                    onClick = { app.agentLoop.stop("Stopped by user") },
                    colors = ButtonDefaults.buttonColors(containerColor = StopRed)
                ) { Text("STOP", fontWeight = FontWeight.Bold) }
            } else {
                Button(
                    onClick = {
                        if (Settings.canDrawOverlays(context) && !bubbleOn) {
                            FloatingBubbleService.start(context)
                        }
                        app.agentLoop.start(command)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                ) { Text("Run", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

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
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Universal API Models", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Connect any AI model — current or future", fontSize = 12.sp, color = TextMuted)
            }
            Button(onClick = {
                editingProfile = null
                showAddDialog = true
            }) { Text("+ Add") }
        }

        if (testMessage.isNotBlank()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CardDark),
                border = BorderStroke(1.dp, AccentBlue.copy(alpha = 0.5f))
            ) {
                Text(
                    testMessage,
                    modifier = Modifier.padding(10.dp),
                    fontSize = 12.sp,
                    color = Color.White
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(profiles, key = { it.id }) { profile ->
                val isActive = profile.id == activeId
                val hasKey = app.providerRepository.hasApiKey(profile.id)

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { app.providerRepository.setActive(profile.id) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isActive) AccentBlue.copy(alpha = 0.14f) else CardDark
                    ),
                    border = BorderStroke(1.dp, if (isActive) AccentBlue else CardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${if (isActive) "✅ " else ""}${profile.name}",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    profile.modelId,
                                    color = Color(0xFF93C5FD),
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Text(
                                if (hasKey) "🔐 Encrypted" else "No Key",
                                color = if (hasKey) SafeGreen else WarnAmber,
                                fontSize = 11.sp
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
                                }
                            ) { Text("Test", fontSize = 12.sp) }

                            OutlinedButton(
                                onClick = {
                                    editingProfile = profile
                                    showAddDialog = true
                                }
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
            Text(if (existing == null) "Add Any Model / API" else "Edit Model / API", color = Color.White)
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
                            label = { Text(proto.name.substringBefore("_"), fontSize = 11.sp) }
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
                    label = { Text("API Key (stored AES-256 encrypted)") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Text(
                            if (showKey) "Hide" else "Show",
                            fontSize = 11.sp,
                            color = AccentBlue,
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
                    label = { Text("Model ID (type any new model)") },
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
                        Text("Vision (Screenshots)", fontSize = 12.sp, color = Color.White)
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
                    Text(fetchStatus, fontSize = 11.sp, color = AccentBlue)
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
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Safety & TargetAppGuard", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)

        Card(
            colors = CardDefaults.cardColors(containerColor = CardDark),
            border = BorderStroke(1.dp, CardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pause on Banking & UPI Apps", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("Auto-stops agent if any blocked app opens", color = TextMuted, fontSize = 11.sp)
                }
                Switch(checked = guardOn, onCheckedChange = { app.targetAppGuard.setEnabled(it) })
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = CardDark),
            border = BorderStroke(1.dp, CardBorder)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("ConfirmPolicyGate (Always Active)", color = SafeGreen, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(
                    "Mandatory Allow/Deny prompt before: Payments/UPI, Delete/Uninstall/Reset, Send/Post messages, Password/OTP/Security changes.",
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
                placeholder = { Text("com.example.bankapp", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = {
                app.targetAppGuard.addPackage(newPkg)
                newPkg = ""
            }) { Text("Block") }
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
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardDark),
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(pkg, color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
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
    val a11yOn by AgentAccessibilityService.isConnected.collectAsState()
    val bubbleOn by FloatingBubbleService.isRunning.collectAsState()
    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var notifGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var treeDump by remember { mutableStateOf("") }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notifGranted = granted }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Setup & Diagnostics", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)

        SetupStepCard(
            title = "1. Accessibility Service",
            subtitle = "Required for reading screen tree, Show highlights & Do gestures (no root).",
            ok = a11yOn,
            buttonLabel = "Open Accessibility",
            onClick = {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        )

        SetupStepCard(
            title = "2. Draw Over Other Apps",
            subtitle = "Required for floating red STOP pill and visual tap indicator.",
            ok = overlayGranted,
            buttonLabel = "Grant Overlay",
            onClick = {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
                context.startActivity(intent)
            }
        )

        SetupStepCard(
            title = "3. Notifications (Android 13+)",
            subtitle = "Shows live foreground automation status.",
            ok = notifGranted,
            buttonLabel = "Allow",
            onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = CardDark),
            border = BorderStroke(1.dp, CardBorder)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Android 13+ Restricted Settings Tip", color = WarnAmber, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                Text(
                    "If Accessibility toggle is greyed out after sideloading: open App Info → tap ⋮ (top right) → Allow restricted settings → then enable PhoneAgent.",
                    color = TextMuted,
                    fontSize = 11.5.sp
                )
                OutlinedButton(onClick = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    context.startActivity(intent)
                }) { Text("Open App Info", fontSize = 12.sp) }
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
                modifier = Modifier.weight(1f)
            ) { Text(if (bubbleOn) "Stop Bubble" else "Start Bubble") }

            OutlinedButton(
                onClick = {
                    val svc = AgentAccessibilityService.instance
                    treeDump = svc?.snapshot()?.treeText ?: "Accessibility Service is OFF."
                },
                modifier = Modifier.weight(1f)
            ) { Text("Inspect Screen") }
        }

        if (treeDump.isNotBlank()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Text(
                    treeDump,
                    modifier = Modifier.padding(10.dp),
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
    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, if (ok) SafeGreen.copy(alpha = 0.6f) else CardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("${if (ok) "✅ " else "⚪ "}$title", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(subtitle, color = TextMuted, fontSize = 11.sp)
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = onClick) { Text(buttonLabel, fontSize = 11.sp) }
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color, onClick: () -> Unit) {
    Text(
        text = text,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.16f))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}
