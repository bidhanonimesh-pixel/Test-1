package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

/**
 * Receives AlarmManager triggers for scheduled reminders and tasks.
 * Posts a high-priority notification and emits a spoken alert if Live Voice is active.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_ID, (System.currentTimeMillis() % 100000).toInt())
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "OmniPersona রিমাইন্ডার" }

        ensureChannel(context)
        val openIntent = PendingIntent.getActivity(
            context,
            id,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_omni)
            .setContentTitle("রিমাইন্ডার: $title")
            .setContentText("সময় হয়ে গেছে — $title")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        try {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.notify(id, notification)
        } catch (_: Exception) {
        }

        VoiceStateBus.appendLog("Reminder fired: $title")
        if (VoiceStateBus.telemetry.value.isMasterSwitchOn) {
            VoiceStateBus.emit(
                VoiceEvent.SpeakRequest("মনে করিয়ে দিচ্ছি! সময় হয়ে গেছে: $title", onCompleteResume = true)
            )
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.reminder_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.reminder_channel_description)
                }
                context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "omni_reminders_channel"
        const val EXTRA_ID = "extra_reminder_id"
        const val EXTRA_TITLE = "extra_reminder_title"
    }
}
