package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebView
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.FileFormat
import com.example.data.GeneratedFileEntity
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
    onToggleOverlay: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenKeyboardSettings: () -> Unit,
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
    var cursorX by remember { mutableFloatStateOf(0.50f) }
    var cursorY by remember { mutableFloatStateOf(0.45f) }
    var showPreview by remember { mutableStateOf(true) }
    var sectionIndex by remember { mutableStateOf(0) } // 0 = Control Deck, 1 = File Studio

    val animX by animateDpAsState((cursorX * 180f).dp, label = "cursorX")
    val animY by animateDpAsState((cursorY * 140f).dp, label = "cursorY")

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

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = sectionIndex == 0,
                onClick = { sectionIndex = 0 },
                label = { Text("Phone Control") },
                modifier = Modifier.testTag("tab_phone_control")
            )
            FilterChip(
                selected = sectionIndex == 1,
                onClick = { sectionIndex = 1 },
                label = { Text("File Studio (${savedFiles.size})") },
                modifier = Modifier.testTag("tab_file_studio")
            )
        }

        if (sectionIndex == 0) {
            // Virtual AI Cursor Preview Deck
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("ভার্চুয়াল AI কার্সর ও স্ক্রিন প্রিভিউ", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(175.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(tokens.bgTop)
                            .border(1.dp, tokens.cardBorder, RoundedCornerShape(18.dp))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Active: ${telemetry.activePackage.ifBlank { "Simulated Home" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.accentTertiary
                            )
                            Text(
                                telemetry.lastOsActionLog,
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .offset(x = animX, y = animY)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(tokens.accentPrimary.copy(alpha = 0.8f))
                                .border(2.dp, Color.White, CircleShape)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { cursorX = 0.18f; cursorY = 0.25f }, modifier = Modifier.weight(1f)) {
                            Text("Top Tap")
                        }
                        OutlinedButton(onClick = { cursorX = 0.52f; cursorY = 0.70f }, modifier = Modifier.weight(1f)) {
                            Text("Scroll")
                        }
                        OutlinedButton(onClick = { cursorX = 0.80f; cursorY = 0.45f }, modifier = Modifier.weight(1f)) {
                            Text("Send")
                        }
                    }
                }
            }

            // Permissions & OS Services
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("OS সার্ভিস ও পারমিশন ডেক", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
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
        } else {
            // File Studio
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
                FilterChip(selected = showPreview, onClick = { showPreview = !showPreview }, label = { Text(if (showPreview) "Hide Preview" else "Show Preview") })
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
    }
}
