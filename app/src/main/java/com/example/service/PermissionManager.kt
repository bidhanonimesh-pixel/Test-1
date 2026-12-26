package com.example.service

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat

data class PermissionsSnapshot(
    val microphone: Boolean = false,
    val notifications: Boolean = false,
    val phoneAndCalls: Boolean = false,
    val contacts: Boolean = false,
    val sms: Boolean = false,
    val bluetooth: Boolean = false,
    val accessibility: Boolean = false,
    val overlay: Boolean = false,
    val keyboard: Boolean = false,
    val writeSettings: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    val folderAccess: Boolean = false,
    val notificationAccess: Boolean = false
) {
    val grantedCount: Int
        get() = listOf(
            microphone, notifications, phoneAndCalls, contacts, sms, bluetooth,
            accessibility, overlay, keyboard, writeSettings, batteryUnrestricted,
            folderAccess, notificationAccess
        ).count { it }

    val totalCount: Int = 13
    val hasCoreControl: Boolean get() = microphone && accessibility
}

object PermissionManager {

    fun runtimePermissionsList(): Array<String> = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
        add(Manifest.permission.READ_PHONE_STATE)
        add(Manifest.permission.ANSWER_PHONE_CALLS)
        add(Manifest.permission.CALL_PHONE)
        add(Manifest.permission.READ_CONTACTS)
        add(Manifest.permission.SEND_SMS)
        add(Manifest.permission.READ_SMS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }.toTypedArray()

    fun snapshot(context: Context, safTreeUri: String): PermissionsSnapshot {
        fun granted(perm: String): Boolean =
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED

        val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            granted(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }

        val btOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            granted(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            true
        }

        val phoneOk = granted(Manifest.permission.READ_PHONE_STATE) &&
            granted(Manifest.permission.ANSWER_PHONE_CALLS)

        val smsOk = granted(Manifest.permission.SEND_SMS) &&
            granted(Manifest.permission.READ_SMS)

        val overlayOk = try {
            Settings.canDrawOverlays(context)
        } catch (_: Exception) {
            false
        }

        val writeSettingsOk = try {
            Settings.System.canWrite(context)
        } catch (_: Exception) {
            false
        }

        val batteryOk = try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        } catch (_: Exception) {
            false
        }

        val folderOk = safTreeUri.isNotBlank() && try {
            context.contentResolver.persistedUriPermissions.any {
                it.uri.toString() == safTreeUri && (it.isReadPermission || it.isWritePermission)
            }
        } catch (_: Exception) {
            false
        }

        return PermissionsSnapshot(
            microphone = granted(Manifest.permission.RECORD_AUDIO),
            notifications = notifOk,
            phoneAndCalls = phoneOk,
            contacts = granted(Manifest.permission.READ_CONTACTS),
            sms = smsOk,
            bluetooth = btOk,
            accessibility = isAccessibilityEnabled(context) || OmniAccessibilityService.instance != null,
            overlay = overlayOk,
            keyboard = isKeyboardEnabled(context),
            writeSettings = writeSettingsOk,
            batteryUnrestricted = batteryOk,
            folderAccess = folderOk,
            notificationAccess = isNotificationListenerEnabled(context) || WhatsAppNotificationListener.isConnected
        )
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        return try {
            val expected = ComponentName(context, OmniAccessibilityService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            enabled.split(':').any { entry ->
                val cn = ComponentName.unflattenFromString(entry)
                cn != null && cn.packageName == expected.packageName && cn.className == expected.className
            }
        } catch (_: Exception) {
            false
        }
    }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        return try {
            val expected = ComponentName(context, WhatsAppNotificationListener::class.java)
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            flat.split(':').any { entry ->
                val cn = ComponentName.unflattenFromString(entry)
                cn != null && cn.packageName == expected.packageName && cn.className == expected.className
            }
        } catch (_: Exception) {
            false
        }
    }

    fun isKeyboardEnabled(context: Context): Boolean {
        return try {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                ?: return false
            imm.enabledInputMethodList.any { it.packageName == context.packageName }
        } catch (_: Exception) {
            false
        }
    }
}
