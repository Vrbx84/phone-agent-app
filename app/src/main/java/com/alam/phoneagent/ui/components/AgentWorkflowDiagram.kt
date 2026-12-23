package com.alam.phoneagent.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val AG_TextPrimary = Color(0xFFF8FAFC)
val AG_TextSecondary = Color(0xFFCBD5E1)
val AG_TextMuted = Color(0xFF94A3B8)
val AG_AccentCyan = Color(0xFF06B6D4)
val AG_AccentViolet = Color(0xFF8B5CF6)
val AG_AccentBlue = Color(0xFF3B82F6)
val AG_SafeGreen = Color(0xFF10B981)
val AG_StopRed = Color(0xFFEF4444)
val AG_WarnAmber = Color(0xFFF59E0B)
val AG_AccentIndigo = Color(0xFF6366F1)
val AG_CardDark = Color(0xFF0F172A)
val AG_Border = Color(0xFF1E293B)

// ============================================================
// AgentWorkflowDiagram — Mermaid-style agent loop visualization
// ============================================================

enum class AgentWorkflowState {
    IDLE,
    LISTENING,
    THINKING,
    ACTING,
    SUCCESS,
    ERROR,
    SAFETY_WAIT
}

data class WorkflowNode(
    val id: String,
    val label: String,
    val x: Float,
    val y: Float,
    val state: AgentWorkflowState = AgentWorkflowState.IDLE
)

data class WorkflowEdge(
    val from: String,
    val to: String,
    val label: String = ""
)

@Composable
fun AgentWorkflowDiagram(
    currentState: AgentWorkflowState = AgentWorkflowState.IDLE,
    modifier: Modifier = Modifier
) {
    val nodes = listOf(
        WorkflowNode("voice", "Voice Input", 100f, 200f),
        WorkflowNode("llm", "LLM Planning", 300f, 100f),
        WorkflowNode("accessibility", "Accessibility Read", 300f, 300f),
        WorkflowNode("action", "Execute Action", 500f, 200f),
        WorkflowNode("result", "Result / Confirm", 700f, 200f)
    )

    val edges = listOf(
        WorkflowEdge("voice", "llm", "transcribe"),
        WorkflowEdge("llm", "accessibility", "screen read"),
        WorkflowEdge("accessibility", "action", "plan"),
        WorkflowEdge("action", "result", "execute"),
        WorkflowEdge("result", "voice", "speak / wait")
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(AG_CardDark)
            .border(1.dp, AG_Border, RoundedCornerShape(20.dp))
            .padding(horizontal = 4.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            Text(
                text = "Agent Workflow",
                color = AG_TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )

            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(16.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
            ) {
                val width = size.width
                val height = size.height
                val nodeRadius = 24f

                // Draw edges first (behind nodes)
                edges.forEach { edge ->
                    val fromNode = nodes.first { it.id == edge.from }
                    val toNode = nodes.first { it.id == edge.to }
                    drawLine(
                        color = AG_TextMuted.copy(alpha = 0.4f),
                        start = Offset(fromNode.x + nodeRadius, fromNode.y),
                        end = Offset(toNode.x - nodeRadius, toNode.y),
                        style = Stroke(width = 2f)
                    )
                    // Arrow head
                    drawLine(
                        color = AG_TextMuted.copy(alpha = 0.6f),
                        start = Offset(toNode.x - nodeRadius - 4f, toNode.y - 2f),
                        end = Offset(toNode.x - nodeRadius, toNode.y),
                        style = Stroke(width = 2f)
                    )
                    drawLine(
                        color = AG_TextMuted.copy(alpha = 0.6f),
                        start = Offset(toNode.x - nodeRadius - 4f, toNode.y + 2f),
                        end = Offset(toNode.x - nodeRadius, toNode.y),
                        style = Stroke(width = 2f)
                    )
                }

                // Draw nodes
                nodes.forEach { node ->
                    val isActive = matchesState(node.id, currentState)
                    val nodeColor = when (node.state) {
                        AgentWorkflowState.IDLE -> if (isActive) AG_AccentCyan else AG_TextMuted.copy(alpha = 0.3f)
                        AgentWorkflowState.LISTENING -> if (isActive) AG_AccentCyan else AG_TextMuted.copy(alpha = 0.3f)
                        AgentWorkflowState.THINKING -> if (isActive) AG_AccentViolet else AG_TextMuted.copy(alpha = 0.3f)
                        AgentWorkflowState.ACTING -> if (isActive) AG_AccentBlue else AG_TextMuted.copy(alpha = 0.3f)
                        AgentWorkflowState.SUCCESS -> if (isActive) AG_SafeGreen else AG_TextMuted.copy(alpha = 0.3f)
                        AgentWorkflowState.ERROR -> if (isActive) AG_StopRed else AG_TextMuted.copy(alpha = 0.3f)
                        AgentWorkflowState.SAFETY_WAIT -> if (isActive) AG_WarnAmber else AG_TextMuted.copy(alpha = 0.3f)
                    }

                    drawCircle(
                        color = nodeColor,
                        center = Offset(node.x, node.y),
                        radius = nodeRadius,
                        style = if (isActive) Stroke(width = 3f) else Fill
                    )

                    // Inner glow for active
                    if (isActive) {
                        drawCircle(
                            color = nodeColor.copy(alpha = 0.2f),
                            center = Offset(node.x, node.y),
                            radius = nodeRadius + 8f
                        )
                    }

                    // Label
                    drawText(
                        text = node.label,
                        x = node.x - (node.label.length * 3f),
                        y = node.y + 4f,
                        style = TextStyle(
                            fontSize = 10.sp,
                            color = AG_TextPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }

            // State legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                WorkflowLegendItem("Idle", AG_TextMuted.copy(alpha = 0.5f))
                WorkflowLegendItem("Listening", AG_AccentCyan)
                WorkflowLegendItem("Thinking", AG_AccentViolet)
                WorkflowLegendItem("Acting", AG_AccentBlue)
                WorkflowLegendItem("Success", AG_SafeGreen)
                WorkflowLegendItem("Error", AG_StopRed)
            }
        }
    }
}

private fun matchesState(nodeId: String, currentState: AgentWorkflowState): Boolean {
    return when (currentState) {
        AgentWorkflowState.IDLE -> nodeId == "voice"
        AgentWorkflowState.LISTENING -> nodeId == "voice"
        AgentWorkflowState.THINKING -> nodeId == "llm"
        AgentWorkflowState.ACTING -> nodeId == "action" || nodeId == "accessibility"
        AgentWorkflowState.SUCCESS -> nodeId == "result"
        AgentWorkflowState.ERROR -> nodeId == "result"
        AgentWorkflowState.SAFETY_WAIT -> nodeId == "action"
    }
}

@Composable
private fun WorkflowLegendItem(label: String, color: Color) {
    Row(
        modifier = Modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
        )
        Text(
            text = label,
            color = AG_TextSecondary,
            fontSize = 11.sp
        )
    }
}