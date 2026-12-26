package com.alam.phoneagent.mcp

import org.json.JSONArray
import org.json.JSONObject

/**
 * Strongly-typed MCP tool catalog exposed by PhoneAgent over local Streamable HTTP.
 * Zero root, zero Shizuku — powered purely by AccessibilityService, takeScreenshot(),
 * and native Android Intents.
 */
object McpToolRegistry {

    val toolSummaries: List<Pair<String, String>> = listOf(
        "phone_status" to "Accessibility, active app, screen size & guard status",
        "phone_get_screen" to "Compact indexed UI node tree (passwords masked)",
        "phone_screenshot" to "JPEG screenshot with optional Set-of-Mark IDs",
        "phone_tap" to "Tap by node_id or (x, y) coordinates",
        "phone_double_tap" to "Double-tap by node_id or (x, y)",
        "phone_long_press" to "Long-press by node_id or (x, y)",
        "phone_swipe" to "Swipe from (x1, y1) to (x2, y2)",
        "phone_scroll" to "Scroll up / down / left / right",
        "phone_type" to "Type text into node_id or focused field",
        "phone_press_enter" to "Press IME enter/search on focused field",
        "phone_global_action" to "back / home / recents / notifications / quick_settings",
        "phone_open_app" to "Launch app by display name or package ID",
        "phone_list_apps" to "List launchable installed apps",
        "phone_intent_action" to "Fast Intents (URL, alarm, timer, dial, share, settings)",
        "phone_find_and_tap" to "Find text/desc (auto-scroll optional) & tap in 1 call",
        "phone_wait_for_text" to "Wait until text appears on screen",
        "phone_batch_actions" to "Run multiple actions sequentially in 1 fast call",
        "phone_run_task" to "Delegate a multi-step goal to PhoneAgent's AI loop"
    )

