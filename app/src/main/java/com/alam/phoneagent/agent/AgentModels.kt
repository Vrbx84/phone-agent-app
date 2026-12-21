package com.alam.phoneagent.agent

enum class AgentMode(val label: String, val shortLabel: String) {
    DO("Do Mode (Auto-Tap)", "DO"),
    SHOW("Show Mode (Highlight Only)", "SHOW")
}

enum class RiskLevel(val label: String) {
    SAFE("Safe"),
    EXTERNAL_SEND("Send / Post"),
    DELETE("Delete / Reset"),
    MONEY("Payment / Money"),
    SECURITY("Security / Password")
}

data class AgentAction(
    val action: String,
    val thought: String = "",
    val nodeId: Int? = null,
    val x: Float? = null,
    val y: Float? = null,
    val text: String = "",
    val direction: String = "down",
    val app: String = "",
    val url: String = "",
    val hour: Int? = null,
    val minute: Int? = null,
    val message: String = "",
    val risk: RiskLevel = RiskLevel.SAFE
)

data class PendingConfirmation(
    val actionDescription: String,
    val targetLabel: String,
    val packageName: String,
    val risk: RiskLevel
)

data class LogEntry(
    val timeText: String,
    val message: String,
    val kind: LogKind = LogKind.INFO
)

enum class LogKind { INFO, ACTION, SAFETY, ERROR, DONE }

data class AgentUiState(
    val isRunning: Boolean = false,
    val mode: AgentMode = AgentMode.DO,
    val useVisionSoM: Boolean = true,
    val maxSteps: Int = 15,
    val currentStep: Int = 0,
    val statusText: String = "Ready",
    val pausedReason: String = "",
    val pendingConfirmation: PendingConfirmation? = null,
    val lastGoal: String = "",
    val logs: List<LogEntry> = emptyList()
)
