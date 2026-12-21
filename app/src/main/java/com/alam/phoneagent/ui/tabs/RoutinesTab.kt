package com.alam.phoneagent.ui.tabs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alam.phoneagent.PhoneAgentApp
import com.alam.phoneagent.ui.components.GlassCard
import com.alam.phoneagent.ui.components.StatusPill
import com.alam.phoneagent.ui.theme.AccentCyan
import com.alam.phoneagent.ui.theme.SafeGreen
import com.alam.phoneagent.ui.theme.StopRed
import com.alam.phoneagent.ui.theme.TextMuted
import com.alam.phoneagent.ui.theme.TextPrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RoutinesTab(
    app: PhoneAgentApp,
    onJumpToAgent: () -> Unit
) {
    val routines by app.routineStore.routines.collectAsState()
    val history by app.routineStore.history.collectAsState()
    val dateFmt = SimpleDateFormat("dd MMM · HH:mm", Locale.US)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column {
                Text("Routines & History", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text("Replay saved tasks instantly with zero API tokens", fontSize = 12.sp, color = TextMuted)
            }
        }

        item {
            Text(
                "SAVED ROUTINES (${routines.size})",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = AccentCyan,
                letterSpacing = 1.sp
            )
        }

        if (routines.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Run any task in Do Mode and tap \"Save Routine\" — next time it replays at lightning speed with zero LLM cost (and auto self-heals if the screen changes).",
                        color = TextMuted,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            items(routines, key = { it.id }) { r ->
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = SafeGreen.copy(alpha = 0.35f)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(r.title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${r.steps.size} steps · Ran ${r.runCount}×", color = TextMuted, fontSize = 11.sp)
                            }
                            StatusPill("0 TOKENS", SafeGreen)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onJumpToAgent()
                                    app.agentLoop.replayRoutine(r)
                                },
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SafeGreen),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                            ) { Text("▶ Replay", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp) }

                            TextButton(onClick = { app.routineStore.deleteRoutine(r.id) }) {
                                Text("Delete", color = StopRed, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "RECENT RUNS (${history.size})",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextMuted,
                    letterSpacing = 1.sp
                )
                if (history.isNotEmpty()) {
                    Text(
                        "Clear",
                        fontSize = 11.sp,
                        color = AccentCyan,
                        modifier = Modifier.clickable { app.routineStore.clearHistory() }
                    )
                }
            }
        }

        if (history.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("No completed runs yet.", color = TextMuted, fontSize = 12.sp)
                }
            }
        } else {
            items(history, key = { it.id }) { h ->
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                h.goal,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(
                                text = if (h.success) "OK" else "STOP",
                                color = if (h.success) SafeGreen else StopRed
                            )
                        }
                        Text(
                            "${dateFmt.format(Date(h.timestampMs))} · ${h.stepsCount} steps · ${h.durationMs / 1000}s · ${h.modelUsed.take(22)}",
                            color = TextMuted,
                            fontSize = 10.5.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    onJumpToAgent()
                                    app.agentLoop.start(h.goal)
                                },
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) { Text("Re-run", fontSize = 11.sp) }

                            if (h.success && h.recordedSteps.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        app.routineStore.saveRoutine(h.goal.take(36), h.goal, h.recordedSteps)
                                    }
                                ) { Text("+ Save Routine", color = AccentCyan, fontSize = 11.sp) }
                            }
                        }
                    }
                }
            }
        }
    }
}