    fun buildToolsListJson(): JSONArray = JSONArray().apply {
        put(
            tool(
                name = "phone_status",
                description = "Check PhoneAgent MCP health, AccessibilityService connection, active foreground package, screen dimensions, overlay bubble status, and TargetAppGuard state.",
                props = JSONObject()
            )
        )
        put(
            tool(
                name = "phone_get_screen",
                description = "Capture the live Android Accessibility UI tree for the active app as compact indexed elements ([1], [2], ...). Password fields are always masked as [HIDDEN_PASSWORD]. Blocked apps return an error.",
                props = JSONObject()
            )
        )
        put(
            tool(
                name = "phone_screenshot",
                description = "Capture a no-root screenshot (Android 11+ / API 30+) as base64 JPEG. Optionally draws numbered Set-of-Mark bounding boxes matching phone_get_screen node IDs. PhoneAgent's own bubble is auto-hidden during capture.",
                props = JSONObject().apply {
                    put("set_of_mark", boolProp("Draw numbered bounding boxes over interactive nodes (default true)."))
                    put("max_width", intProp("Max image width in pixels, clamped 320..1080 (default 540)."))
                }
            )
        )
        put(
            tool(
                name = "phone_tap",
                description = "Tap a UI element by node_id (from the most recent phone_get_screen call) OR by screen coordinates (x, y). Uses direct ACTION_CLICK first with dispatchGesture fallback.",
                props = JSONObject().apply {
                    put("node_id", intProp("Indexed element ID from phone_get_screen."))
                    put("x", numberProp("Screen X coordinate in pixels."))
                    put("y", numberProp("Screen Y coordinate in pixels."))
                    put("label", strProp("Optional short label shown on the floating cursor."))
                    put("wait_ms", intProp("Max UI settle wait in ms, 0..3000 (default 120). Set 0 for instant."))
                    put("include_screen", boolProp("Append updated UI tree in the same response (default false)."))
                }
            )
        )
        put(
            tool(
                name = "phone_double_tap",
                description = "Double-tap a UI element by node_id or screen coordinates (x, y).",
                props = JSONObject().apply {
                    put("node_id", intProp("Indexed element ID from phone_get_screen."))
                    put("x", numberProp("Screen X coordinate in pixels."))
                    put("y", numberProp("Screen Y coordinate in pixels."))
                    put("wait_ms", intProp("Max UI settle wait in ms, 0..3000 (default 120)."))
                    put("include_screen", boolProp("Append updated UI tree in the same response (default false)."))
                }
            )
        )
        put(
            tool(
                name = "phone_long_press",
                description = "Long-press a UI element by node_id or screen coordinates (x, y).",
                props = JSONObject().apply {
                    put("node_id", intProp("Indexed element ID from phone_get_screen."))
                    put("x", numberProp("Screen X coordinate in pixels."))
                    put("y", numberProp("Screen Y coordinate in pixels."))
                    put("wait_ms", intProp("Max UI settle wait in ms, 0..3000 (default 120)."))
                    put("include_screen", boolProp("Append updated UI tree in the same response (default false)."))
                }
            )
        )
        put(
            tool(
                name = "phone_swipe",
                description = "Perform a touch swipe gesture from (x1, y1) to (x2, y2).",
                props = JSONObject().apply {
                    put("x1", numberProp("Start X coordinate in pixels."))
                    put("y1", numberProp("Start Y coordinate in pixels."))
                    put("x2", numberProp("End X coordinate in pixels."))
                    put("y2", numberProp("End Y coordinate in pixels."))
                    put("duration_ms", intProp("Swipe duration in ms, 90..1400 (default 290)."))
                    put("wait_ms", intProp("Max UI settle wait in ms, 0..3000 (default 120)."))
                    put("include_screen", boolProp("Append updated UI tree in the same response (default false)."))
                },
                required = listOf("x1", "y1", "x2", "y2")
            )
        )
        put(
            tool(
                name = "phone_scroll",
                description = "Scroll the active screen in one direction using native ACTION_SCROLL when available, with swipe fallback.",
                props = JSONObject().apply {
                    put(
                        "direction",
                        enumProp(
                            listOf("down", "up", "left", "right"),
                            "Scroll direction."
                        )
                    )
                    put("wait_ms", intProp("Max UI settle wait in ms, 0..3000 (default 120)."))
                    put("include_screen", boolProp("Append updated UI tree in the same response (default false)."))
                },
                required = listOf("direction")
            )
        )
        put(
            tool(
                name = "phone_type",
                description = "Set text into a specific editable node_id, the currently focused input, or the first visible non-password editable field. Password fields are always refused for security.",
                props = JSONObject().apply {
                    put("text", strProp("Text to enter."))
                    put("node_id", intProp("Optional editable element ID from phone_get_screen."))
                    put("press_enter", boolProp("Trigger IME enter/search after setting text (default false)."))
                    put("wait_ms", intProp("Max UI settle wait in ms, 0..3000 (default 120)."))
                    put("include_screen", boolProp("Append updated UI tree in the same response (default false)."))
                },
                required = listOf("text")
            )
        )
        put(
            tool(
                name = "phone_press_enter",
                description = "Trigger IME enter / search / send action on the focused input field (Android 11+).",
                props = JSONObject().apply {
                    put("wait_ms", intProp("Max UI settle wait in ms, 0..3000 (default 120)."))
                    put("include_screen", boolProp("Append updated UI tree in the same response (default false)."))
                }
            )
        )
        put(
            tool(
                name = "phone_global_action",
                description = "Run a global Android navigation action.",
                props = JSONObject().apply {
                    put(
                        "action",
                        enumProp(
                            listOf("back", "home", "recents", "notifications", "quick_settings"),
                            "Global Android action to execute."
                        )
                    )
                    put("wait_ms", intProp("Max UI settle wait in ms, 0..3000 (default 120)."))
                    put("include_screen", boolProp("Append updated UI tree in the same response (default false)."))
                },
                required = listOf("action")
            )
        )
        put(
            tool(
                name = "phone_open_app",
                description = "Launch an installed app by display name (e.g. 'YouTube', 'WhatsApp') or package ID (e.g. 'com.google.android.youtube'). Respects TargetAppGuard and the Phone/Dialer safety toggle.",
                props = JSONObject().apply {
                    put("app", strProp("App display name or package name."))
                    put("wait_ms", intProp("Optional wait after launch in ms, 0..3000 (default 0)."))
                    put("include_screen", boolProp("Append updated UI tree after launch (default false)."))
                },
                required = listOf("app")
            )
        )
        put(
            tool(
                name = "phone_list_apps",
                description = "List launchable apps installed on the phone (display name and package ID).",
                props = JSONObject().apply {
                    put("filter", strProp("Optional case-insensitive substring filter."))
                    put("limit", intProp("Max apps to return, clamped 1..200 (default 80)."))
                }
            )
        )
        put(
            tool(
                name = "phone_intent_action",
                description = "Execute a fast native Android Intent action without tapping through UI.",
                props = JSONObject().apply {
                    put(
                        "type",
                        enumProp(
                            listOf(
                                "open_url",
                                "set_alarm",
                                "set_timer",
                                "dial_number",
                                "share_text",
                                "copy_text",
                                "open_settings",
                                "open_wifi_settings",
                                "open_bluetooth_settings"
                            ),
                            "Intent action type."
                        )
                    )
                    put("value", strProp("URL, phone number, text to share/copy, or optional label."))
                    put("hour", intProp("Alarm hour (0..23) for set_alarm."))
                    put("minute", intProp("Alarm minute (0..59) for set_alarm."))
                    put("seconds", intProp("Timer duration in seconds for set_timer."))
                    put("label", strProp("Optional label for set_alarm / set_timer."))
                },
                required = listOf("type")
            )
        )
        put(
            tool(
                name = "phone_find_and_tap",
                description = "Find a visible UI element matching text, contentDescription, or resourceId (case-insensitive exact first, then substring), optionally scrolling down to find it, and tap it in a single call.",
                props = JSONObject().apply {
                    put("text", strProp("Text, content description, or resource ID substring to find."))
                    put("auto_scroll", boolProp("Scroll down automatically if not visible yet (default false)."))
                    put("max_scrolls", intProp("Max down scrolls when auto_scroll=true, 1..8 (default 3)."))
                    put("wait_ms", intProp("Max UI settle wait after tap in ms, 0..3000 (default 120)."))
                    put("include_screen", boolProp("Append updated UI tree in the same response (default false)."))
                },
                required = listOf("text")
            )
        )
        put(
            tool(
                name = "phone_wait_for_text",
                description = "Wait until target text appears on the active screen (polls quickly without wasting LLM turns).",
                props = JSONObject().apply {
                    put("text", strProp("Text or content description substring to wait for."))
                    put("timeout_ms", intProp("Max wait time in ms, 300..15000 (default 4000)."))
                    put("poll_ms", intProp("Poll interval in ms, 60..1000 (default 120)."))
                    put("include_screen", boolProp("Append full UI tree when found (default false)."))
                },
                required = listOf("text")
            )
        )
        put(
            tool(
                name = "phone_batch_actions",
                description = "Execute up to 15 MCP actions sequentially in a single round-trip (e.g. open_app -> wait -> type -> enter). Also supports tool='wait' with arguments={'ms': 400}. Nested batch calls are disallowed.",
                props = JSONObject().apply {
                    put(
                        "actions",
                        JSONObject()
                            .put("type", "array")
                            .put("description", "Ordered list of {tool, arguments} steps to run.")
                            .put(
                                "items",
                                JSONObject()
                                    .put("type", "object")
                                    .put(
                                        "properties",
                                        JSONObject()
                                            .put("tool", strProp("Tool name (e.g. phone_open_app, phone_find_and_tap, phone_type, phone_scroll, or wait)."))
                                            .put("arguments", JSONObject().put("type", "object").put("description", "Tool arguments object."))
                                    )
                                    .put("required", JSONArray(listOf("tool")))
                            )
                    )
                    put("stop_on_error", boolProp("Stop immediately if any step fails (default true)."))
                    put("include_screen", boolProp("Append final UI tree once the batch finishes (default false)."))
                },
                required = listOf("actions")
            )
        )
        put(
            tool(
                name = "phone_run_task",
                description = "Hand off a natural-language multi-step goal to PhoneAgent's built-in autonomous AI loop (uses the model configured inside PhoneAgent's Models tab).",
                props = JSONObject().apply {
                    put("goal", strProp("Task instruction for PhoneAgent to execute."))
                },
                required = listOf("goal")
            )
        )
    }

    private fun tool(
        name: String,
        description: String,
        props: JSONObject,
        required: List<String> = emptyList()
    ): JSONObject {
        val schema = JSONObject()
            .put("type", "object")
            .put("properties", props)
        if (required.isNotEmpty()) {
            schema.put("required", JSONArray(required))
        }
        return JSONObject()
            .put("name", name)
            .put("description", description)
            .put("inputSchema", schema)
    }

    private fun strProp(desc: String) = JSONObject()
        .put("type", "string")
        .put("description", desc)

    private fun intProp(desc: String) = JSONObject()
        .put("type", "integer")
        .put("description", desc)

    private fun numberProp(desc: String) = JSONObject()
        .put("type", "number")
        .put("description", desc)

    private fun boolProp(desc: String) = JSONObject()
        .put("type", "boolean")
        .put("description", desc)

    private fun enumProp(values: List<String>, desc: String) = JSONObject()
        .put("type", "string")
        .put("enum", JSONArray(values))
        .put("description", desc)
}
