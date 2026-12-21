package com.alam.phoneagent.accessibility

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import java.security.MessageDigest

data class UiNodeItem(
    val id: Int,
    val className: String,
    val text: String,
    val contentDesc: String,
    val resourceId: String,
    val bounds: Rect,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val focused: Boolean
) {
    val label: String
        get() = when {
            text.isNotBlank() -> text
            contentDesc.isNotBlank() -> contentDesc
            resourceId.isNotBlank() -> resourceId.substringAfterLast("/")
            else -> className.substringAfterLast(".")
        }.take(60)
}

data class ScreenSnapshot(
    val packageName: String,
    val nodes: List<UiNodeItem>,
    val treeText: String,
    val signature: String,
    val timestampMs: Long = System.currentTimeMillis()
) {
    fun nodeById(id: Int): UiNodeItem? = nodes.firstOrNull { it.id == id }
}

/**
 * Serializes the live Android AccessibilityNodeInfo hierarchy into a compact,
 * indexed text table for fast, low-token LLM grounding (similar to OpenPhoneUse).
 */
object NodeTreeSerializer {

    private const val MAX_NODES = 110
    private const val MAX_DEPTH = 24

    fun capture(root: AccessibilityNodeInfo?, packageName: String): ScreenSnapshot {
        if (root == null) {
            return ScreenSnapshot(
                packageName = packageName,
                nodes = emptyList(),
                treeText = "(empty screen tree — enable Accessibility or wait for window load)",
                signature = "empty:$packageName"
            )
        }

        val items = mutableListOf<UiNodeItem>()
        walk(root, 0, items)

        val sb = StringBuilder()
        sb.appendLine("APP: $packageName | ELEMENTS: ${items.size}")
        for (item in items) {
            val flags = buildList {
                if (item.clickable) add("click")
                if (item.editable) add("edit")
                if (item.scrollable) add("scroll")
                if (item.focused) add("focus")
            }.joinToString(",")
            val shortCls = item.className.substringAfterLast(".")
            val shortRes = item.resourceId.substringAfterLast("/").take(28)
            val txt = item.text.replace("\n", " ").trim().take(70)
            val desc = item.contentDesc.replace("\n", " ").trim().take(50)

            sb.append("[${item.id}] $shortCls")
            if (flags.isNotEmpty()) sb.append(" ($flags)")
            if (txt.isNotEmpty()) sb.append(" text=\"$txt\"")
            if (desc.isNotEmpty() && desc != txt) sb.append(" desc=\"$desc\"")
            if (shortRes.isNotEmpty()) sb.append(" id=$shortRes")
            sb.appendLine(" @(${item.bounds.centerX()},${item.bounds.centerY()})")
        }

        val sigInput = "$packageName|" + items.joinToString("|") {
            "${it.id}:${it.text.take(20)}:${it.bounds.centerX()},${it.bounds.centerY()}"
        }
        val sig = sha256Short(sigInput)

        return ScreenSnapshot(
            packageName = packageName,
            nodes = items,
            treeText = sb.toString().trimEnd(),
            signature = sig
        )
    }

    private fun walk(
        node: AccessibilityNodeInfo?,
        depth: Int,
        out: MutableList<UiNodeItem>
    ) {
        if (node == null || depth > MAX_DEPTH || out.size >= MAX_NODES) return
        if (!node.isVisibleToUser) return

        val rect = Rect()
        node.getBoundsInScreen(rect)
        val hasArea = rect.width() > 4 && rect.height() > 4

        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val resId = node.viewIdResourceName?.trim().orEmpty()
        val clickable = node.isClickable
        val editable = node.isEditable
        val scrollable = node.isScrollable

        val isInteresting = hasArea && (
            clickable || editable || scrollable || text.isNotEmpty() || desc.isNotEmpty()
        )

        if (isInteresting) {
            out += UiNodeItem(
                id = out.size + 1,
                className = node.className?.toString() ?: "View",
                text = text,
                contentDesc = desc,
                resourceId = resId,
                bounds = rect,
                clickable = clickable,
                editable = editable,
                scrollable = scrollable,
                focused = node.isFocused
            )
        }

        val childCount = node.childCount
        for (i in 0 until childCount) {
            if (out.size >= MAX_NODES) break
            val child = node.getChild(i) ?: continue
            walk(child, depth + 1, out)
        }
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.take(6).joinToString("") { "%02x".format(it) }
    }
}
