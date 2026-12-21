package com.alam.phoneagent.ui.tabs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.phoneagent.PhoneAgentApp
import com.alam.phoneagent.llm.ApiProviderProfile
import com.alam.phoneagent.llm.ProviderPreset
import com.alam.phoneagent.llm.ProviderPresets
import com.alam.phoneagent.llm.ProviderProtocol
import com.alam.phoneagent.ui.components.GlassCard
import com.alam.phoneagent.ui.components.StatusPill
import com.alam.phoneagent.ui.theme.AccentBlue
import com.alam.phoneagent.ui.theme.AccentCyan
import com.alam.phoneagent.ui.theme.CardDark
import com.alam.phoneagent.ui.theme.GlassBorder
import com.alam.phoneagent.ui.theme.SafeGreen
import com.alam.phoneagent.ui.theme.StopRed
import com.alam.phoneagent.ui.theme.TextMuted
import com.alam.phoneagent.ui.theme.TextPrimary
import com.alam.phoneagent.ui.theme.WarnAmber
import kotlinx.coroutines.launch

@Composable
fun ModelsTab(app: PhoneAgentApp) {
    val profiles by app.providerRepository.profiles.collectAsState()
    val activeId by app.providerRepository.activeId.collectAsState()
    val agentState by app.agentLoop.uiState.collectAsState()
    val scope = rememberCoroutineScope()

    var editingProfile by remember { mutableStateOf<ApiProviderProfile?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var testMessage by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("AI Models & APIs", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text("Any current or future model · Auto-failover ready", fontSize = 11.5.sp, color = TextMuted)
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

        // Auto-failover toggle
        GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Smart Auto-Failover", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text("If primary model fails or hits 429, auto-switches to backup", color = TextMuted, fontSize = 11.sp)
                }
                Switch(
                    checked = agentState.autoFailover,
                    onCheckedChange = { app.agentLoop.setAutoFailover(it) }
                )
            }
        }

        if (testMessage.isNotBlank()) {
            GlassCard(modifier = Modifier.fillMaxWidth(), borderColor = AccentCyan.copy(alpha = 0.5f), contentPadding = PaddingValues(11.dp)) {
                Text(testMessage, fontSize = 12.sp, color = TextPrimary)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(profiles, key = { _, p -> p.id }) { idx, profile ->
                val isActive = profile.id == activeId
                val hasKey = app.providerRepository.hasApiKey(profile.id)

                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (isActive) AccentCyan.copy(alpha = 0.72f) else GlassBorder,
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
                                    profile.modelId.ifBlank { "(model not set)" },
                                    color = Color(0xFFBAE6FD),
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            StatusPill(
                                text = if (hasKey) "AES-256" else "NO KEY",
                                color = if (hasKey) SafeGreen else WarnAmber,
                                onClick = {
                                    editingProfile = profile
                                    showAddDialog = true
                                }
                            )
                        }

                        Text(
                            buildString {
                                append(profile.protocol.name.substringBefore("_"))
                                if (profile.supportsVision) append(" · Vision")
                                if (profile.lastLatencyMs > 0) append(" · ${profile.lastLatencyMs}ms")
                                if (profile.totalCalls > 0) append(" · ${profile.totalCalls} calls")
                            },
                            color = TextMuted,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (profile.lastError.isNotBlank()) {
                            Text("Last error: ${profile.lastError}", color = StopRed, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val key = app.providerRepository.getApiKey(profile.id)
                                    testMessage = "Testing ${profile.modelId}..."
                                    scope.launch {
                                        val res = app.llmClient.testConnection(profile, key)
                                        testMessage = res.fold(
                                            onSuccess = {
                                                app.providerRepository.recordCallResult(profile.id, it.latencyMs, "")
                                                "✅ ${profile.name} OK (${it.latencyMs}ms): ${it.text.take(60)}"
                                            },
                                            onFailure = {
                                                app.providerRepository.recordCallResult(profile.id, 0L, it.message ?: "err")
                                                "❌ ${profile.name} failed: ${it.message}"
                                            }
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) { Text("Test", fontSize = 11.5.sp) }

                            OutlinedButton(
                                onClick = {
                                    editingProfile = profile
                                    showAddDialog = true
                                },
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) { Text("Edit", fontSize = 11.5.sp) }

                            if (idx > 0) {
                                OutlinedButton(
                                    onClick = { app.providerRepository.moveUp(profile.id) },
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) { Text("↑", fontSize = 12.sp) }
                            }

                            if (profiles.size > 1) {
                                TextButton(onClick = { app.providerRepository.deleteProfile(profile.id) }) {
                                    Text("Delete", color = StopRed, fontSize = 11.5.sp)
                                }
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
    var modelFilter by remember { mutableStateOf("") }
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
        title = { Text(if (existing == null) "Add Any Model / API" else "Edit Model / API", color = TextPrimary) },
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

                if (fetchStatus.isNotBlank()) Text(fetchStatus, fontSize = 11.sp, color = AccentCyan)

                if (fetchedModels.isNotEmpty()) {
                    OutlinedTextField(
                        value = modelFilter,
                        onValueChange = { modelFilter = it },
                        label = { Text("Filter loaded models...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val shown = fetchedModels.filter {
                        modelFilter.isBlank() || it.contains(modelFilter, ignoreCase = true)
                    }.take(50)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        shown.forEach { m ->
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
                        customHeadersJson = customHeaders.trim(),
                        lastLatencyMs = existing?.lastLatencyMs ?: 0L,
                        totalCalls = existing?.totalCalls ?: 0,
                        lastError = existing?.lastError ?: ""
                    )
                    onSave(profile, apiKey)
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
