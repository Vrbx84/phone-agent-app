package com.alam.phoneagent.agent

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local JSON store for zero-token Saved Routines (macro replay) and persistent Task History.
 */
class RoutineStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _routines = MutableStateFlow(loadRoutines())
    val routines: StateFlow<List<SavedRoutine>> = _routines.asStateFlow()

    private val _history = MutableStateFlow(loadHistory())
    val history: StateFlow<List<TaskHistoryEntry>> = _history.asStateFlow()

    fun saveRoutine(title: String, goal: String, steps: List<RoutineStep>): SavedRoutine {
        val routine = SavedRoutine(
            title = title.trim().ifBlank { goal.take(40) },
            goal = goal.trim(),
            steps = steps
        )
        val updated = listOf(routine) + _routines.value
        _routines.value = updated
        persistRoutines(updated)
        return routine
    }

    fun deleteRoutine(id: String) {
        val updated = _routines.value.filterNot { it.id == id }
        _routines.value = updated
        persistRoutines(updated)
    }

    fun recordRoutineRun(id: String) {
        val now = System.currentTimeMillis()
        val updated = _routines.value.map {
            if (it.id == id) it.copy(runCount = it.runCount + 1, lastRunMs = now) else it
        }
        _routines.value = updated
        persistRoutines(updated)
    }

    fun addHistory(entry: TaskHistoryEntry) {
        val updated = (listOf(entry) + _history.value).take(MAX_HISTORY)
        _history.value = updated
        persistHistory(updated)
    }

    fun clearHistory() {
        _history.value = emptyList()
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    private fun loadRoutines(): List<SavedRoutine> {
        val raw = prefs.getString(KEY_ROUTINES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        SavedRoutine(
                            id = o.getString("id"),
                            title = o.optString("title", "Routine"),
                            goal = o.optString("goal", ""),
                            steps = parseSteps(o.optJSONArray("steps")),
                            runCount = o.optInt("runCount", 0),
                            lastRunMs = o.optLong("lastRunMs", 0L),
                            createdMs = o.optLong("createdMs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persistRoutines(list: List<SavedRoutine>) {
        val arr = JSONArray()
        for (r in list) {
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("title", r.title)
                    put("goal", r.goal)
                    put("steps", serializeSteps(r.steps))
                    put("runCount", r.runCount)
                    put("lastRunMs", r.lastRunMs)
                    put("createdMs", r.createdMs)
                }
            )
        }
        prefs.edit().putString(KEY_ROUTINES, arr.toString()).apply()
    }

    private fun loadHistory(): List<TaskHistoryEntry> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        TaskHistoryEntry(
                            id = o.getString("id"),
                            goal = o.optString("goal", ""),
                            status = o.optString("status", ""),
                            success = o.optBoolean("success", false),
                            mode = o.optString("mode", "DO"),
                            modelUsed = o.optString("modelUsed", ""),
                            stepsCount = o.optInt("stepsCount", 0),
                            durationMs = o.optLong("durationMs", 0L),
                            timestampMs = o.optLong("timestampMs", 0L),
                            recordedSteps = parseSteps(o.optJSONArray("recordedSteps"))
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persistHistory(list: List<TaskHistoryEntry>) {
        val arr = JSONArray()
        for (h in list) {
            arr.put(
                JSONObject().apply {
                    put("id", h.id)
                    put("goal", h.goal)
                    put("status", h.status)
                    put("success", h.success)
                    put("mode", h.mode)
                    put("modelUsed", h.modelUsed)
                    put("stepsCount", h.stepsCount)
                    put("durationMs", h.durationMs)
                    put("timestampMs", h.timestampMs)
                    put("recordedSteps", serializeSteps(h.recordedSteps))
                }
            )
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    private fun serializeSteps(steps: List<RoutineStep>): JSONArray {
        val arr = JSONArray()
        for (s in steps) {
            arr.put(
                JSONObject().apply {
                    put("action", s.action)
                    put("app", s.app)
                    put("url", s.url)
                    put("targetLabel", s.targetLabel)
                    put("text", s.text)
                    put("direction", s.direction)
                    if (s.hour != null) put("hour", s.hour)
                    if (s.minute != null) put("minute", s.minute)
                    if (s.seconds != null) put("seconds", s.seconds)
                    put("message", s.message)
                    put("pressEnter", s.pressEnter)
                    if (s.normX != null) put("normX", s.normX.toDouble())
                    if (s.normY != null) put("normY", s.normY.toDouble())
                }
            )
        }
        return arr
    }

    private fun parseSteps(arr: JSONArray?): List<RoutineStep> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    RoutineStep(
                        action = o.optString("action", ""),
                        app = o.optString("app", ""),
                        url = o.optString("url", ""),
                        targetLabel = o.optString("targetLabel", ""),
                        text = o.optString("text", ""),
                        direction = o.optString("direction", "down"),
                        hour = if (o.has("hour")) o.optInt("hour") else null,
                        minute = if (o.has("minute")) o.optInt("minute") else null,
                        seconds = if (o.has("seconds")) o.optInt("seconds") else null,
                        message = o.optString("message", ""),
                        pressEnter = o.optBoolean("pressEnter", false),
                        normX = if (o.has("normX")) o.optDouble("normX").toFloat() else null,
                        normY = if (o.has("normY")) o.optDouble("normY").toFloat() else null
                    )
                )
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "routine_store"
        private const val KEY_ROUTINES = "saved_routines"
        private const val KEY_HISTORY = "task_history"
        private const val MAX_HISTORY = 40
    }
}
