package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebView
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.FileFormat
import com.example.data.GeneratedFileEntity
import com.example.data.PhoneFileItem
import com.example.service.VoiceTelemetry
import com.example.ui.components.GlassCard
import com.example.ui.theme.LocalOmniTokens
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonRose

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ControlStudioScreen(
    telemetry: VoiceTelemetry,
    osLogs: List<String>,
    wsConnected: Boolean,
    wsStatus: String,
    studioFormat: FileFormat,
    studioFileName: String,
    studioCode: String,
    savedFiles: List<GeneratedFileEntity>,
    phoneFiles: List<PhoneFileItem> = emptyList(),
    hasFolderAccess: Boolean = false,
    grantedPermissionsCount: Int = 0,
    totalPermissionsCount: Int = 12,
    onOpenPermissions: () -> Unit = {},
    onQuickVoiceCommand: (String) -> Unit = {},
    onToggleOverlay: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenKeyboardSettings: () -> Unit,
    onPickPhoneFolder: () -> Unit = {},
    onRefreshPhoneFiles: () -> Unit = {},
    onCreatePhoneFile: (String, String) -> Unit = { _, _ -> },
    onReadPhoneFile: (PhoneFileItem, (String) -> Unit) -> Unit = { _, _ -> },
    onSavePhoneFileEdit: (String, String) -> Unit = { _, _ -> },
    onRequestCopyPhoneFile: (PhoneFileItem) -> Unit = {},
    onRequestMovePhoneFile: (PhoneFileItem) -> Unit = {},
    onDeletePhoneFile: (PhoneFileItem) -> Unit = {},
    onOpenPhoneFileExternal: (PhoneFileItem) -> Unit = {},
    onAnswerCall: () -> Unit,
    onEndCall: () -> Unit,
    onToggleServer: () -> Unit,
    onSelectFormat: (FileFormat) -> Unit,
    onChangeFileName: (String) -> Unit,
    onChangeCode: (String) -> Unit,
    onRegenerateTemplate: () -> Unit,
    onSaveFile: () -> Unit,
    onLoadFile: (GeneratedFileEntity) -> Unit,
    onDeleteFile: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOmniTokens.current
    var showPreview by remember { mutableStateOf(true) }
    var sectionIndex by remember { mutableIntStateOf(0) } // 0 = Control, 1 = File Studio, 2 = Phone Files

    // Phone Files inline editor / dialogs state
    var newFileName by remember { mutableStateOf("omni_note.txt") }
    var newFileContent by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<PhoneFileItem?>(null) }
    var editingText by remember { mutableStateOf("") }
    var pendingDeleteItem by remember { mutableStateOf<PhoneFileItem?>(null) }
    var pendingMoveItem by remember { mutableStateOf<PhoneFileItem?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "কন্ট্রোল ও ফাইল স্টুডিও",
            style = MaterialTheme.typography.titleLarge,
            color = tokens.textPrimary,
            modifier = Modifier.padding(top = 8.dp)
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = sectionIndex == 0,
                    onClick = { sectionIndex = 0 },
                    label = { Text("Phone Control") },
                    modifier = Modifier.testTag("tab_phone_control")
                )
            }
            item {
                FilterChip(
                    selected = sectionIndex == 1,
                    onClick = { sectionIndex = 1 },
                    label = { Text("File Studio (${savedFiles.size})") },
                    modifier = Modifier.testTag("tab_file_studio")
                )
            }
            item {
                FilterChip(
                    selected = sectionIndex == 2,
                    onClick = { sectionIndex = 2 },
                    label = { Text("Phone Files (${phoneFiles.size})") },
                    modifier = Modifier.testTag("tab_phone_files")
                )
            }
        }

        when (sectionIndex) {
            0 -> {
                // Live Cursor & Screen Snapshot Deck
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("AI কার্সর ও স্ক্রিন ভিশন", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                            Text(
                                "${telemetry.detectedScreenItems} nodes",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.accentTertiary
                            )
                        }
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(175.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(tokens.bgTop)
                                .border(1.dp, tokens.cardBorder, RoundedCornerShape(18.dp))
                        ) {
                            val targetX by animateDpAsState(
                                targetValue = ((maxWidth - 28.dp) * telemetry.cursorXFrac.coerceIn(0.05f, 0.95f)),
                                label = "cursorX"
                            )
                            val targetY by animateDpAsState(
                                targetValue = ((maxHeight - 28.dp) * telemetry.cursorYFrac.coerceIn(0.05f, 0.95f)),
                                label = "cursorY"
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Active: ${telemetry.activePackage.ifBlank { "OmniPersona Home" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.accentTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    telemetry.lastScreenSummary.ifBlank { telemetry.lastOsActionLog },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.textSecondary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .offset(x = targetX, y = targetY)
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(tokens.accentPrimary.copy(alpha = 0.85f))
                                    .border(2.dp, Color.White, CircleShape)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onQuickVoiceCommand("স্ক্রিন পড়ো") },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Read")
                            }
                            OutlinedButton(
                                onClick = { onQuickVoiceCommand("পিছনে যাও") },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Back")
                            }
                            OutlinedButton(
                                onClick = { onQuickVoiceCommand("হোমে যাও") },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Home")
                            }
                            OutlinedButton(
                                onClick = { onQuickVoiceCommand("পজ করো") },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Pause")
                            }
                        }
                    }
                }

                // Permissions & OS Services
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("OS সার্ভিস ও পারমিশন ডেক", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                        Button(
                            onClick = onOpenPermissions,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("open_permissions_center_button")
                        ) {
                            Icon(Icons.Filled.Security, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("সব পারমিশন সেটআপ ($grantedPermissionsCount/$totalPermissionsCount)")
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Floating AI Orb Overlay", color = tokens.textPrimary)
                            Switch(checked = telemetry.isOverlayActive, onCheckedChange = { onToggleOverlay() })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onOpenAccessibilitySettings, modifier = Modifier.weight(1f)) {
                                Text("Accessibility")
                            }
                            OutlinedButton(onClick = onOpenOverlaySettings, modifier = Modifier.weight(1f)) {
                                Text("Overlay")
                            }
                            OutlinedButton(onClick = onOpenKeyboardSettings, modifier = Modifier.weight(1f)) {
                                Text("Keyboard")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Live Server WebSocket", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                                Text(wsStatus, style = MaterialTheme.typography.bodyMedium, color = if (wsConnected) NeonEmerald else tokens.textSecondary)
                            }
                            Button(onClick = onToggleServer) {
                                Text(if (wsConnected) "Disconnect" else "Connect")
                            }
                        }
                    }
                }

                // Telecom Call Control
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("কল কন্ট্রোল (TelecomManager)", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = onAnswerCall, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.Call, contentDescription = "Answer Call")
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("কল ধরো")
                            }
                            OutlinedButton(onClick = onEndCall, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.CallEnd, contentDescription = "End Call", tint = NeonRose)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("কল কাটো", color = NeonRose)
                            }
                        }
                    }
                }

                // Live OS Action Log
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("লাইভ এক্সিকিউশন লগ", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                        osLogs.take(6).forEach { logLine ->
                            Text("• $logLine", style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
                        }
                    }
                }
            }

            1 -> {
                // File Studio (In-App Artifact Builder)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(FileFormat.entries) { fmt ->
                        FilterChip(
                            selected = studioFormat == fmt,
                            onClick = { onSelectFormat(fmt) },
                            label = { Text(".${fmt.ext}") }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = studioFileName,
                        onValueChange = onChangeFileName,
                        label = { Text("File Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onRegenerateTemplate) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Generate template", tint = tokens.accentTertiary)
                    }
                    IconButton(onClick = onSaveFile, modifier = Modifier.testTag("save_studio_file_button")) {
                        Icon(Icons.Filled.Save, contentDescription = "Save file", tint = tokens.accentPrimary)
                    }
                }

                OutlinedTextField(
                    value = studioCode,
                    onValueChange = onChangeCode,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    minLines = 7,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = showPreview,
                        onClick = { showPreview = !showPreview },
                        label = { Text(if (showPreview) "Hide Preview" else "Show Preview") }
                    )
                }

                if (showPreview && studioFormat in listOf(FileFormat.HTML, FileFormat.SVG, FileFormat.DOC)) {
                    GlassCard(modifier = Modifier.fillMaxWidth().height(230.dp)) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = false
                                    settings.allowFileAccess = false
                                }
                            },
                            update = { webView ->
                                val mime = if (studioFormat == FileFormat.SVG) "image/svg+xml" else "text/html"
                                webView.loadDataWithBaseURL(null, studioCode, mime, "UTF-8", null)
                            }
                        )
                    }
                }

                Text("ফাইল লাইব্রেরি (${savedFiles.size})", style = MaterialTheme.typography.titleMedium, color = tokens.textSecondary)
                savedFiles.forEach { file ->
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onLoadFile(file) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${file.fileName}.${file.formatExt}", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                                Text(file.content.take(60).replace("\n", " "), style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary, maxLines = 1)
                            }
                            IconButton(onClick = { onDeleteFile(file.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete file", tint = NeonRose)
                            }
                        }
                    }
                }
            }

            else -> {
                // SAF Real Phone Files Manager
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = tokens.accentTertiary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("ফোনের রিয়েল ফাইল ম্যানেজার (SAF)", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                        }
                        Text(
                            if (hasFolderAccess) {
                                "ফোল্ডার যুক্ত আছে। এখান থেকে ফাইল তৈরি, ওপেন, এডিট, কপি, মুভ ও ডিলিট করতে পারবে।"
                            } else {
                                "Android ও Play নীতিমালা মেনে আগে একটি ফোনের ফোল্ডার সিলেক্ট করো—তাহলেই আমি সেই ফোল্ডারের সব ফাইল পরিচালনা করতে পারবো।"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onPickPhoneFolder,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("pick_phone_folder_button")
                            ) {
                                Icon(Icons.Filled.CreateNewFolder, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (hasFolderAccess) "ফোল্ডার বদলাও" else "ফোল্ডার অ্যাক্সেস দাও")
                            }
                            if (hasFolderAccess) {
                                OutlinedButton(
                                    onClick = { showCreateDialog = true },
                                    modifier = Modifier.testTag("create_phone_file_button")
                                ) {
                                    Text("+ নতুন ফাইল")
                                }
                                IconButton(onClick = onRefreshPhoneFiles) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh files", tint = tokens.accentPrimary)
                                }
                            }
                        }
                    }
                }

                if (hasFolderAccess && phoneFiles.isEmpty()) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "এই ফোল্ডারে এখনো কোনো ফাইল নেই। '+ নতুন ফাইল' চাপো বা ফোনের ফাইল এখানে রাখো।",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                phoneFiles.forEach { item ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (item.isDirectory) Icons.Filled.Folder else Icons.Filled.Description,
                                    contentDescription = item.name,
                                    tint = if (item.isDirectory) tokens.accentSecondary else tokens.accentPrimary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        item.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = tokens.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        if (item.isDirectory) "ফোল্ডার" else "${item.sizeBytes} bytes • ${item.mimeType}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (!item.isDirectory) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    IconButton(onClick = { onOpenPhoneFileExternal(item) }) {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open external", tint = tokens.accentTertiary)
                                    }
                                    if (item.mimeType.startsWith("text/") || item.name.endsWith(".txt") || item.name.endsWith(".md") || item.name.endsWith(".json") || item.name.endsWith(".html")) {
                                        IconButton(onClick = {
                                            onReadPhoneFile(item) { content ->
                                                editingText = content
                                                editingItem = item
                                            }
                                        }) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Edit file", tint = tokens.accentPrimary)
                                        }
                                    }
                                    IconButton(onClick = { onRequestCopyPhoneFile(item) }) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy to folder", tint = tokens.accentSecondary)
                                    }
                                    IconButton(onClick = { pendingMoveItem = item }) {
                                        Icon(Icons.Filled.DriveFileMove, contentDescription = "Move to folder", tint = tokens.accentSecondary)
                                    }
                                    IconButton(onClick = { pendingDeleteItem = item }) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete file", tint = NeonRose)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Create new real phone file dialog
    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("নতুন ফাইল তৈরি করো") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newFileName,
                        onValueChange = { newFileName = it },
                        label = { Text("ফাইলের নাম") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newFileContent,
                        onValueChange = { newFileContent = it },
                        label = { Text("ভেতরের লেখা") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreatePhoneFile(newFileName, newFileContent)
                    newFileContent = ""
                    showCreateDialog = false
                }) { Text("তৈরি করো") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("বাতিল") }
            }
        )
    }

    // Inline text editor dialog
    editingItem?.let { item ->
        AlertDialog(
            onDismissRequest = { editingItem = null },
            title = { Text("এডিট: ${item.name}") },
            text = {
                OutlinedTextField(
                    value = editingText,
                    onValueChange = { editingText = it },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    minLines = 6,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onSavePhoneFileEdit(item.uri, editingText)
                    editingItem = null
                }) { Text("সেভ করো") }
            },
            dismissButton = {
                TextButton(onClick = { editingItem = null }) { Text("বন্ধ করো") }
            }
        )
    }

    // Confirm Move dialog
    pendingMoveItem?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingMoveItem = null },
            title = { Text("ফাইল মুভ নিশ্চিত করো") },
            text = { Text("'${item.name}' নতুন ফোল্ডারে কপি করে বর্তমান ফোল্ডার থেকে সরানো হবে। চালিয়ে যেতে চাও?") },
            confirmButton = {
                Button(onClick = {
                    pendingMoveItem = null
                    onRequestMovePhoneFile(item)
                }) { Text("ফোল্ডার বেছে নাও") }
            },
            dismissButton = {
                TextButton(onClick = { pendingMoveItem = null }) { Text("বাতিল") }
            }
        )
    }

    // Confirm Delete dialog
    pendingDeleteItem?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            title = { Text("ফাইল ডিলিট নিশ্চিত করো") },
            text = { Text("'${item.name}' স্থায়ীভাবে ডিলিট করতে চাও?") },
            confirmButton = {
                Button(onClick = {
                    onDeletePhoneFile(item)
                    pendingDeleteItem = null
                }) { Text("হ্যাঁ, ডিলিট করো") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteItem = null }) { Text("বাতিল") }
            }
        )
    }
}
