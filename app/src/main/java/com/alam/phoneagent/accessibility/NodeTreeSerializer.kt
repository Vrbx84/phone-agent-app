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
    val focused: Boolean,
    val isPassword: Boolean = false
) {
    val label: String
        get() = when {
            isPassword -> "Password field"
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
    val hasUnlabeledControls: Boolean = false,
    val hasPasswordField: Boolean = false,
    val screenWidth: Int = 1080,
    val screenHeight: Int = 2400,
    val timestampMs: Long = System.currentTimeMillis()
) {
    fun nodeById(id: Int): UiNodeItem? = nodes.firstOrNull { it.id == id }

    /**
     * Estimates how much the screen changed compared to a previous snapshot (0f..1f).
     */
    fun diffRatio(other: ScreenSnapshot?): Float {
        if (other == null) return 1f
        if (other.packageName != packageName) return 1f
        if (nodes.isEmpty() && other.nodes.isEmpty()) return 0f
        val a = nodes.map { "${it.bounds.centerX() / 20},${it.bounds.centerY() / 20}:${it.text.take(20)}" }.toSet()
        val b = other.nodes.map { "${it.bounds.centerX() / 20},${it.bounds.centerY() / 20}:${it.text.take(20)}" }.toSet()
        val union = (a + b).size.coerceAtLeast(1)
        val intersection = (a intersect b).size
        return 1f - (intersection.toFloat() / union.toFloat())
    }
}

/**
 * Serializes the live Android AccessibilityNodeInfo hierarchy into a compact,
 * indexed text table with built-in password masking so secrets never leave the device.
 */
object NodeTreeSerializer {

    private const val MAX_NODES = 120
    private const val MAX_DEPTH = 26

    fun capture(
        root: AccessibilityNodeInfo?,
        packageName: String,
        screenWidth: Int,
        screenHeight: Int
    ): ScreenSnapshot {
        if (root == null) {
            return ScreenSnapshot(
                packageName = packageName,
                nodes = emptyList(),
                treeText = "(empty screen tree — enable Accessibility or wait for window load)",
                signature = "empty:$packageName",
                hasUnlabeledControls = true,
                screenWidth = screenWidth,
                screenHeight = screenHeight
            )
        }

        val items = mutableListOf<UiNodeItem>()
        walk(root, 0, screenWidth, screenHeight, items)

        var unlabeledCount = 0
        var passwordFound = false

        val sb = StringBuilder()
        sb.appendLine("APP: $packageName | SCREEN: ${screenWidth}x${screenHeight} | ELEMENTS: ${items.size}")
        for (item in items) {
            if (item.isPassword) passwordFound = true
            if (item.clickable && item.text.isBlank() && item.contentDesc.isBlank() &&
                item.resourceId.isBlank() && item.bounds.width() >= 48 && item.bounds.height() >= 48
            ) {
                unlabeledCount++
            }
            val flags = buildList {
                if (item.clickable) add("click")
                if (item.editable) add("edit")
                if (item.scrollable) add("scroll")
                if (item.focused) add("focus")
                if (item.isPassword) add("pwd")
            }.joinToString(",")

            val shortCls = item.className.substringAfterLast(".")
            val shortRes = item.resourceId.substringAfterLast("/").take(28)
            val txt = if (item.isPassword) "[HIDDEN_PASSWORD]" else item.text.replace("\n", " ").trim().take(72)
            val desc = item.contentDesc.replace("\n", " ").trim().take(52)

            sb.append("[${item.id}] $shortCls")
            if (flags.isNotEmpty()) sb.append(" ($flags)")
            if (txt.isNotEmpty()) sb.append(" text=\"$txt\"")
            if (desc.isNotEmpty() && desc != txt) sb.append(" desc=\"$desc\"")
            if (shortRes.isNotEmpty()) sb.append(" id=$shortRes")
            sb.appendLine(" @(${item.bounds.centerX()},${item.bounds.centerY()})")
        }

        val sigInput = "$packageName|" + items.joinToString("|") {
            "${it.id}:${if (it.isPassword) "P" else it.text.take(18)}:${it.bounds.centerX() / 10},${it.bounds.centerY() / 10}"
        }

        return ScreenSnapshot(
            packageName = packageName,
            nodes = items,
            treeText = sb.toString().trimEnd(),
            signature = sha256Short(sigInput),
            hasUnlabeledControls = unlabeledCount >= 6 || items.size <= 2,
            hasPasswordField = passwordFound,
            screenWidth = screenWidth,
            screenHeight = screenHeight
        )
    }

    /**
     * Re-locates a live AccessibilityNodeInfo matching a previously serialized UiNodeItem
     * so direct ACTION_CLICK / ACTION_SET_TEXT / ACTION_IME_ENTER execute reliably.
     */
    fun findLiveNode(root: AccessibilityNodeInfo?, target: UiNodeItem): AccessibilityNodeInfo? {
        if (root == null) return null
        return findRecursive(root, target, 0)
    }

    private fun findRecursive(
        node: AccessibilityNodeInfo?,
        target: UiNodeItem,
        depth: Int
    ): AccessibilityNodeInfo? {
        if (node == null || depth > MAX_DEPTH) return null
        val rect = Rect()
        node.getBoundsInScreen(rect)
        val sameBounds = kotlin.math.abs(rect.centerX() - target.bounds.centerX()) <= 18 &&
            kotlin.math.abs(rect.centerY() - target.bounds.centerY()) <= 18
        if (sameBounds) {
            val resId = node.viewIdResourceName.orEmpty()
            val cls = node.className?.toString().orEmpty()
            val resOk = target.resourceId.isBlank() || resId == target.resourceId
            val clsOk = cls == target.className || node.isClickable == target.clickable
            if (resOk && clsOk && (node.isClickable || node.isEditable || node.isScrollable || !target.clickable)) {
                return node
            }
        }
        for (i in 0 until node.childCount) {
            val hit = findRecursive(node.getChild(i), target, depth + 1)
            if (hit != null) return hit
        }
        return null
    }

    private fun walk(
        node: AccessibilityNodeInfo?,
        depth: Int,
        screenW: Int,
        screenH: Int,
        out: MutableList<UiNodeItem>
    ) {
        if (node == null || depth > MAX_DEPTH || out.size >= MAX_NODES) return
        if (!node.isVisibleToUser) return

        val rect = Rect()
        node.getBoundsInScreen(rect)
        val inViewport = rect.width() > 4 && rect.height() > 4 &&
            rect.right > 0 && rect.bottom > 0 && rect.left < screenW && rect.top < screenH

        val isPwd = node.isPassword
        val text = if (isPwd) "" else node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val resId = node.viewIdResourceName?.trim().orEmpty()
        val clickable = node.isClickable
        val editable = node.isEditable
        val scrollable = node.isScrollable

        val isInteresting = inViewport && (
            clickable || editable || scrollable || isPwd || text.isNotEmpty() || desc.isNotEmpty()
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
                focused = node.isFocused,
                isPassword = isPwd
            )
        }

        val childCount = node.childCount
        for (i in 0 until childCount) {
            if (out.size >= MAX_NODES) break
            val child = node.getChild(i) ?: continue
            walk(child, depth + 1, screenW, screenH, out)
        }
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.take(6).joinToString("") { "%02x".format(it) }
    }
}
