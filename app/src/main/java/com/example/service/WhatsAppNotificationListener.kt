package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class WhatsAppMessageRecord(
    val id: String,
    val sender: String,
    val groupName: String,
    val isGroup: Boolean,
    val text: String,
    val timestamp: Long,
    val packageName: String,
    val hasReplyAction: Boolean
)

private data class CachedReplyTarget(
    val pendingIntent: PendingIntent,
    val remoteInput: RemoteInput,
    val sender: String,
    val groupName: String,
    val isGroup: Boolean,
    val updatedAt: Long
)

/**
 * Real NotificationListenerService for WhatsApp & WhatsApp Business.
 * - Reads incoming direct & group messages in real time.
 * - Caches RemoteInput reply intents for instant background auto-reply & voice replies.
 * - Generates structured digests of group/chat messages for AI summarization.
 */
class WhatsAppNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
        VoiceStateBus.appendLog("WhatsApp Notification Reader connected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        isConnected = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg !in WHATSAPP_PACKAGES) return

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val convTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty()
        val isGroup = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false) ||
            convTitle.isNotBlank() ||
            rawTitle.contains(" @ ") ||
            (rawTitle.contains(":") && rawTitle.length > 3)

        var sender = rawTitle
        var groupName = convTitle
        var messageText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()

        // Extract latest message from MessagingStyle bundle if present
        val msgBundles = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES, Bundle::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        }
        val lastBundle = msgBundles?.lastOrNull() as? Bundle
        if (lastBundle != null) {
            val bundleSender = lastBundle.getCharSequence("sender")?.toString()?.trim().orEmpty()
            val bundleText = lastBundle.getCharSequence("text")?.toString()?.trim().orEmpty()
            if (bundleSender.isNotBlank()) sender = bundleSender
            if (bundleText.isNotBlank()) messageText = bundleText
        }

        if (isGroup && groupName.isBlank() && rawTitle.contains(":")) {
            val parts = rawTitle.split(":", limit = 2)
            groupName = parts[0].trim()
            if (sender == rawTitle) sender = parts[1].trim()
        } else if (isGroup && groupName.isBlank() && rawTitle.contains(" @ ")) {
            val parts = rawTitle.split(" @ ", limit = 2)
            sender = parts[0].trim()
            groupName = parts[1].trim()
        }

        if (messageText.isBlank() || messageText.equals("Checking for new messages", ignoreCase = true)) {
            return
        }
        if (sender.equals("You", ignoreCase = true) || sender.equals("আপনি", ignoreCase = true)) {
            return
        }

        // Capture inline RemoteInput reply action
        val replyAction = notification.actions?.firstOrNull { action ->
            action.remoteInputs?.isNotEmpty() == true && action.actionIntent != null
        }
        val remoteInput = replyAction?.remoteInputs?.firstOrNull()
        val key = if (isGroup && groupName.isNotBlank()) groupName else sender
        val now = System.currentTimeMillis()

        if (replyAction != null && remoteInput != null && key.isNotBlank()) {
            replyTargets[key.lowercase()] = CachedReplyTarget(
                pendingIntent = replyAction.actionIntent,
                remoteInput = remoteInput,
                sender = sender,
                groupName = groupName,
                isGroup = isGroup,
                updatedAt = now
            )
            // Also index by individual sender for direct lookups
            if (sender.isNotBlank()) {
                replyTargets[sender.lowercase()] = replyTargets[key.lowercase()]!!
            }
        }

        val recordId = "${sbn.key}_${now}_${messageText.hashCode()}"
        val record = WhatsAppMessageRecord(
            id = recordId,
            sender = sender.ifBlank { "Unknown" },
            groupName = groupName,
            isGroup = isGroup,
            text = messageText,
            timestamp = now,
            packageName = pkg,
            hasReplyAction = replyAction != null && remoteInput != null
        )

        // Deduplicate identical consecutive notifications
        val current = _messages.value
        val duplicate = current.firstOrNull {
            it.sender == record.sender &&
                it.groupName == record.groupName &&
                it.text == record.text &&
                (now - it.timestamp) < 5_000L
        }
        if (duplicate != null) return

        _messages.value = (listOf(record) + current).take(120)
        VoiceStateBus.appendLog(
            if (isGroup && groupName.isNotBlank()) "WA [$groupName] $sender: ${messageText.take(40)}"
            else "WA $sender: ${messageText.take(45)}"
        )

        // Automatic background reply if enabled by user (with 45s per-target cooldown)
        if (autoReplyEnabled && record.hasReplyAction) {
            val allow = if (isGroup) groupAutoReplyEnabled else true
            if (allow) {
                val targetKey = key.lowercase()
                val lastSent = lastAutoReplyAtMs[targetKey] ?: 0L
                if (now - lastSent > AUTO_REPLY_COOLDOWN_MS) {
                    val replyBody = autoReplyTemplate
                        .replace("{sender}", sender.ifBlank { "বন্ধু" })
                        .ifBlank { "হ্যালো! আমি এখন একটু ব্যস্ত আছি, একটু পরেই উত্তর দিচ্ছি।" }
                    val sent = sendInlineReply(this, key, replyBody)
                    if (sent) {
                        lastAutoReplyAtMs[targetKey] = now
                        VoiceStateBus.appendLog("WA Auto-Reply -> $key")
                    }
                }
            }
        }
    }

    companion object {
        private val WHATSAPP_PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")
        private const val AUTO_REPLY_COOLDOWN_MS = 45_000L

        @Volatile
        var isConnected: Boolean = false
            private set

        @Volatile
        var autoReplyEnabled: Boolean = true

        @Volatile
        var groupAutoReplyEnabled: Boolean = false

        @Volatile
        var autoReplyTemplate: String = "হ্যালো {sender}, আমি এখন একটু ব্যস্ত। আমার অ্যাসিস্ট্যান্ট মেসেজটা দেখে নিয়েছে, শীঘ্রই রিপ্লাই দেবো!"

        private val replyTargets = LinkedHashMap<String, CachedReplyTarget>()
        private val lastAutoReplyAtMs = HashMap<String, Long>()

        private val _messages = MutableStateFlow<List<WhatsAppMessageRecord>>(emptyList())
        val messages: StateFlow<List<WhatsAppMessageRecord>> = _messages.asStateFlow()

        fun latestTargetName(): String? = replyTargets.values.maxByOrNull { it.updatedAt }?.let {
            if (it.isGroup && it.groupName.isNotBlank()) it.groupName else it.sender
        }

        fun sendInlineReply(context: Context, contactOrGroupQuery: String, replyText: String): Boolean {
            val q = contactOrGroupQuery.trim().lowercase()
            val target = if (q.isBlank()) {
                replyTargets.values.maxByOrNull { it.updatedAt }
            } else {
                replyTargets[q] ?: replyTargets.entries.firstOrNull { (k, v) ->
                    k.contains(q) || v.sender.lowercase().contains(q) || v.groupName.lowercase().contains(q)
                }?.value
            } ?: return false

            return try {
                val fillIn = Intent()
                val bundle = Bundle().apply {
                    putCharSequence(target.remoteInput.resultKey, replyText)
                }
                RemoteInput.addResultsToIntent(arrayOf(target.remoteInput), fillIn, bundle)
                target.pendingIntent.send(context, 0, fillIn)
                VoiceStateBus.appendLog("WA inline reply sent to ${target.sender.ifBlank { target.groupName }}")
                true
            } catch (e: Exception) {
                VoiceStateBus.appendLog("WA inline reply failed: ${e.message}")
                false
            }
        }

        /**
         * Sends a WhatsApp message to a contact name or phone number:
         *  1. Tries instant background inline reply via active notification RemoteInput.
         *  2. Otherwise looks up contact phone number (if READ_CONTACTS granted) and opens WhatsApp chat prefilled.
         *  3. Falls back to opening WhatsApp search via Accessibility if connected.
         */
        fun sendWhatsAppMessage(
            context: Context,
            recipientQuery: String,
            messageText: String,
            autoTapSend: Boolean = true
        ): Pair<Boolean, String> {
            val cleanRecipient = recipientQuery.trim()
            val cleanMsg = messageText.trim()
            if (cleanMsg.isBlank()) return false to "মেসেজ টেক্সট খালি আছে।"

            // 1. Instant inline reply if we have an active notification from this sender/group
            if (sendInlineReply(context, cleanRecipient, cleanMsg)) {
                val name = cleanRecipient.ifBlank { latestTargetName().orEmpty() }
                return true to "হোয়াটসঅ্যাপে '$name'-কে সাথে সাথে রিপ্লাই পাঠিয়ে দিলাম: $cleanMsg"
            }

            // 2. Phone number direct deep link
            val phone = if (cleanRecipient.any { it.isDigit() } && cleanRecipient.count { it.isDigit() } >= 8) {
                cleanRecipient.filter { it.isDigit() || it == '+' }.trimStart('+')
            } else {
                lookupContactPhone(context, cleanRecipient)
            }

            if (!phone.isNullOrBlank()) {
                val uri = Uri.parse("https://api.whatsapp.com/send?phone=$phone&text=${Uri.encode(cleanMsg)}")
                val waIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    val targetPkg = if (isPackageInstalled(context, "com.whatsapp")) "com.whatsapp"
                    else if (isPackageInstalled(context, "com.whatsapp.w4b")) "com.whatsapp.w4b"
                    else null
                    if (targetPkg != null) setPackage(targetPkg)
                }
                val launched = OmniAccessibilityService.startActivitySafely(context, waIntent)
                if (launched) {
                    if (autoTapSend) {
                        Handler(Looper.getMainLooper()).postDelayed({
                            OmniAccessibilityService.instance?.clickAnyMatching(listOf("Send", "সেন্ড", "পাঠান"))
                        }, 1600L)
                    }
                    return true to "হোয়াটসঅ্যাপে '$cleanRecipient'-এর চ্যাটে মেসেজ তৈরি করে খুলে দিলাম!"
                }
            }

            // 3. Fallback: open WhatsApp directly
            val openedWa = OmniAccessibilityService.launchAppByName(context, "whatsapp")
            if (openedWa) {
                Handler(Looper.getMainLooper()).postDelayed({
                    val a11y = OmniAccessibilityService.instance ?: return@postDelayed
                    if (cleanRecipient.isNotBlank()) {
                        a11y.clickAnyMatching(listOf("Search", "সার্চ"))
                        a11y.typeIntoFocusedField(cleanRecipient)
                    }
                }, 1200L)
                return true to "হোয়াটসঅ্যাপ খুলে দিলাম। কনট্যাক্ট নাম্বার পেতে Contacts পারমিশন চালু থাকলে সরাসরি চ্যাট খুলে যাবে।"
            }

            return false to "হোয়াটসঅ্যাপ খুঁজে পাওয়া যায়নি।"
        }

        private fun lookupContactPhone(context: Context, nameQuery: String): String? {
            if (nameQuery.isBlank()) return null
            return try {
                val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
                val proj = arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                )
                context.contentResolver.query(uri, proj, null, null, null)?.use { cursor ->
                    val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    val q = nameQuery.lowercase()
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(nameIdx).orEmpty()
                        if (name.lowercase().contains(q)) {
                            val raw = cursor.getString(numIdx).orEmpty().filter { it.isDigit() }
                            if (raw.length >= 8) {
                                return if (raw.startsWith("01") && raw.length == 11) "88$raw" else raw
                            }
                        }
                    }
                }
                null
            } catch (_: Exception) {
                null
            }
        }

        private fun isPackageInstalled(context: Context, pkg: String): Boolean = try {
            context.packageManager.getLaunchIntentForPackage(pkg) != null
        } catch (_: Exception) {
            false
        }

        fun buildDigestForAi(groupQuery: String = "", onlyGroups: Boolean = false): Pair<Int, String> {
            val all = _messages.value
            val q = groupQuery.trim().lowercase()
            val filtered = all.filter { msg ->
                val matchesGroup = if (onlyGroups) msg.isGroup else true
                val matchesQuery = if (q.isBlank()) true else {
                    msg.groupName.lowercase().contains(q) ||
                        msg.sender.lowercase().contains(q) ||
                        msg.text.lowercase().contains(q)
                }
                matchesGroup && matchesQuery
            }.take(30)

            if (filtered.isEmpty()) {
                return 0 to ""
            }

            val digest = filtered.reversed().joinToString("\n") { m ->
                val tag = if (m.isGroup && m.groupName.isNotBlank()) "[${m.groupName}] ${m.sender}" else m.sender
                "- $tag: ${m.text}"
            }
            return filtered.size to digest
        }

        fun clearCapturedMessages() {
            _messages.value = emptyList()
            replyTargets.clear()
        }
    }
}
