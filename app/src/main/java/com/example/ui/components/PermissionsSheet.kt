package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.service.PermissionsSnapshot
import com.example.ui.theme.LocalOmniTokens
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonRose

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionsBottomSheet(
    snapshot: PermissionsSnapshot,
    onDismiss: () -> Unit,
    onRequestAllRuntime: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenOverlay: () -> Unit,
    onOpenKeyboard: () -> Unit,
    onOpenWriteSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onPickPhoneFolder: () -> Unit,
    onOpenNotificationListener: () -> Unit = {}
) {
    val tokens = LocalOmniTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val progress = (snapshot.grantedCount.toFloat() / snapshot.totalCount.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.bgMid
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(tokens.accentPrimary.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Security, contentDescription = null, tint = tokens.accentPrimary)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "পারমিশন সেটআপ সেন্টার",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary
                    )
                    Text(
                        "${snapshot.grantedCount}/${snapshot.totalCount} টি চালু আছে • YouTube, স্ক্রিন পড়া ও ফাইল কন্ট্রোলের জন্য",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                color = if (snapshot.grantedCount >= 8) NeonEmerald else tokens.accentPrimary,
                trackColor = tokens.cardSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50))
            )

            Button(
                onClick = onRequestAllRuntime,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("grant_all_runtime_permissions_button")
            ) {
                Text("সব সাধারণ পারমিশন একবারে দাও")
            }

            Text(
                "১. সাধারণ রানটাইম পারমিশন",
                style = MaterialTheme.typography.titleMedium,
                color = tokens.accentTertiary,
                modifier = Modifier.padding(top = 4.dp)
            )

            PermissionStatusRow(Icons.Filled.Mic, "Microphone (মাইক্রোফোন)", "সবসময় কথা শোনার জন্য", snapshot.microphone, onRequestAllRuntime)
            PermissionStatusRow(Icons.Filled.Notifications, "Notifications", "ব্যাকগ্রাউন্ড লাইভ ভয়েসের জন্য", snapshot.notifications, onRequestAllRuntime)
            PermissionStatusRow(Icons.Filled.Call, "Phone & Calls", "কল ধরা ও কাটার জন্য", snapshot.phoneAndCalls, onRequestAllRuntime)
            PermissionStatusRow(Icons.Filled.Contacts, "Contacts", "নাম বলে কল/মেসেজের জন্য", snapshot.contacts, onRequestAllRuntime)
            PermissionStatusRow(Icons.Filled.Sms, "SMS", "মেসেজ পড়া ও পাঠানোর জন্য", snapshot.sms, onRequestAllRuntime)
            PermissionStatusRow(Icons.Filled.Bluetooth, "Bluetooth", "হেডসেট ও অডিও কন্ট্রোলের জন্য", snapshot.bluetooth, onRequestAllRuntime)

            Text(
                "২. স্পেশাল ফোন কন্ট্রোল (Android Settings)",
                style = MaterialTheme.typography.titleMedium,
                color = tokens.accentTertiary,
                modifier = Modifier.padding(top = 6.dp)
            )

            Text(
                "Android নিরাপত্তার কারণে নিচের সেটিংসগুলো ব্যবহারকারীকে এক ট্যাপে চালু করতে হয়।",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary
            )

            PermissionStatusRow(
                icon = Icons.Filled.AccessibilityNew,
                title = "Accessibility (সবচেয়ে জরুরি)",
                subtitle = "স্ক্রিন পড়া, YouTube স্ক্রল/সার্চ/ভিডিও ওপেন, ট্যাপ ও কমেন্ট",
                granted = snapshot.accessibility,
                onAction = onOpenAccessibility,
                actionLabel = "চালু করো",
                tag = "perm_row_accessibility"
            )
            PermissionStatusRow(
                icon = Icons.Filled.Layers,
                title = "Overlay Orb (Display over apps)",
                subtitle = "অন্য অ্যাপের উপর ভাসমান ভয়েস বাবল",
                granted = snapshot.overlay,
                onAction = onOpenOverlay,
                actionLabel = "চালু করো",
                tag = "perm_row_overlay"
            )
            PermissionStatusRow(
                icon = Icons.Filled.Keyboard,
                title = "Omni AI Keyboard",
                subtitle = "যেকোনো অ্যাপের বক্সে সরাসরি বাংলা/ইংরেজি লেখা",
                granted = snapshot.keyboard,
                onAction = onOpenKeyboard,
                actionLabel = "সেট করো",
                tag = "perm_row_keyboard"
            )
            PermissionStatusRow(
                icon = Icons.Filled.Tune,
                title = "Modify System Settings",
                subtitle = "ভয়েস দিয়ে ব্রাইটনেস ও ডিসপ্লে নিয়ন্ত্রণ",
                granted = snapshot.writeSettings,
                onAction = onOpenWriteSettings,
                actionLabel = "চালু করো",
                tag = "perm_row_write_settings"
            )
            PermissionStatusRow(
                icon = Icons.Filled.BatteryChargingFull,
                title = "Battery Unrestricted",
                subtitle = "ব্যাকগ্রাউন্ডে ভয়েস বন্ধ না হওয়ার জন্য",
                granted = snapshot.batteryUnrestricted,
                onAction = onOpenBatterySettings,
                actionLabel = "সেট করো",
                tag = "perm_row_battery"
            )
            PermissionStatusRow(
                icon = Icons.Filled.FolderOpen,
                title = "Phone Folder Access (SAF)",
                subtitle = "ফাইল ওপেন, তৈরি, এডিট, কপি, মুভ ও ডিলিট",
                granted = snapshot.folderAccess,
                onAction = onPickPhoneFolder,
                actionLabel = if (snapshot.folderAccess) "বদলাও" else "ফোল্ডার দাও",
                tag = "perm_row_folder"
            )
            PermissionStatusRow(
                icon = Icons.Filled.Notifications,
                title = "WhatsApp & Notification Reader",
                subtitle = "WhatsApp অটো-রিপ্লাই ও গ্রুপ মেসেজ পড়ে সামারি দেওয়ার জন্য",
                granted = snapshot.notificationAccess,
                onAction = onOpenNotificationListener,
                actionLabel = "চালু করো",
                tag = "perm_row_notification_listener"
            )

            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("permissions_sheet_done_button")
            ) {
                Text("ঠিক আছে, পরে আবার খুলবো")
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onAction: () -> Unit,
    actionLabel: String = "Allow",
    tag: String = ""
) {
    val tokens = LocalOmniTokens.current
    val statusColor = if (granted) NeonEmerald else NeonRose

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.cardSurface,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (granted) NeonEmerald.copy(alpha = 0.45f) else tokens.cardBorder,
                RoundedCornerShape(16.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (granted) Icons.Filled.CheckCircle else icon,
                contentDescription = title,
                tint = if (granted) NeonEmerald else tokens.accentPrimary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.textPrimary
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (granted) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xFF065F46).copy(alpha = 0.45f)
                ) {
                    Text(
                        "ON",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            } else {
                OutlinedButton(
                    onClick = onAction,
                    modifier = if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}
