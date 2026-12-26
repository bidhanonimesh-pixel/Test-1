package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

data class ScreenItem(
    val index: Int,
    val label: String,
    val bounds: Rect,
    val isClickable: Boolean,
    val isEditable: Boolean
)

/**
 * AccessibilityService providing screen node indexing, contentDescription-aware
 * tapping, ordinal card selection (e.g. 1st/2nd YouTube video), double-tap seek
 * gestures, global navigation, smart text injection, and Bengali/English app launching.
 */
class OmniAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())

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
        return try {
            val root = rootInActiveWindow ?: return false
            val action = if (forward) {
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            } else {
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            }
            val scrollable = findScrollableNode(root)
            val ok = scrollable?.performAction(action) == true
            val metrics = resources.displayMetrics
            if (!ok) {
                val startY = if (forward) metrics.heightPixels * 0.72f else metrics.heightPixels * 0.30f
                val endY = if (forward) metrics.heightPixels * 0.28f else metrics.heightPixels * 0.72f
                performSwipe(metrics.widthPixels / 2f, startY, metrics.widthPixels / 2f, endY)
            }
            VoiceStateBus.update {
                it.copy(cursorXFrac = 0.50f, cursorYFrac = if (forward) 0.72f else 0.28f)
            }
            VoiceStateBus.appendLog(if (forward) "Scrolled down" else "Scrolled up")
            true
        } catch (e: Exception) {
            VoiceStateBus.appendLog("Scroll failed: ${e.message}")
            false
        }
    }

    fun clickNodeByText(targetText: String): Boolean {
        val query = targetText.trim().lowercase()
        if (query.isBlank()) return false
        return try {
            val root = rootInActiveWindow ?: return false
            // 1. Fast framework text lookup
            val matches = root.findAccessibilityNodeInfosByText(targetText).orEmpty()
            for (node in matches) {
                if (clickNodeOrAncestor(node, targetText)) return true
            }
            // 2. Full tree scan checking BOTH node.text and node.contentDescription
            val matchedNode = findNodeByTextOrDescription(root, query)
            if (matchedNode != null && clickNodeOrAncestor(matchedNode, targetText)) {
                return true
            }
            false
        } catch (e: Exception) {
            VoiceStateBus.appendLog("Click failed for '$targetText': ${e.message}")
            false
        }
    }

    fun clickAnyMatching(candidates: List<String>): Boolean {
        for (candidate in candidates) {
            if (clickNodeByText(candidate)) return true
        }
        return false
    }

    /**
     * Taps the Nth (1-based) large content item on screen (e.g., YouTube videos,
     * Facebook posts, search results), sorted top-to-bottom while skipping small
     * toolbar/bottom-bar icons.
     */
    fun clickNthContentCard(oneBasedIndex: Int): Boolean {
        return try {
            val root = rootInActiveWindow ?: return false
            val metrics = resources.displayMetrics
            val w = metrics.widthPixels.coerceAtLeast(1)
            val h = metrics.heightPixels.coerceAtLeast(1)
            val minTop = (h * 0.10f).toInt()
            val maxBottom = (h * 0.90f).toInt()
            val minWidth = (w * 0.45f).toInt()
            val minHeight = (h * 0.08f).toInt()

            val cards = mutableListOf<AccessibilityNodeInfo>()
            collectContentCards(root, minTop, maxBottom, minWidth, minHeight, cards)

            // Sort top-to-bottom and deduplicate overlapping bounds
            val sorted = cards.mapNotNull { node ->
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (rect.width() >= minWidth && rect.height() >= minHeight) node to rect else null
            }.sortedBy { it.second.top }

            val distinct = mutableListOf<Pair<AccessibilityNodeInfo, Rect>>()
            for (pair in sorted) {
                val overlaps = distinct.any { existing ->
                    kotlin.math.abs(existing.second.centerY() - pair.second.centerY()) < minHeight / 2
                }
                if (!overlaps) distinct.add(pair)
            }

            if (distinct.isEmpty()) {
                VoiceStateBus.appendLog("No large content cards found on screen")
                return false
            }

            val idx = (oneBasedIndex - 1).coerceIn(0, distinct.lastIndex)
            val (targetNode, rect) = distinct[idx]
            updateCursorFromRect(rect)

            val clicked = try {
                targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            } catch (_: Exception) {
                false
            }
            if (!clicked) {
                performTap(rect.exactCenterX(), rect.exactCenterY())
            }
            VoiceStateBus.appendLog("Opened item #${idx + 1} (${rect.centerX()},${rect.centerY()})")
            true
        } catch (e: Exception) {
            VoiceStateBus.appendLog("Ordinal click failed: ${e.message}")
            false
        }
    }

    /**
     * Performs YouTube-style double-tap seek gestures on the right (forward)
     * or left (rewind) side of the video player area.
     */
    fun doubleTapSeek(forward: Boolean, seconds: Int): Boolean {
        return try {
            val metrics = resources.displayMetrics
            val x = if (forward) metrics.widthPixels * 0.80f else metrics.widthPixels * 0.20f
            val y = metrics.heightPixels * 0.24f
            val doubleTaps = (seconds / 10).coerceIn(1, 10)
            VoiceStateBus.update {
                it.copy(
                    cursorXFrac = if (forward) 0.80f else 0.20f,
                    cursorYFrac = 0.24f
                )
            }
            // Total taps = doubleTaps + 1 (YouTube triggers 10s on double tap, then +10s per subsequent tap)
            val totalTaps = doubleTaps + 1
            for (i in 0 until totalTaps) {
                val delayMs = i * 115L
                mainHandler.postDelayed({
                    try {
                        performTap(x, y, durationMs = 45L)
                    } catch (_: Exception) {
                    }
                }, delayMs)
            }
            VoiceStateBus.appendLog(
                if (forward) "Seeked forward ~${doubleTaps * 10}s" else "Rewound ~${doubleTaps * 10}s"
            )
            true
        } catch (e: Exception) {
            VoiceStateBus.appendLog("Seek gesture failed: ${e.message}")
            false
        }
    }

    fun performGlobalNav(action: Int, label: String): Boolean {
        return try {
            val ok = performGlobalAction(action)
            if (ok) {
                VoiceStateBus.appendLog("Global Nav: $label")
            }
            ok
        } catch (e: Exception) {
            VoiceStateBus.appendLog("Global Nav failed ($label): ${e.message}")
            false
        }
    }

    fun typeIntoFocusedField(text: String, clearFirst: Boolean = false): Boolean {
        return try {
            val root = rootInActiveWindow ?: return OmniKeyboardService.commitAiText(text, clearFirst)
            val target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?: findFirstEditableNode(root)
            if (target != null) {
                val rect = Rect()
                target.getBoundsInScreen(rect)
                updateCursorFromRect(rect)
                try {
                    target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                    target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                } catch (_: Exception) {
                }
                val args = Bundle().apply {
                    putCharSequence(
                        AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                        if (clearFirst && text.isEmpty()) "" else text
                    )
                }
                val ok = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                if (ok) {
                    VoiceStateBus.appendLog(
                        if (text.isEmpty()) "Cleared input field" else "Typed via Accessibility: $text"
                    )
                    return true
                }
            }
            val imeOk = OmniKeyboardService.commitAiText(text, clearFirst)
            if (imeOk) {
                VoiceStateBus.appendLog(
                    if (text.isEmpty()) "Cleared via AI Keyboard" else "Typed via AI Keyboard: $text"
                )
            }
            imeOk
        } catch (e: Exception) {
            VoiceStateBus.appendLog("Type failed: ${e.message}")
            OmniKeyboardService.commitAiText(text, clearFirst)
        }
    }

    fun readScreenItems(limit: Int = 20): List<ScreenItem> {
        return try {
            val root = rootInActiveWindow ?: return emptyList()
            val items = mutableListOf<ScreenItem>()
            collectScreenItems(root, items, limit)
            items
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun captureScreenSnapshot(): String {
        return try {
            val root = rootInActiveWindow
            if (root == null) {
                VoiceStateBus.update {
                    it.copy(lastScreenSummary = "কোনো সক্রিয় স্ক্রিন পড়া যায়নি", detectedScreenItems = 0)
                }
                return "এখন স্ক্রিনটা পড়া যাচ্ছে না।"
            }
            val items = readScreenItems(limit = 16)
            val pkg = root.packageName?.toString().orEmpty().ifBlank { "active app" }
            val summary = if (items.isEmpty()) {
                "অ্যাপ খোলা আছে ($pkg), তবে পড়ার মতো কোনো লেখা পাওয়া যায়নি।"
            } else {
                items.take(10).joinToString(" • ") { it.label }
            }
            VoiceStateBus.update {
                it.copy(
                    activePackage = pkg,
                    lastScreenSummary = summary,
                    detectedScreenItems = items.size
                )
            }
            VoiceStateBus.appendLog("Read ${items.size} screen items from $pkg")
            summary
        } catch (e: Exception) {
            VoiceStateBus.appendLog("Screen read failed: ${e.message}")
            "স্ক্রিন পড়তে সমস্যা হয়েছে।"
        }
    }

    fun summarizeActiveScreen(): String = captureScreenSnapshot()

    fun performTap(x: Float, y: Float, durationMs: Long = 80L): Boolean {
        return try {
            val path = Path().apply { moveTo(x, y) }
            val stroke = GestureDescription.StrokeDescription(path, 0, durationMs)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            dispatchGesture(gesture, null, null)
        } catch (_: Exception) {
            false
        }
    }

    private fun performSwipe(x1: Float, y1: Float, x2: Float, y2: Float): Boolean {
        return try {
            val path = Path().apply {
                moveTo(x1, y1)
                lineTo(x2, y2)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0, 280)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            dispatchGesture(gesture, null, null)
        } catch (_: Exception) {
            false
        }
    }

    private fun clickNodeOrAncestor(node: AccessibilityNodeInfo, label: String): Boolean {
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            updateCursorFromRect(rect)
            VoiceStateBus.appendLog("Clicked: $label")
            return true
        }
        var parent = node.parent
        var depth = 0
        while (parent != null && depth < 5) {
            if (parent.isClickable && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                val pRect = Rect()
                parent.getBoundsInScreen(pRect)
                updateCursorFromRect(pRect)
                VoiceStateBus.appendLog("Clicked parent of: $label")
                return true
            }
            parent = parent.parent
            depth++
        }
        // Fallback: tap exact center bounds if clickable ancestor wasn't exposed
        if (rect.width() > 4 && rect.height() > 4) {
            updateCursorFromRect(rect)
            val ok = performTap(rect.exactCenterX(), rect.exactCenterY())
            if (ok) {
                VoiceStateBus.appendLog("Tapped bounds of: $label")
                return true
            }
        }
        return false
    }

    private fun updateCursorFromRect(rect: Rect) {
        val metrics = resources.displayMetrics
        val w = metrics.widthPixels.coerceAtLeast(1).toFloat()
        val h = metrics.heightPixels.coerceAtLeast(1).toFloat()
        VoiceStateBus.update {
            it.copy(
                cursorXFrac = (rect.exactCenterX() / w).coerceIn(0.05f, 0.95f),
                cursorYFrac = (rect.exactCenterY() / h).coerceIn(0.05f, 0.95f)
            )
        }
    }

    private fun findNodeByTextOrDescription(
        node: AccessibilityNodeInfo?,
        queryLower: String
    ): AccessibilityNodeInfo? {
        if (node == null) return null
        val txt = node.text?.toString()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
        if ((txt.isNotBlank() && txt.contains(queryLower)) || (desc.isNotBlank() && desc.contains(queryLower))) {
            return node
        }
        for (i in 0 until node.childCount) {
            val found = findNodeByTextOrDescription(node.getChild(i), queryLower)
            if (found != null) return found
        }
        return null
    }

    private fun findFirstEditableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            val found = findFirstEditableNode(node.getChild(i))
            if (found != null) return found
        }
        return null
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

    private fun collectContentCards(
        node: AccessibilityNodeInfo?,
        minTop: Int,
        maxBottom: Int,
        minWidth: Int,
        minHeight: Int,
        out: MutableList<AccessibilityNodeInfo>
    ) {
        if (node == null || out.size >= 24) return
        if (node.isVisibleToUser && node.isClickable && !node.isScrollable) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (rect.top >= minTop && rect.bottom <= maxBottom &&
                rect.width() >= minWidth && rect.height() >= minHeight
            ) {
                out.add(node)
                return
            }
        }
        for (i in 0 until node.childCount) {
            collectContentCards(node.getChild(i), minTop, maxBottom, minWidth, minHeight, out)
        }
    }

    private fun collectScreenItems(
        node: AccessibilityNodeInfo?,
        out: MutableList<ScreenItem>,
        limit: Int
    ) {
        if (node == null || out.size >= limit) return
        if (node.isVisibleToUser) {
            val rawLabel = node.text?.toString()?.trim().orEmpty()
                .ifBlank { node.contentDescription?.toString()?.trim().orEmpty() }
            if (rawLabel.length in 2..60 && out.none { it.label == rawLabel }) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                out.add(
                    ScreenItem(
                        index = out.size + 1,
                        label = rawLabel,
                        bounds = rect,
                        isClickable = node.isClickable,
                        isEditable = node.isEditable
                    )
                )
            }
        }
        for (i in 0 until node.childCount) {
            if (out.size >= limit) break
            collectScreenItems(node.getChild(i), out, limit)
        }
    }

    companion object {
        @Volatile
        var instance: OmniAccessibilityService? = null
            private set

        fun startActivitySafely(context: Context, intent: Intent): Boolean {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val a11y = instance
            if (a11y != null) {
                try {
                    a11y.startActivity(intent)
                    return true
                } catch (_: Exception) {
                }
            }
            return try {
                context.startActivity(intent)
                true
            } catch (e: Exception) {
                VoiceStateBus.appendLog("Activity launch failed: ${e.message}")
                false
            }
        }

        fun launchAppByName(context: Context, query: String): Boolean {
            val pm = context.packageManager
            val lower = query.lowercase()
            val knownAliases = listOf(
                Triple(listOf("youtube music", "ইউটিউব মিউজিক"), "com.google.android.apps.youtube.music", "https://music.youtube.com"),
                Triple(listOf("youtube", "ইউটিউব", "yt", "ইয়ুটিউব"), "com.google.android.youtube", "https://www.youtube.com"),
                Triple(listOf("whatsapp business", "হোয়াটসঅ্যাপ বিজনেস"), "com.whatsapp.w4b", "https://api.whatsapp.com"),
                Triple(listOf("whatsapp", "হোয়াটসঅ্যাপ", "হোয়াটসঅ্যাপ", "ওয়াটসঅ্যাপ", "ওয়াটসঅ্যাপ"), "com.whatsapp", "https://api.whatsapp.com"),
                Triple(listOf("facebook", "ফেসবুক", "fb"), "com.facebook.katana", "https://www.facebook.com"),
                Triple(listOf("instagram", "ইনস্টাগ্রাম", "insta"), "com.instagram.android", "https://www.instagram.com"),
                Triple(listOf("messenger", "মেসেঞ্জার"), "com.facebook.orca", "https://www.messenger.com"),
                Triple(listOf("chrome", "ক্রোম", "browser", "ব্রাউজার"), "com.android.chrome", "https://www.google.com"),
                Triple(listOf("telegram", "টেলিগ্রাম"), "org.telegram.messenger", "https://web.telegram.org"),
                Triple(listOf("gmail", "জিমেইল", "ইমেইল", "email"), "com.google.android.gm", null),
                Triple(listOf("settings", "সেটিংস", "সেটিং"), "com.android.settings", null),
                Triple(listOf("clock", "ঘড়ি", "অ্যালার্ম", "এলার্ম"), "com.google.android.deskclock", null),
                Triple(listOf("calendar", "ক্যালেন্ডার"), "com.google.android.calendar", null),
                Triple(listOf("spotify", "স্পটিফাই"), "com.spotify.music", "https://open.spotify.com"),
                Triple(listOf("camera", "ক্যামেরা"), "com.android.camera2", null),
                Triple(listOf("files", "ফাইল ম্যানেজার", "ফাইলস"), "com.google.android.apps.nbu.files", null),
                Triple(listOf("calculator", "ক্যালকুলেটর"), "com.google.android.calculator", null)
            )

            val aliasMatch = knownAliases.firstOrNull { (keys, _, _) ->
                keys.any { lower.contains(it) }
            }

            if (aliasMatch != null) {
                val (_, pkg, fallbackUrl) = aliasMatch
                val launch = try { pm.getLaunchIntentForPackage(pkg) } catch (_: Exception) { null }
                if (launch != null && startLaunchIntent(context, launch, pkg)) {
                    return true
                }
                if (pkg == "com.whatsapp") {
                    val waBiz = try { pm.getLaunchIntentForPackage("com.whatsapp.w4b") } catch (_: Exception) { null }
                    if (waBiz != null && startLaunchIntent(context, waBiz, "com.whatsapp.w4b")) return true
                }
                if (pkg == "com.android.settings") {
                    val sIntent = Intent(android.provider.Settings.ACTION_SETTINGS)
                    if (startActivitySafely(context, sIntent)) {
                        VoiceStateBus.appendLog("Opened System Settings")
                        return true
                    }
                }
                if (fallbackUrl != null) {
                    val webIntent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(fallbackUrl))
                    if (startActivitySafely(context, webIntent)) {
                        VoiceStateBus.appendLog("Opened web fallback: $fallbackUrl")
                        return true
                    }
                }
            }

            // Dynamic lookup against all launchable installed apps
            return try {
                val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                }
                val resolved = pm.queryIntentActivities(mainIntent, 0)
                val match = resolved.firstOrNull { info ->
                    val label = info.loadLabel(pm).toString().lowercase()
                    label.length >= 2 && lower.contains(label)
                }
                if (match != null) {
                    val pkg = match.activityInfo.packageName
                    val launch = pm.getLaunchIntentForPackage(pkg)
                    if (launch != null) startLaunchIntent(context, launch, pkg) else false
                } else {
                    false
                }
            } catch (_: Exception) {
                false
            }
        }

        private fun startLaunchIntent(context: Context, intent: Intent, pkg: String): Boolean {
            val ok = startActivitySafely(context, intent)
            if (ok) {
                VoiceStateBus.appendLog("Launched app: $pkg")
            }
            return ok
        }
    }
}
