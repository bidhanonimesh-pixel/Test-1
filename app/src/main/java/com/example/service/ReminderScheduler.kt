package com.example.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.AlarmClock
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ParsedTimeSpec(
    val hour24: Int,
    val minute: Int,
    val triggerAtMs: Long,
    val isRelative: Boolean,
    val relativeSeconds: Int,
    val label: String
)

/**
 * Sets real Android Clock alarms, timers, and scheduled AlarmManager reminder notifications.
 * Parses natural Bengali (সকাল ৭টা, রাত ১০টা ৩০, ১০ মিনিট পর) and English (7:30 am, in 5 minutes) times.
 */
object ReminderScheduler {

    fun normalizeBengaliDigits(text: String): String = text.map { ch ->
        when (ch) {
            '০' -> '0'
            '১' -> '1'
            '২' -> '2'
            '৩' -> '3'
            '৪' -> '4'
            '৫' -> '5'
            '৬' -> '6'
            '৭' -> '7'
            '৮' -> '8'
            '৯' -> '9'
            else -> ch
        }
    }.joinToString("")

    fun parseTime(rawText: String, defaultMinutesAhead: Int = 10): ParsedTimeSpec {
        val norm = normalizeBengaliDigits(rawText.lowercase())

        // 1. Relative: "10 মিনিট পর", "2 ঘণ্টা পর", "in 5 minutes", "30 seconds"
        val hourRel = Regex("(\\d+)\\s*(?:ঘণ্টা|ঘন্টা|hour|hr)").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val minRel = Regex("(\\d+)\\s*(?:মিনিট|minute|min)").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val secRel = Regex("(\\d+)\\s*(?:সেকেন্ড|second|sec)").find(norm)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

        if (hourRel > 0 || minRel > 0 || secRel > 0) {
            val totalSec = (hourRel * 3600 + minRel * 60 + secRel).coerceAtLeast(10)
            val cal = Calendar.getInstance().apply { add(Calendar.SECOND, totalSec) }
            return ParsedTimeSpec(
                hour24 = cal.get(Calendar.HOUR_OF_DAY),
                minute = cal.get(Calendar.MINUTE),
                triggerAtMs = cal.timeInMillis,
                isRelative = true,
                relativeSeconds = totalSec,
                label = cleanLabel(rawText)
            )
        }

        // 2. Absolute clock time: "7:30", "সকাল 7টা", "রাত 10টা 30", "8 pm"
        val colonMatch = Regex("(\\d{1,2})\\s*:\\s*(\\d{2})").find(norm)
        val bnHourMatch = Regex("(\\d{1,2})\\s*(?:টা|টায়|টায়)(?:\\s*(\\d{1,2}))?").find(norm)
        val plainAmPm = Regex("(\\d{1,2})\\s*(am|pm)").find(norm)

        var hour = -1
        var minute = 0
        when {
            colonMatch != null -> {
                hour = colonMatch.groupValues[1].toIntOrNull() ?: -1
                minute = colonMatch.groupValues[2].toIntOrNull() ?: 0
            }
            bnHourMatch != null -> {
                hour = bnHourMatch.groupValues[1].toIntOrNull() ?: -1
                minute = bnHourMatch.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
            }
            plainAmPm != null -> {
                hour = plainAmPm.groupValues[1].toIntOrNull() ?: -1
                minute = 0
            }
        }

        if (hour in 0..23) {
            val isPm = norm.contains("pm") || norm.contains("রাত") || norm.contains("বিকাল") ||
                norm.contains("বিকেল") || norm.contains("সন্ধ্যা") || norm.contains("দুপুর")
            val isAm = norm.contains("am") || norm.contains("সকাল") || norm.contains("ভোর")
            if (isPm && hour in 1..11) hour += 12
            if (isAm && hour == 12) hour = 0
            minute = minute.coerceIn(0, 59)

            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis() + 5_000L) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }
            return ParsedTimeSpec(
                hour24 = hour,
                minute = minute,
                triggerAtMs = cal.timeInMillis,
                isRelative = false,
                relativeSeconds = 0,
                label = cleanLabel(rawText)
            )
        }

        // Default fallback: defaultMinutesAhead from now
        val cal = Calendar.getInstance().apply { add(Calendar.MINUTE, defaultMinutesAhead) }
        return ParsedTimeSpec(
            hour24 = cal.get(Calendar.HOUR_OF_DAY),
            minute = cal.get(Calendar.MINUTE),
            triggerAtMs = cal.timeInMillis,
            isRelative = true,
            relativeSeconds = defaultMinutesAhead * 60,
            label = cleanLabel(rawText)
        )
    }

    private fun cleanLabel(raw: String): String {
        val stripped = raw
            .replace(Regex("(?i)(এলার্ম|অ্যালার্ম|রিমাইন্ডার|টাইমার|মনে করিয়ে দিও|মনে করাই দিবা|সেট করো|দাও|লাগাও|set alarm|alarm|timer|remind me|reminder|task|টাস্ক|যোগ করো|for|at|in)"), " ")
            .replace(Regex("[০-৯0-9]+\\s*(?:টা|টায়|টায়|মিনিট|ঘণ্টা|ঘন্টা|সেকেন্ড|am|pm|minutes?|min|hours?|hr|seconds?|sec|:)"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return stripped.ifBlank { "OmniPersona টাস্ক" }.take(60)
    }

    fun formatTime(epochMs: Long): String {
        val sdf = SimpleDateFormat("hh:mm a, dd MMM", Locale.getDefault())
        return sdf.format(Date(epochMs))
    }

    fun setSystemAlarm(context: Context, spec: ParsedTimeSpec): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, spec.hour24)
            putExtra(AlarmClock.EXTRA_MINUTES, spec.minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, spec.label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val ok = OmniAccessibilityService.startActivitySafely(context, intent)
        VoiceStateBus.appendLog("Alarm intent -> ${spec.hour24}:${spec.minute.toString().padStart(2, '0')} (${spec.label}) ok=$ok")
        return ok
    }

    fun setSystemTimer(context: Context, seconds: Int, label: String): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(10))
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "OmniPersona Timer" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val ok = OmniAccessibilityService.startActivitySafely(context, intent)
        VoiceStateBus.appendLog("Timer intent -> ${seconds}s ($label) ok=$ok")
        return ok
    }

    fun scheduleReminderNotification(context: Context, requestId: Int, title: String, triggerAtMs: Long): Boolean {
        return try {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
            val pi = PendingIntent.getBroadcast(
                context,
                requestId,
                Intent(context, ReminderReceiver::class.java).apply {
                    putExtra(ReminderReceiver.EXTRA_ID, requestId)
                    putExtra(ReminderReceiver.EXTRA_TITLE, title)
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
            }
            VoiceStateBus.appendLog("Reminder scheduled: $title at ${formatTime(triggerAtMs)}")
            true
        } catch (e: Exception) {
            VoiceStateBus.appendLog("Reminder schedule error: ${e.message}")
            false
        }
    }
}
