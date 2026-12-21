package com.alam.phoneagent.agent

import java.util.UUID

enum class AgentMode(val label: String, val shortLabel: String) {
    DO("Do Mode (Auto)", "DO"),
    SHOW("Show Mode (Guide)", "SHOW")
}

enum class VisionMode(val label: String, val shortLabel: String) {
    OFF("Off (Fastest)", "Off"),
    AUTO("Auto (Smart SoM)", "Auto"),
    ALWAYS("Always (SoM)", "On")
}

enum class RiskLevel(val label: String) {
    SAFE("Safe"),
    EXTERNAL_SEND("Send / Post / Call"),
    DELETE("Delete / Reset"),
    MONEY("Payment / Money"),
    SECURITY("Security / Password")
}

data class AgentAction(
    val action: String,
    val thought: String = "",
    val nodeId: Int? = null,
    val targetText: String = "",
    val x: Float? = null,
    val y: Float? = null,
    val x2: Float? = null,
    val y2: Float? = null,
    val text: String = "",
    val direction: String = "down",
    val app: String = "",
    val url: String = "",
    val number: String = "",
    val hour: Int? = null,
    val minute: Int? = null,
    val seconds: Int? = null,
    val message: String = "",
    val pressEnter: Boolean = false,
    val risk: RiskLevel = RiskLevel.SAFE
)

data class RoutineStep(
    val action: String,
    val app: String = "",
    val url: String = "",
    val targetLabel: String = "",
    val text: String = "",
    val direction: String = "down",
    val hour: Int? = null,
    val minute: Int? = null,
    val seconds: Int? = null,
    val message: String = "",
    val pressEnter: Boolean = false,
    val normX: Float? = null,
    val normY: Float? = null
)

data class SavedRoutine(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val goal: String,
    val steps: List<RoutineStep>,
    val runCount: Int = 0,
    val lastRunMs: Long = 0L,
    val createdMs: Long = System.currentTimeMillis()
)

data class TaskHistoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val goal: String,
    val status: String,
    val success: Boolean,
    val mode: String,
    val modelUsed: String,
    val stepsCount: Int,
    val durationMs: Long,
    val timestampMs: Long = System.currentTimeMillis(),
    val recordedSteps: List<RoutineStep> = emptyList()
)

data class PendingConfirmation(
    val actionDescription: String,
    val targetLabel: String,
    val packageName: String,
    val risk: RiskLevel,
    val expiresAtMs: Long = 0L
)

data class PendingQuestion(
    val question: String,
    val options: List<String> = emptyList()
)

data class LogEntry(
    val timeText: String,
    val message: String,
    val kind: LogKind = LogKind.INFO,
    val badge: String = ""
)

enum class LogKind { INFO, ACTION, SAFETY, ERROR, DONE, ROUTINE }

data class AgentUiState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isReplay: Boolean = false,
    val mode: AgentMode = AgentMode.DO,
    val visionMode: VisionMode = VisionMode.AUTO,
    val autoFailover: Boolean = true,
    val keepScreenAwake: Boolean = true,
    val maxSteps: Int = 18,
    val currentStep: Int = 0,
    val statusText: String = "Ready",
    val pausedReason: String = "",
    val activeModelLabel: String = "",
    val pendingConfirmation: PendingConfirmation? = null,
    val pendingQuestion: PendingQuestion? = null,
    val lastGoal: String = "",
    val lastRunSucceeded: Boolean = false,
    val lastRecordedSteps: List<RoutineStep> = emptyList(),
    val logs: List<LogEntry> = emptyList()
)
