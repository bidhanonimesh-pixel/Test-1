package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * AccessibilityService providing screen node inspection, gesture tapping,
 * scrolling, text injection, and permitted app launching.
 */
class OmniAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        VoiceStateBus.update { it.copy(isAccessibilityConnected = true) }
        VoiceStateBus.appendLog("Accessibility Service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString().orEmpty()
        if (pkg.isNotBlank() && pkg != VoiceStateBus.telemetry.value.activePackage) {
            VoiceStateBus.update { it.copy(activePackage = pkg) }
        }
    }

    override fun onInterrupt() {
        VoiceStateBus.appendLog("Accessibility Service interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
        }
        VoiceStateBus.update { it.copy(isAccessibilityConnected = false) }
    }

    fun scrollScreen(forward: Boolean = true): Boolean {
        val root = rootInActiveWindow ?: return false
        val action = if (forward) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        val scrollable = findScrollableNode(root)
        val ok = scrollable?.performAction(action) == true
        if (!ok) {
            val metrics = resources.displayMetrics
            val startY = if (forward) metrics.heightPixels * 0.72f else metrics.heightPixels * 0.30f
            val endY = if (forward) metrics.heightPixels * 0.28f else metrics.heightPixels * 0.72f
            performSwipe(metrics.widthPixels / 2f, startY, metrics.widthPixels / 2f, endY)
        }
        VoiceStateBus.appendLog(if (forward) "Scrolled down" else "Scrolled up")
        return true
    }

    fun clickNodeByText(targetText: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val matches = root.findAccessibilityNodeInfosByText(targetText)
        for (node in matches) {
            if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                VoiceStateBus.appendLog("Clicked: $targetText")
                return true
            }
            var parent = node.parent
            while (parent != null) {
                if (parent.isClickable && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    VoiceStateBus.appendLog("Clicked parent of: $targetText")
                    return true
                }
                parent = parent.parent
            }
        }
        return false
    }

    fun typeIntoFocusedField(text: String): Boolean {
        val root = rootInActiveWindow ?: return OmniKeyboardService.commitAiText(text, false)
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focused != null) {
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            val ok = focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            if (ok) {
                VoiceStateBus.appendLog("Typed via Accessibility: $text")
                return true
            }
        }
        val imeOk = OmniKeyboardService.commitAiText(text, false)
        if (imeOk) {
            VoiceStateBus.appendLog("Typed via AI Keyboard: $text")
        }
        return imeOk
    }

    fun performTap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 80)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    private fun performSwipe(x1: Float, y1: Float, x2: Float, y2: Float): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 280)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun summarizeActiveScreen(): String {
        val root = rootInActiveWindow ?: return "No active window readable"
        val items = mutableListOf<String>()
        collectTextNodes(root, items, 12)
        return if (items.isEmpty()) "Screen active (${root.packageName})" else items.joinToString(" • ")
    }

    private fun findScrollableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val found = findScrollableNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun collectTextNodes(node: AccessibilityNodeInfo?, out: MutableList<String>, limit: Int) {
        if (node == null || out.size >= limit) return
        val txt = node.text?.toString()?.trim().orEmpty()
        if (txt.length in 2..40) out.add(txt)
        for (i in 0 until node.childCount) {
            if (out.size >= limit) break
            collectTextNodes(node.getChild(i), out, limit)
        }
    }

    companion object {
        @Volatile
        var instance: OmniAccessibilityService? = null
            private set

        fun launchAppByName(context: Context, query: String): Boolean {
            val pm = context.packageManager
            val lower = query.lowercase()
            val knownPackages = listOf(
                "whatsapp" to "com.whatsapp",
                "youtube" to "com.google.android.youtube",
                "chrome" to "com.android.chrome",
                "settings" to "com.android.settings",
                "facebook" to "com.facebook.katana",
                "instagram" to "com.instagram.android",
                "telegram" to "org.telegram.messenger"
            )
            val targetPkg = knownPackages.firstOrNull { lower.contains(it.first) }?.second
            if (targetPkg != null) {
                val launch = pm.getLaunchIntentForPackage(targetPkg)
                if (launch != null) {
                    return try {
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(launch)
                        VoiceStateBus.appendLog("Launched app: $targetPkg")
                        true
                    } catch (e: Exception) {
                        VoiceStateBus.appendLog("Failed to launch $targetPkg: ${e.message}")
                        false
                    }
                }
            }
            return false
        }
    }
}
