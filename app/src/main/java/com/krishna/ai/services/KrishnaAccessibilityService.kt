package com.krishna.ai.services

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.krishna.ai.core.KrishnaRuntimeState
import com.krishna.ai.core.LogLevel
import com.krishna.ai.core.SecurityPolicy

class KrishnaAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        KrishnaRuntimeState.setAccessibilityConnected(true)
        KrishnaRuntimeState.addLog("ACCESS", "AccessibilityService connected", LogLevel.OK)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString().orEmpty()
        if (pkg.isNotBlank() && pkg != packageName) {
            KrishnaRuntimeState.setActivePackage(pkg)
            if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
                com.krishna.ai.automation.SchoolStealthManager.shouldBlock(this, pkg)
            ) {
                val settings = com.krishna.ai.data.SecureSettingsStore(this)
                performGlobalAction(GLOBAL_ACTION_HOME)
                com.krishna.ai.automation.SchoolStealthManager.showLockOverlayBriefly(
                    this,
                    settings.assistantName,
                    settings.stealthUnlockAtMs
                )
                KrishnaRuntimeState.addLog("STEALTH", "Blocked locked app: $pkg", LogLevel.WARN)
            }
        }
    }

    override fun onInterrupt() {
        KrishnaRuntimeState.addLog("ACCESS", "AccessibilityService interrupted", LogLevel.WARN)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        KrishnaRuntimeState.setAccessibilityConnected(false)
        super.onDestroy()
    }

    fun currentPackageName(): String =
        rootInActiveWindow?.packageName?.toString()
            ?: KrishnaRuntimeState.activePackage.value

    fun captureScreenSummary(maxNodes: Int = 45): String {
        val root = rootInActiveWindow ?: return "(no active window accessible)"
        val pkg = root.packageName?.toString().orEmpty()
        if (SecurityPolicy.isPackageBlocked(pkg)) {
            return "[SECURITY_BLOCKED_APP: $pkg — screen contents hidden]"
        }

        val lines = mutableListOf<String>()
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || lines.size >= maxNodes || depth > 14) return
            val label = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val interesting = label.isNotEmpty() || desc.isNotEmpty() || node.isEditable || node.isClickable

            if (interesting) {
                val safeLabel = if (node.isPassword) "[PASSWORD_FIELD]" else SecurityPolicy.redactOtpAndSecrets(label)
                val safeDesc = if (node.isPassword) "" else SecurityPolicy.redactOtpAndSecrets(desc)
                val flags = buildList {
                    if (node.isClickable) add("click")
                    if (node.isEditable) add("edit")
                    if (node.isPassword) add("pwd")
                }.joinToString(",")
                val textPart = when {
                    safeLabel.isNotEmpty() && safeDesc.isNotEmpty() -> "\"$safeLabel\" ($safeDesc)"
                    safeLabel.isNotEmpty() -> "\"$safeLabel\""
                    safeDesc.isNotEmpty() -> "desc=\"$safeDesc\""
                    else -> node.className?.toString()?.substringAfterLast('.') ?: "node"
                }
                val idShort = node.viewIdResourceName?.substringAfterLast('/')?.let { " id=$it" }.orEmpty()
                lines += "- $textPart [$flags]$idShort"
            }

            for (i in 0 until node.childCount) {
                walk(node.getChild(i), depth + 1)
            }
        }
        walk(root, 0)
        return if (lines.isEmpty()) "(screen has no readable text nodes)" else lines.joinToString("\n")
    }

    fun clickNodeByText(targetText: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val pkg = root.packageName?.toString().orEmpty()
        if (SecurityPolicy.isPackageBlocked(pkg)) return false
        val query = targetText.trim()
        if (query.isEmpty()) return false

        val match = findMatchingNode(root) { node ->
            !node.isPassword && (
                node.text?.toString()?.contains(query, ignoreCase = true) == true ||
                    node.contentDescription?.toString()?.contains(query, ignoreCase = true) == true
                )
        } ?: return false

        var clickable: AccessibilityNodeInfo? = match
        while (clickable != null && !clickable.isClickable) clickable = clickable.parent
        if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true

        val rect = Rect()
        match.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            val path = Path().apply { moveTo(rect.centerX().toFloat(), rect.centerY().toFloat()) }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, 80))
                .build()
            return dispatchGesture(gesture, null, null)
        }
        return false
    }

    fun typeTextIntoField(text: String, hint: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val pkg = root.packageName?.toString().orEmpty()
        if (SecurityPolicy.isPackageBlocked(pkg)) return false

        val hintedNode = if (hint.isNotBlank()) {
            findMatchingNode(root) { node ->
                node.isEditable && !node.isPassword && (
                    node.hintText?.toString()?.contains(hint, ignoreCase = true) == true ||
                        node.text?.toString()?.contains(hint, ignoreCase = true) == true ||
                        node.contentDescription?.toString()?.contains(hint, ignoreCase = true) == true ||
                        node.viewIdResourceName?.contains(hint, ignoreCase = true) == true
                    )
            }
        } else {
            null
        }
        val targetNode = hintedNode
            ?: findMatchingNode(root) { node -> node.isEditable && !node.isPassword }
            ?: return false

        targetNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun isActiveFieldPassword(): Boolean {
        val root = rootInActiveWindow ?: return false
        return root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.isPassword == true
    }

    fun scroll(direction: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val scrollable = findMatchingNode(root) { it.isScrollable } ?: return false
        val action = if (direction.equals("up", ignoreCase = true)) {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        } else AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        return scrollable.performAction(action)
    }

    fun pressBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun pressHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    private fun findMatchingNode(
        root: AccessibilityNodeInfo?,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        if (root == null) return null
        if (predicate(root)) return root
        for (i in 0 until root.childCount) {
            val found = findMatchingNode(root.getChild(i), predicate)
            if (found != null) return found
        }
        return null
    }

    companion object {
        @Volatile
        var instance: KrishnaAccessibilityService? = null
            private set
    }
}
