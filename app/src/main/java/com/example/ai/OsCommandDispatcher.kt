package com.example.ai

import android.content.Context
import android.content.Intent
import com.example.data.ThemePreset
import com.example.service.LiveVoiceForegroundService
import com.example.service.OmniAccessibilityService
import com.example.service.OmniCallService
import com.example.service.VoiceStateBus

data class OsCommandResult(
    val handled: Boolean,
    val confirmationSpeech: String = "",
    val newTheme: ThemePreset? = null,
    val actionSummary: String = ""
)

object OsCommandDispatcher {

    fun tryDispatch(context: Context, utterance: String): OsCommandResult {
        val lower = utterance.lowercase()

        // Stop listening
        if (lower.contains("ভয়েস বন্ধ") || lower.contains("stop listening") || lower.contains("চুপ করো")) {
            val stopIntent = Intent(context, LiveVoiceForegroundService::class.java).apply {
                action = LiveVoiceForegroundService.ACTION_STOP
            }
            try {
                context.startService(stopIntent)
            } catch (e: Exception) {
                VoiceStateBus.appendLog("Stop service fallback: ${e.message}")
                VoiceStateBus.update {
                    it.copy(isMasterSwitchOn = false, state = com.example.service.LiveVoiceState.OFF)
                }
            }
            VoiceStateBus.appendLog("Voice stopped by command")
            return OsCommandResult(true, "ঠিক আছে, ভয়েস বন্ধ করে দিলাম। ডাকলেই আবার আসবো!", actionSummary = "Stop Voice")
        }

        // Scroll commands
        if (lower.contains("স্ক্রল নিচে") || lower.contains("নিচে স্ক্রল") || lower.contains("স্ক্রল করো") || lower.contains("scroll down")) {
            val ok = OmniAccessibilityService.instance?.scrollScreen(forward = true) ?: false
            val msg = if (ok) "স্ক্রল করে দিলাম! আর কিছু?" else "Accessibility সার্ভিসটা চালু করলে আমি সরাসরি স্ক্রল করতে পারবো।"
            return OsCommandResult(true, msg, actionSummary = "Scroll Down")
        }
        if (lower.contains("স্ক্রল উপরে") || lower.contains("উপরে স্ক্রল") || lower.contains("scroll up")) {
            val ok = OmniAccessibilityService.instance?.scrollScreen(forward = false) ?: false
            val msg = if (ok) "উপরে স্ক্রল করে দিয়েছি!" else "Accessibility পারমিশন চালু করা লাগবে।"
            return OsCommandResult(true, msg, actionSummary = "Scroll Up")
        }

        // Type text command
        val typePrefixes = listOf("এখানে লিখে দাও ", "লিখে দাও ", "type ")
        for (prefix in typePrefixes) {
            val idx = lower.indexOf(prefix)
            if (idx >= 0) {
                val payload = utterance.substring(idx + prefix.length).trim()
                if (payload.isNotBlank()) {
                    val ok = OmniAccessibilityService.instance?.typeIntoFocusedField(payload) ?: false
                    val msg = if (ok) "লিখে দিলাম: $payload" else "লিখার জন্য AI Keyboard বা Accessibility চালু করে নাও।"
                    return OsCommandResult(true, msg, actionSummary = "Type: $payload")
                }
            }
        }

        // Call control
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

        // Theme commands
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

        // App launch commands
        if (lower.contains("খোলো") || lower.contains("open ")) {
            val launched = OmniAccessibilityService.launchAppByName(context, lower)
            if (launched) {
                return OsCommandResult(true, "অ্যাপটা খুলে দিলাম! আর কী করতে হবে?", actionSummary = "Launch App")
            }
        }

        return OsCommandResult(handled = false)
    }
}
