package com.example.ai

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.KeyEvent
import com.example.data.SafFileManager
import com.example.data.ThemePreset
import com.example.service.LiveVoiceForegroundService
import com.example.service.LiveVoiceState
import com.example.service.OmniAccessibilityService
import com.example.service.OmniCallService
import com.example.service.PermissionManager
import com.example.service.ReminderScheduler
import com.example.service.VoiceStateBus
import com.example.service.WhatsAppNotificationListener

data class ReminderToSave(
    val title: String,
    val triggerAtMs: Long,
    val isAlarm: Boolean
)

data class OsCommandResult(
    val handled: Boolean,
    val confirmationSpeech: String = "",
    val newTheme: ThemePreset? = null,
    val actionSummary: String = "",
    val reminderToSave: ReminderToSave? = null,
    val waAutoReplyToggle: Boolean? = null,
    val waSummaryPrompt: String? = null
)

object OsCommandDispatcher {

    fun tryDispatch(
        context: Context,
        utterance: String,
        safTreeUri: String = ""
    ): OsCommandResult {
        val lower = utterance.lowercase().trim()
        val a11y = OmniAccessibilityService.instance

        // 1. Stop voice listening
        if (lower.contains("ভয়েস বন্ধ") || lower.contains("stop listening") || lower.contains("চুপ করো")) {
            val stopIntent = Intent(context, LiveVoiceForegroundService::class.java).apply {
                action = LiveVoiceForegroundService.ACTION_STOP
            }
            try {
                context.startService(stopIntent)
            } catch (e: Exception) {
                VoiceStateBus.appendLog("Stop service fallback: ${e.message}")
                VoiceStateBus.update {
                    it.copy(isMasterSwitchOn = false, state = LiveVoiceState.OFF)
                }
            }
            VoiceStateBus.appendLog("Voice stopped by command")
            return OsCommandResult(true, "ঠিক আছে, ভয়েস বন্ধ করে দিলাম। ডাকলেই আবার আসবো!", actionSummary = "Stop Voice")
        }

        // 2. WhatsApp Auto-Reply Toggle
        if ((lower.contains("অটো রিপ্লাই") || lower.contains("auto reply") || lower.contains("autoreply")) &&
            (lower.contains("চালু") || lower.contains("অন") || lower.contains("on") || lower.contains("enable"))
        ) {
            WhatsAppNotificationListener.autoReplyEnabled = true
            val needAccess = !PermissionManager.isNotificationListenerEnabled(context) && !WhatsAppNotificationListener.isConnected
            val msg = if (needAccess) {
                "WhatsApp অটো-রিপ্লাই চালু করেছি। মেসেজ পড়ার জন্য পারমিশন সেন্টার থেকে 'Notification Reader' পারমিশনটা একবার অন করে দাও।"
            } else {
                "WhatsApp অটো-রিপ্লাই চালু করে দিলাম! কেউ মেসেজ দিলে আমি নিজেই উত্তর দিয়ে দেবো।"
            }
            return OsCommandResult(true, msg, actionSummary = "WA Auto-Reply ON", waAutoReplyToggle = true)
        }
        if ((lower.contains("অটো রিপ্লাই") || lower.contains("auto reply") || lower.contains("autoreply")) &&
            (lower.contains("বন্ধ") || lower.contains("অফ") || lower.contains("off") || lower.contains("disable"))
        ) {
            WhatsAppNotificationListener.autoReplyEnabled = false
            return OsCommandResult(true, "WhatsApp অটো-রিপ্লাই বন্ধ করে দিলাম।", actionSummary = "WA Auto-Reply OFF", waAutoReplyToggle = false)
        }

        // 3. WhatsApp Group / Inbox Reading & AI Summary
        if (lower.contains("গ্রুপের মেসেজ") || lower.contains("হোয়াটসঅ্যাপ গ্রুপ") || lower.contains("ওয়াটসঅ্যাপ গ্রুপ") ||
            lower.contains("মেসেজ সামারি") || lower.contains("কে মেসেজ দিল") || lower.contains("মেসেজ পড়ো") ||
            lower.contains("whatsapp summary") || lower.contains("read whatsapp") || lower.contains("group summary")
        ) {
            val needAccess = !PermissionManager.isNotificationListenerEnabled(context) && !WhatsAppNotificationListener.isConnected
            if (needAccess) {
                return OsCommandResult(
                    true,
                    "WhatsApp মেসেজ ও গ্রুপ পড়ার জন্য পারমিশন সেটআপ থেকে 'Notification Reader' চালু করে দাও।",
                    actionSummary = "Need Notification Access"
                )
            }
            val onlyGroups = lower.contains("গ্রুপ") || lower.contains("group")
            val (count, digest) = WhatsAppNotificationListener.buildDigestForAi(onlyGroups = onlyGroups)
            if (count == 0) {
                return OsCommandResult(
                    true,
                    if (onlyGroups) "এখনো কোনো নতুন WhatsApp গ্রুপ মেসেজ ধরা পড়েনি। মেসেজ এলেই আমি পড়ে সামারি দেবো!"
                    else "এখনো কোনো নতুন WhatsApp মেসেজ আসেনি।",
                    actionSummary = "WA Summary (0 msgs)"
                )
            }
            val prompt = buildString {
                append("Analyze these recent WhatsApp ")
                append(if (onlyGroups) "group " else "")
                append("messages and give a crisp, friendly Bengali summary in 2-4 short spoken sentences highlighting key updates, questions, or urgent actions:\n")
                append(digest)
            }
            return OsCommandResult(
                true,
                "মোট $count টি WhatsApp মেসেজ পেয়েছি:\n${digest.take(260)}",
                actionSummary = "WA Summary ($count msgs)",
                waSummaryPrompt = prompt
            )
        }

        // 4. WhatsApp Send / Reply Message
        val waSendParsed = parseWhatsAppSendCommand(utterance, lower)
        if (waSendParsed != null) {
            val (recipient, msgBody) = waSendParsed
            val (_, replySpeech) = WhatsAppNotificationListener.sendWhatsAppMessage(context, recipient, msgBody, autoTapSend = true)
            return OsCommandResult(true, replySpeech, actionSummary = "WA Send -> $recipient")
        }

        // 5. Real Alarms, Timers, Reminders & Tasks
        if (lower.contains("এলার্ম") || lower.contains("অ্যালার্ম") || lower.contains("alarm")) {
            val spec = ReminderScheduler.parseTime(utterance, defaultMinutesAhead = 30)
            val clockOk = ReminderScheduler.setSystemAlarm(context, spec)
            val reqId = (System.currentTimeMillis() % 100000).toInt()
            ReminderScheduler.scheduleReminderNotification(context, reqId, spec.label, spec.triggerAtMs)
            val timeStr = ReminderScheduler.formatTime(spec.triggerAtMs)
            val msg = if (clockOk) {
                "$timeStr-এর জন্য এলার্ম সেট করে দিলাম (${spec.label})!"
            } else {
                "ক্লক অ্যাপ খুলে দেওয়া যায়নি, তবে $timeStr-এ আমার রিমাইন্ডার নোটিফিকেশন দিয়ে দেবো!"
            }
            return OsCommandResult(
                true,
                msg,
                actionSummary = "Alarm $timeStr",
                reminderToSave = ReminderToSave(spec.label, spec.triggerAtMs, isAlarm = true)
            )
        }
        if (lower.contains("টাইমার") || lower.contains("timer")) {
            val spec = ReminderScheduler.parseTime(utterance, defaultMinutesAhead = 5)
            val seconds = if (spec.isRelative) spec.relativeSeconds else 300
            val ok = ReminderScheduler.setSystemTimer(context, seconds, spec.label)
            val reqId = (System.currentTimeMillis() % 100000).toInt()
            val fireAt = System.currentTimeMillis() + seconds * 1000L
            ReminderScheduler.scheduleReminderNotification(context, reqId, spec.label, fireAt)
            val mins = seconds / 60
            val msg = if (ok) {
                if (mins >= 1) "$mins মিনিটের টাইমার চালু করে দিলাম!" else "$seconds সেকেন্ডের টাইমার চালু করে দিলাম!"
            } else {
                "ইন-অ্যাপ রিমাইন্ডার টাইমার সেট করে দিলাম!"
            }
            return OsCommandResult(
                true,
                msg,
                actionSummary = "Timer ${seconds}s",
                reminderToSave = ReminderToSave("টাইমার: ${spec.label}", fireAt, isAlarm = true)
            )
        }
        if (lower.contains("মনে করিয়ে") || lower.contains("মনে করাই") || lower.contains("রিমাইন্ডার") ||
            lower.contains("remind") || lower.contains("টাস্ক সেট") || lower.contains("টাস্ক যোগ") ||
            lower.contains("কাজ যোগ") || lower.contains("add task") || lower.contains("create task")
        ) {
            val spec = ReminderScheduler.parseTime(utterance, defaultMinutesAhead = 15)
            val reqId = (System.currentTimeMillis() % 100000).toInt()
            ReminderScheduler.scheduleReminderNotification(context, reqId, spec.label, spec.triggerAtMs)
            val timeStr = ReminderScheduler.formatTime(spec.triggerAtMs)
            return OsCommandResult(
                true,
                "ঠিক আছে! '$timeStr'-এ '${spec.label}' মনে করিয়ে দেবো এবং Tasks লিস্টে যোগ করে দিলাম।",
                actionSummary = "Reminder: ${spec.label}",
                reminderToSave = ReminderToSave(spec.label, spec.triggerAtMs, isAlarm = false)
            )
        }

        // 6. Real Phone Files (SAF) via Voice Commands
        if (lower.contains("ফাইল তৈরি") || lower.contains("নোট ফাইল") || lower.contains("create file")) {
            if (safTreeUri.isBlank()) {
                return OsCommandResult(
                    true,
                    "ফোনের আসল ফাইল তৈরি করতে আগে Control -> Phone Files বা পারমিশন সেন্টার থেকে ফোল্ডার অ্যাক্সেস দাও।",
                    actionSummary = "File Create (Need SAF)"
                )
            }
            val body = utterance
                .replace(Regex("(?i)(ফাইল তৈরি করো|ফাইল তৈরি|নোট ফাইল বানাও|create file)"), "")
                .trim()
                .ifBlank { "OmniPersona voice note (${ReminderScheduler.formatTime(System.currentTimeMillis())})" }
            val fileName = "omni_${System.currentTimeMillis() % 10000}.txt"
            val (created, err) = SafFileManager.createFile(context, safTreeUri, fileName, "text/plain", body)
            return if (created != null) {
                OsCommandResult(true, "'${created.name}' ফাইলটা তৈরি করে লিখে দিলাম!", actionSummary = "Created ${created.name}")
            } else {
                OsCommandResult(true, err ?: "ফাইল তৈরি করতে পারিনি।", actionSummary = "File Create Failed")
            }
        }
        if (lower.contains("ফাইল লিস্ট") || lower.contains("ফাইল দেখাও") || lower.contains("list files")) {
            if (safTreeUri.isBlank()) {
                return OsCommandResult(true, "আগে ফোল্ডার অ্যাক্সেস দাও, তারপর ফাইলগুলো পড়ে শোনাবো।", actionSummary = "List Files (Need SAF)")
            }
            val files = SafFileManager.listFiles(context, safTreeUri)
            val msg = if (files.isEmpty()) "ফোল্ডারটা খালি আছে।"
            else "ফোল্ডারে ${files.size} টি ফাইল আছে: ${files.take(6).joinToString(", ") { it.name }}"
            return OsCommandResult(true, msg, actionSummary = "List ${files.size} files")
        }

        // 7. Global Navigation (Back / Home / Recents / Notifications / Quick Settings)
        if (lower.contains("পিছনে যাও") || lower.contains("ব্যাক করো") || lower == "back" || lower.contains("go back")) {
            val ok = a11y?.performGlobalNav(AccessibilityService.GLOBAL_ACTION_BACK, "Back") ?: false
            return OsCommandResult(
                true,
                if (ok) "পিছনে নিয়ে গেলাম!" else "ব্যাক করার জন্য Accessibility সার্ভিস চালু করো।",
                actionSummary = "Global Back"
            )
        }
        if (lower.contains("হোমে যাও") || lower.contains("হোম স্ক্রিন") || lower.contains("go home") || lower.contains("অ্যাপ বন্ধ")) {
            val ok = a11y?.performGlobalNav(AccessibilityService.GLOBAL_ACTION_HOME, "Home") ?: false
            return OsCommandResult(
                true,
                if (ok) "হোম স্ক্রিনে নিয়ে গেলাম!" else "হোমে যাওয়ার জন্য Accessibility সার্ভিস চালু করো।",
                actionSummary = "Global Home"
            )
        }
        if (lower.contains("রিসেন্ট অ্যাপ") || lower.contains("recent apps") || lower.contains("recents")) {
            val ok = a11y?.performGlobalNav(AccessibilityService.GLOBAL_ACTION_RECENTS, "Recents") ?: false
            return OsCommandResult(
                true,
                if (ok) "রিসেন্ট অ্যাপগুলো দেখাচ্ছি!" else "Accessibility সার্ভিস চালু থাকলে এটা করতে পারবো।",
                actionSummary = "Global Recents"
            )
        }
        if (lower.contains("নোটিফিকেশন") || lower.contains("notifications")) {
            val ok = a11y?.performGlobalNav(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "Notifications") ?: false
            return OsCommandResult(
                true,
                if (ok) "নোটিফিকেশন প্যানেল খুলে দিলাম!" else "Accessibility পারমিশন চালু করা লাগবে।",
                actionSummary = "Notifications"
            )
        }
        if (lower.contains("কুইক সেটিংস") || lower.contains("quick settings")) {
            val ok = a11y?.performGlobalNav(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS, "Quick Settings") ?: false
            return OsCommandResult(
                true,
                if (ok) "কুইক সেটিংস খুলে দিলাম!" else "Accessibility পারমিশন চালু করা লাগবে।",
                actionSummary = "Quick Settings"
            )
        }

        // 8. YouTube Search
        val ytSearchQuery = extractYouTubeSearchQuery(utterance, lower)
        if (!ytSearchQuery.isNullOrBlank()) {
            val launched = launchYouTubeSearch(context, ytSearchQuery)
            return OsCommandResult(
                true,
                if (launched) "ইউটিউবে '$ytSearchQuery' সার্চ করে দিলাম!" else "ইউটিউব সার্চ খুলতে পারিনি।",
                actionSummary = "YouTube Search: $ytSearchQuery"
            )
        }

        // 9. Media & Video Controls
        if (lower.contains("এগিয়ে দাও") || lower.contains("সামনে টানো") || lower.contains("সামনে এগিয়ে") ||
            lower.contains("forward") || lower.contains("skip ")
        ) {
            val sec = extractSeconds(utterance, defaultSec = 30)
            val gestureOk = a11y?.doubleTapSeek(forward = true, seconds = sec) ?: false
            dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)
            val msg = if (gestureOk) "ভিডিওটা প্রায় $sec সেকেন্ড সামনে এগিয়ে দিলাম!" else "মিডিয়া ফরওয়ার্ড সিগন্যাল পাঠালাম।"
            return OsCommandResult(true, msg, actionSummary = "Seek +${sec}s")
        }
        if (lower.contains("পিছনে টানো") || lower.contains("পিছিয়ে দাও") || lower.contains("rewind")) {
            val sec = extractSeconds(utterance, defaultSec = 10)
            val gestureOk = a11y?.doubleTapSeek(forward = false, seconds = sec) ?: false
            dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_REWIND)
            val msg = if (gestureOk) "ভিডিওটা প্রায় $sec সেকেন্ড পিছনে নিয়ে গেলাম!" else "মিডিয়া রিওয়াইন্ড সিগন্যাল পাঠালাম।"
            return OsCommandResult(true, msg, actionSummary = "Seek -${sec}s")
        }
        if (lower.contains("পজ করো") || lower.contains("ভিডিও থামাও") || lower.contains("pause")) {
            dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PAUSE)
            a11y?.clickAnyMatching(listOf("Pause video", "Pause", "পজ"))
            VoiceStateBus.appendLog("Media Pause dispatched")
            return OsCommandResult(true, "ভিডিও পজ করে দিলাম!", actionSummary = "Media Pause")
        }
        if (lower.contains("প্লে করো") || lower == "play" || lower.contains("resume") ||
            (lower.contains("আবার") && lower.contains("চালাও"))
        ) {
            dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY)
            a11y?.clickAnyMatching(listOf("Play video", "Play", "প্লে"))
            VoiceStateBus.appendLog("Media Play dispatched")
            return OsCommandResult(true, "ভিডিও আবার চালু করে দিলাম!", actionSummary = "Media Play")
        }
        if (lower.contains("পরের ভিডিও") || lower.contains("নেক্সট ভিডিও") || lower.contains("next video") || lower == "next") {
            dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
            a11y?.clickAnyMatching(listOf("Next video", "Next"))
            return OsCommandResult(true, "পরের ভিডিওতে নিয়ে গেলাম!", actionSummary = "Media Next")
        }
        if (lower.contains("আগের ভিডিও") || lower.contains("previous video") || lower == "previous") {
            dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            a11y?.clickAnyMatching(listOf("Previous video", "Previous"))
            return OsCommandResult(true, "আগের ভিডিওতে ফিরে গেলাম!", actionSummary = "Media Previous")
        }
        if (lower.contains("ভলিউম বাড়াও") || lower.contains("সাউন্ড বাড়াও") || lower.contains("volume up")) {
            adjustVolume(context, AudioManager.ADJUST_RAISE)
            return OsCommandResult(true, "ভলিউম বাড়িয়ে দিলাম!", actionSummary = "Volume Up")
        }
        if (lower.contains("ভলিউম কমাও") || lower.contains("সাউন্ড কমাও") || lower.contains("volume down")) {
            adjustVolume(context, AudioManager.ADJUST_LOWER)
            return OsCommandResult(true, "ভলিউম কমিয়ে দিলাম!", actionSummary = "Volume Down")
        }
        if (lower.contains("মিউট করো") || lower.contains("mute")) {
            adjustVolume(context, AudioManager.ADJUST_MUTE)
            return OsCommandResult(true, "মিডিয়া সাউন্ড মিউট করে দিলাম!", actionSummary = "Volume Mute")
        }

        // 10. Screen Reading
        if (lower.contains("স্ক্রিনে কী আছে") || lower.contains("স্ক্রিন পড়ো") || lower.contains("স্ক্রিন দেখো") ||
            lower.contains("স্ক্রিন দেখে") || lower.contains("what's on screen") || lower.contains("read screen")
        ) {
            if (a11y == null) {
                return OsCommandResult(
                    true,
                    "স্ক্রিন পড়ার জন্য আগে Accessibility সার্ভিসটা চালু করে নাও।",
                    actionSummary = "Screen Read (Need A11y)"
                )
            }
            val summary = a11y.captureScreenSnapshot()
            return OsCommandResult(true, "স্ক্রিনে যা দেখছি: ${summary.take(180)}", actionSummary = "Read Screen")
        }

        // 11. Ordinal Content Item Click
        val ordinalIndex = parseOrdinalIndex(lower)
        if (ordinalIndex != null && (lower.contains("ভিডিও") || lower.contains("পোস্ট") || lower.contains("video") || lower.contains("post") || lower.contains("ওপেন") || lower.contains("চালাও") || lower.contains("ক্লিক"))) {
            val ok = a11y?.clickNthContentCard(ordinalIndex) ?: false
            val msg = if (ok) "$ordinalIndex নম্বর আইটেমটা ওপেন করে দিলাম!" else "আইটেমটা ট্যাপ করতে Accessibility সার্ভিস চালু করে নাও।"
            return OsCommandResult(true, msg, actionSummary = "Open Item #$ordinalIndex")
        }

        // 12. Comment / Send / Post / Clear / Tap / Type
        val commentPrefixes = listOf("একে কমেন্ট করো ", "কমেন্ট করো ", "মন্তব্য লেখো ", "comment ")
        for (prefix in commentPrefixes) {
            val idx = lower.indexOf(prefix)
            if (idx >= 0) {
                val commentText = utterance.substring(idx + prefix.length).trim()
                if (commentText.isNotBlank()) {
                    a11y?.clickAnyMatching(listOf("Add a comment", "Write a comment", "Comment", "কমেন্ট", "মন্তব্য"))
                    val typed = a11y?.typeIntoFocusedField(commentText) ?: false
                    val msg = if (typed) {
                        "কমেন্ট বক্সে লিখে রেখেছি: '$commentText'। দেখে নিয়ে 'সেন্ড করো' বা 'পোস্ট করো' বললেই পাঠিয়ে দেবো!"
                    } else {
                        "কমেন্ট লিখতে Accessibility বা AI Keyboard চালু করে নাও।"
                    }
                    return OsCommandResult(true, msg, actionSummary = "Draft Comment")
                }
            }
        }
        if (lower.contains("সেন্ড করো") || lower.contains("পোস্ট করো") || lower == "send" || lower == "post") {
            val ok = a11y?.clickAnyMatching(listOf("Send", "Post", "Submit", "সেন্ড", "পোস্ট", "পাঠান")) ?: false
            return OsCommandResult(
                true,
                if (ok) "সেন্ড/পোস্ট বাটনে ট্যাপ করে দিলাম!" else "স্ক্রিনে সেন্ড বা পোস্ট বাটন পাওয়া যায়নি।",
                actionSummary = "Tap Send/Post"
            )
        }
        if (lower.contains("মুছে দাও") || lower.contains("ক্লিয়ার করো") || lower.contains("clear text")) {
            val ok = a11y?.typeIntoFocusedField("", clearFirst = true) ?: false
            return OsCommandResult(
                true,
                if (ok) "ইনপুট বক্সটা পরিষ্কার করে দিলাম!" else "মুছতে Accessibility বা AI Keyboard চালু করো।",
                actionSummary = "Clear Field"
            )
        }
        val tapPrefixes = listOf("ট্যাপ করো ", "ক্লিক করো ", "tap ", "click ")
        for (prefix in tapPrefixes) {
            val idx = lower.indexOf(prefix)
            if (idx >= 0) {
                val label = utterance.substring(idx + prefix.length).trim()
                if (label.isNotBlank()) {
                    val ok = a11y?.clickNodeByText(label) ?: false
                    val msg = if (ok) "'$label'-এ ট্যাপ করে দিলাম!" else "'$label' স্ক্রিনে খুঁজে পাইনি।"
                    return OsCommandResult(true, msg, actionSummary = "Tap: $label")
                }
            }
        }
        val typePrefixes = listOf("এখানে লিখে দাও ", "লিখে দাও ", "টাইপ করো ", "type ")
        for (prefix in typePrefixes) {
            val idx = lower.indexOf(prefix)
            if (idx >= 0) {
                val payload = utterance.substring(idx + prefix.length).trim()
                if (payload.isNotBlank()) {
                    val ok = a11y?.typeIntoFocusedField(payload) ?: false
                    val msg = if (ok) "লিখে দিলাম: $payload" else "লিখার জন্য AI Keyboard বা Accessibility চালু করে নাও।"
                    return OsCommandResult(true, msg, actionSummary = "Type: $payload")
                }
            }
        }

        // 13. Scroll commands
        if (lower.contains("স্ক্রল নিচে") || lower.contains("নিচে স্ক্রল") || lower.contains("স্ক্রল করো") || lower.contains("নিচে যাও") || lower.contains("scroll down") || lower == "scroll") {
            val ok = a11y?.scrollScreen(forward = true) ?: false
            val msg = if (ok) "স্ক্রল করে দিলাম! আর কিছু?" else "Accessibility সার্ভিসটা চালু করলে আমি সরাসরি স্ক্রল করতে পারবো।"
            return OsCommandResult(true, msg, actionSummary = "Scroll Down")
        }
        if (lower.contains("স্ক্রল উপরে") || lower.contains("উপরে স্ক্রল") || lower.contains("উপরে যাও") || lower.contains("scroll up")) {
            val ok = a11y?.scrollScreen(forward = false) ?: false
            val msg = if (ok) "উপরে স্ক্রল করে দিয়েছি!" else "Accessibility পারমিশন চালু করা লাগবে।"
            return OsCommandResult(true, msg, actionSummary = "Scroll Up")
        }

        // 14. System Settings Panels & Brightness
        if (lower.contains("ওয়াইফাই") || lower.contains("ওয়াইফাই") || lower.contains("wifi") || lower.contains("ইন্টারনেট সেটিংস")) {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
            } else {
                Intent(Settings.ACTION_WIFI_SETTINGS)
            }
            val ok = OmniAccessibilityService.startActivitySafely(context, intent)
            return OsCommandResult(true, if (ok) "ওয়াই-ফাই ও ইন্টারনেট প্যানেল খুলে দিলাম!" else "সেটিংস খুলতে পারিনি।", actionSummary = "Wi-Fi Panel")
        }
        if (lower.contains("ব্লুটুথ") || lower.contains("bluetooth")) {
            val ok = OmniAccessibilityService.startActivitySafely(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            return OsCommandResult(true, if (ok) "ব্লুটুথ সেটিংস খুলে দিলাম!" else "সেটিংস খুলতে পারিনি।", actionSummary = "Bluetooth Settings")
        }
        if (lower.contains("ব্রাইটনেস বাড়াও") || lower.contains("আলো বাড়াও") || lower.contains("brightness up")) {
            return adjustBrightness(context, increase = true)
        }
        if (lower.contains("ব্রাইটনেস কমাও") || lower.contains("আলো কমাও") || lower.contains("brightness down")) {
            return adjustBrightness(context, increase = false)
        }
        if (lower.contains("ডিসপ্লে সেটিংস") || lower.contains("display settings")) {
            val ok = OmniAccessibilityService.startActivitySafely(context, Intent(Settings.ACTION_DISPLAY_SETTINGS))
            return OsCommandResult(true, if (ok) "ডিসপ্লে সেটিংস খুলে দিলাম!" else "সেটিংস খুলতে পারিনি।", actionSummary = "Display Settings")
        }
        if (lower.contains("সাউন্ড সেটিংস") || lower.contains("sound settings")) {
            val ok = OmniAccessibilityService.startActivitySafely(context, Intent(Settings.ACTION_SOUND_SETTINGS))
            return OsCommandResult(true, if (ok) "সাউন্ড সেটিংস খুলে দিলাম!" else "সেটিংস খুলতে পারিনি।", actionSummary = "Sound Settings")
        }

        // 15. Call control
        if (lower.contains("কল ধরো") || lower.contains("answer call")) {
            val ok = OmniCallService.answerRingingCall(context)
            val msg = if (ok) "কল ধরে নিয়েছি!" else "কল ধরার পারমিশনটা চালু নেই।"
            return OsCommandResult(true, msg, actionSummary = "Answer Call")
        }
        if (lower.contains("কল কেটে") || lower.contains("end call") || lower.contains("ignore call")) {
            val ok = OmniCallService.endCurrentCall(context)
            val msg = if (ok) "কল কেটে দিয়েছি!" else "এখন কোনো কল চালু নেই বা পারমিশন নেই।"
            return OsCommandResult(true, msg, actionSummary = "End Call")
        }

        // 16. Theme commands
        if (lower.contains("গোল্ড") || lower.contains("সোনালি") || lower.contains("royal gold")) {
            return OsCommandResult(true, "থিমটা রাজকীয় গোল্ড করে দিলাম! কেমন লাগছে?", ThemePreset.ROYAL_GOLD, "Theme -> Royal Gold")
        }
        if (lower.contains("মিন্ট") || lower.contains("cyber mint")) {
            return OsCommandResult(true, "থিমটা Cyber Mint করে দিলাম!", ThemePreset.CYBER_MINT, "Theme -> Cyber Mint")
        }
        if (lower.contains("সানসেট") || lower.contains("রোজ") || lower.contains("sunset")) {
            return OsCommandResult(true, "থিমটা Sunset Rose করে দিয়েছি!", ThemePreset.SUNSET_ROSE, "Theme -> Sunset Rose")
        }
        if (lower.contains("হালকা থিম") || lower.contains("লাইট থিম") || lower.contains("pastel light")) {
            return OsCommandResult(true, "থিমটা Pastel Light করে দিলাম!", ThemePreset.PASTEL_LIGHT, "Theme -> Pastel Light")
        }
        if (lower.contains("ডিফল্ট থিম") || lower.contains("অরোরা") || lower.contains("aurora")) {
            return OsCommandResult(true, "Aurora Neon থিমে ফিরে এলাম!", ThemePreset.AURORA_NEON, "Theme -> Aurora Neon")
        }

        // 17. Robust App Launch (matches natural Bengali STT: "ওপেন", "খোলো", "খুলে দাও", "চালু করো", "যাও", "khulo", "chalu", "open")
        val appLaunchTriggers = listOf(
            "খোলো", "খুলো", "খুলে দাও", "ওপেন", "চালু করো", "এ যাও", "তে যাও", "ে যাও",
            "open", "launch", "start", "khulo", "kholo", "chalu"
        )
        if (appLaunchTriggers.any { lower.contains(it) }) {
            val launched = OmniAccessibilityService.launchAppByName(context, lower)
            if (launched) {
                return OsCommandResult(true, "অ্যাপটা খুলে দিলাম! আর কী করতে হবে?", actionSummary = "Launch App")
            }
        }

        return OsCommandResult(handled = false)
    }

    private fun parseWhatsAppSendCommand(original: String, lower: String): Pair<String, String>? {
        val patterns = listOf(
            Regex("(?:হোয়াটসঅ্যাপে|হোয়াটসঅ্যাপে|ওয়াটসঅ্যাপে|ওয়াটসঅ্যাপে|whatsapp)\\s+(.+?)\\s*(?:কে|কে)\\s*(?:মেসেজ দাও|মেসেজ পাঠাও|লিখে দাও|বলো)\\s+(.+)"),
            Regex("send\\s+whatsapp\\s+to\\s+(.+?)\\s+(?:saying\\s+|that\\s+)?(.+)"),
            Regex("message\\s+(.+?)\\s+on\\s+whatsapp\\s+(?:saying\\s+)?(.+)")
        )
        for (regex in patterns) {
            val match = regex.find(lower)
            if (match != null && match.groupValues.size >= 3) {
                val g1 = match.groups[1]?.range ?: continue
                val g2 = match.groups[2]?.range ?: continue
                val recipient = original.substring(g1.first, (g1.last + 1).coerceAtMost(original.length)).trim()
                val body = original.substring(g2.first, (g2.last + 1).coerceAtMost(original.length)).trim()
                if (body.isNotBlank()) return recipient to body
            }
        }
        val replyPrefixes = listOf("রিপ্লাই দাও ", "রিপ্লাই করো ", "reply ")
        for (p in replyPrefixes) {
            val idx = lower.indexOf(p)
            if (idx >= 0) {
                val body = original.substring(idx + p.length).trim()
                if (body.isNotBlank()) return "" to body
            }
        }
        return null
    }

    private fun extractYouTubeSearchQuery(original: String, lower: String): String? {
        val patterns = listOf(
            Regex("(?:ইউটিউবে|youtube)\\s+(.+?)\\s*(?:সার্চ করো|সার্চ দাও|খোঁজো|খুঁজে দাও|search)"),
            Regex("youtube\\s+search\\s+(.+)"),
            Regex("search\\s+(.+?)\\s+on\\s+youtube")
        )
        for (regex in patterns) {
            val match = regex.find(lower)
            if (match != null && match.groupValues.size > 1) {
                val range = match.groups[1]?.range ?: continue
                return original.substring(range.first, (range.last + 1).coerceAtMost(original.length)).trim()
            }
        }
        return null
    }

    private fun launchYouTubeSearch(context: Context, query: String): Boolean {
        val uri = Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(query)}")
        val ytIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.youtube")
        }
        if (OmniAccessibilityService.startActivitySafely(context, ytIntent)) {
            VoiceStateBus.appendLog("YouTube Search: $query")
            return true
        }
        val fallback = Intent(Intent.ACTION_VIEW, uri)
        return OmniAccessibilityService.startActivitySafely(context, fallback)
    }

    private fun parseOrdinalIndex(lower: String): Int? = when {
        lower.contains("প্রথম") || lower.contains("১ম") || lower.contains("1st") || lower.contains("first") -> 1
        lower.contains("দ্বিতীয়") || lower.contains("২য়") || lower.contains("নিচের ভিডিও") || lower.contains("2nd") || lower.contains("second") -> 2
        lower.contains("তৃতীয়") || lower.contains("৩য়") || lower.contains("3rd") || lower.contains("third") -> 3
        lower.contains("চতুর্থ") || lower.contains("৪র্থ") || lower.contains("4th") || lower.contains("fourth") -> 4
        else -> null
    }

    private fun extractSeconds(text: String, defaultSec: Int = 30): Int {
        val normalized = ReminderScheduler.normalizeBengaliDigits(text)
        val num = Regex("\\d+").find(normalized)?.value?.toIntOrNull()
        return if (num != null && num in 5..180) num else defaultSec
    }

    private fun dispatchMediaKey(context: Context, keyCode: Int) {
        try {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        } catch (_: Exception) {
        }
    }

    private fun adjustVolume(context: Context, direction: Int) {
        try {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            VoiceStateBus.appendLog("Volume adjusted ($direction)")
        } catch (_: Exception) {
        }
    }

    private fun adjustBrightness(context: Context, increase: Boolean): OsCommandResult {
        if (!Settings.System.canWrite(context)) {
            OmniAccessibilityService.startActivitySafely(context, Intent(Settings.ACTION_DISPLAY_SETTINGS))
            return OsCommandResult(
                true,
                "সরাসরি ব্রাইটনেস বদলাতে Modify Settings পারমিশন চালু করো। আমি ডিসপ্লে সেটিংস খুলে দিলাম।",
                actionSummary = "Brightness (Need Permission)"
            )
        }
        return try {
            val current = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            val delta = if (increase) 45 else -45
            val next = (current + delta).coerceIn(15, 255)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, next)
            VoiceStateBus.appendLog("Brightness -> $next/255")
            OsCommandResult(
                true,
                if (increase) "স্ক্রিনের ব্রাইটনেস বাড়িয়ে দিলাম!" else "স্ক্রিনের ব্রাইটনেস কমিয়ে দিলাম!",
                actionSummary = "Brightness $next"
            )
        } catch (_: Exception) {
            OsCommandResult(true, "ব্রাইটনেস বদলাতে সমস্যা হয়েছে।", actionSummary = "Brightness Error")
        }
    }
}
