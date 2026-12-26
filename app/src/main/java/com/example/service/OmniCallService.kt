package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.telecom.TelecomManager
import android.telephony.SmsManager
import androidx.core.content.ContextCompat

/**
 * Helper service wrapping TelecomManager call actions and optional auto-reply SMS.
 */
class OmniCallService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_ANSWER_CALL -> answerRingingCall(this)
            ACTION_END_CALL -> endCurrentCall(this)
            ACTION_AUTO_REPLY -> {
                val number = intent.getStringExtra(EXTRA_NUMBER).orEmpty()
                val msg = intent.getStringExtra(EXTRA_MESSAGE).orEmpty()
                sendAutoReplySms(this, number, msg)
            }
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }

    companion object {
        const val ACTION_ANSWER_CALL = "com.example.action.ANSWER_CALL"
        const val ACTION_END_CALL = "com.example.action.END_CALL"
        const val ACTION_AUTO_REPLY = "com.example.action.AUTO_REPLY_SMS"
        const val EXTRA_NUMBER = "extra_number"
        const val EXTRA_MESSAGE = "extra_message"

        @SuppressLint("MissingPermission")
        fun answerRingingCall(context: Context): Boolean {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ANSWER_PHONE_CALLS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                VoiceStateBus.appendLog("Answer call permission needed")
                return false
            }
            return try {
                val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                    ?: run {
                        VoiceStateBus.appendLog("Telecom service unavailable")
                        return false
                    }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    @Suppress("DEPRECATION")
                    telecom.acceptRingingCall()
                    VoiceStateBus.appendLog("Call answered via TelecomManager")
                    true
                } else {
                    false
                }
            } catch (e: Exception) {
                VoiceStateBus.appendLog("Call answer failed: ${e.message}")
                false
            }
        }

        @SuppressLint("MissingPermission")
        fun endCurrentCall(context: Context): Boolean {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ANSWER_PHONE_CALLS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                VoiceStateBus.appendLog("End call permission needed")
                return false
            }
            return try {
                val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                    ?: run {
                        VoiceStateBus.appendLog("Telecom service unavailable")
                        return false
                    }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    @Suppress("DEPRECATION")
                    val ended = telecom.endCall()
                    VoiceStateBus.appendLog(if (ended) "Call ended" else "No active call to end")
                    ended
                } else {
                    false
                }
            } catch (e: Exception) {
                VoiceStateBus.appendLog("Call end failed: ${e.message}")
                false
            }
        }

        fun sendAutoReplySms(context: Context, phoneNumber: String, message: String): Boolean {
            if (phoneNumber.isBlank() || message.isBlank()) return false
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.SEND_SMS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                VoiceStateBus.appendLog("SEND_SMS permission needed for auto-reply")
                return false
            }
            return try {
                val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(SmsManager::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    SmsManager.getDefault()
                }
                smsManager.sendTextMessage(phoneNumber, null, message, null, null)
                VoiceStateBus.appendLog("Auto-reply SMS sent to $phoneNumber")
                true
            } catch (e: Exception) {
                VoiceStateBus.appendLog("SMS failed: ${e.message}")
                false
            }
        }
    }
}
