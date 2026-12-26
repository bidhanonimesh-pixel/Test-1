package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AppTab
import com.example.data.EvolveWidget
import com.example.data.OmniSettings
import com.example.data.PersonaId
import com.example.service.LiveVoiceState
import com.example.service.VoiceTelemetry
import com.example.ui.components.EqualizerBars
import com.example.ui.components.GlassCard
import com.example.ui.components.LiveMicStatusPill
import com.example.ui.components.NeonGradientMicRing
import com.example.ui.theme.LocalOmniTokens

@Composable
fun HomeScreen(
    settings: OmniSettings,
    telemetry: VoiceTelemetry,
    liveMood: String,
    isThinking: Boolean,
    mountedWidgets: List<EvolveWidget>,
    onToggleMasterVoice: () -> Unit,
    onBargeInOrToggle: () -> Unit,
    onPickAvatar: () -> Unit,
    onOpenSettings: () -> Unit,
    grantedPermissionsCount: Int = 0,
    totalPermissionsCount: Int = 12,
    onOpenPermissions: () -> Unit = {},
    onSendText: (String) -> Unit,
    onSelectPersona: (PersonaId) -> Unit,
    onNavigate: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOmniTokens.current
    var askInput by remember { mutableStateOf("") }
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_companion_avatar_1798227980523)
    } else null

    val minutes = (telemetry.sessionSeconds / 60).toString().padStart(2, '0')
    val seconds = (telemetry.sessionSeconds % 60).toString().padStart(2, '0')
    val timerLabel = "$minutes:$seconds"

    val statusHeading = when {
        isThinking || telemetry.state == LiveVoiceState.THINKING -> if (telemetry.isMasterSwitchOn) "ভাবছি • বললেই শুনবো" else "ভাবছি..."
        telemetry.state == LiveVoiceState.SPEAKING -> if (telemetry.isMasterSwitchOn) "কথা বলছি • বললেই থামবো" else "কথা বলছি..."
        telemetry.isMasterSwitchOn -> "আমি শুনছি..."
        else -> "ট্যাপ করো, কথা শুরু হোক"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 112.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Status Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LiveMicStatusPill(
                isLive = telemetry.isMasterSwitchOn,
                voiceState = telemetry.state,
                onClick = onToggleMasterVoice
            )
            Text(
                text = "YOUR AI COMPANION",
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.6.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = tokens.textSecondary.copy(alpha = 0.85f),
                maxLines = 1
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = tokens.cardSurface,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .border(
                            1.dp,
                            if (grantedPermissionsCount >= 8) tokens.accentTertiary.copy(alpha = 0.7f) else tokens.accentSecondary.copy(alpha = 0.7f),
                            RoundedCornerShape(50)
                        )
                        .clickable { onOpenPermissions() }
                        .testTag("permissions_badge_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Security,
                            contentDescription = "Open Permissions Center",
                            tint = if (grantedPermissionsCount >= 8) tokens.accentTertiary else tokens.accentSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "$grantedPermissionsCount/$totalPermissionsCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textPrimary,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = tokens.cardSurface,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .border(1.dp, tokens.cardBorder, RoundedCornerShape(50))
                        .clickable { onOpenSettings() }
                        .testTag("settings_badge_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = settings.provider.shortBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.accentTertiary,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            Icons.Filled.Settings,
                            contentDescription = "Open Settings",
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Companion Avatar Slot with Photo Picker Camera Button
        Box(contentAlignment = Alignment.BottomEnd) {
            Box(
                modifier = Modifier
                    .size(86.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(tokens.accentPrimary.copy(alpha = 0.4f), tokens.accentTertiary.copy(alpha = 0.2f))
                        )
                    )
                    .border(2.dp, tokens.accentPrimary.copy(alpha = 0.65f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                val model: Any = settings.customAvatarUri.ifBlank {
                    R.drawable.img_companion_avatar_1798227980523
                }
                AsyncImage(
                    model = model,
                    contentDescription = "Companion avatar",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(82.dp)
                        .clip(CircleShape)
                )
            }
            IconButton(
                onClick = onPickAvatar,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(tokens.bgMid)
                    .border(1.dp, tokens.accentTertiary, CircleShape)
                    .testTag("avatar_picker_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.CameraAlt,
                    contentDescription = "Upload custom avatar photo",
                    tint = tokens.accentTertiary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Giant Neon Gradient Ring Microphone Button
        NeonGradientMicRing(
            voiceState = telemetry.state,
            isMasterOn = telemetry.isMasterSwitchOn,
            onTap = onBargeInOrToggle
        )

        Text(
            text = statusHeading,
            style = MaterialTheme.typography.headlineMedium,
            color = tokens.textPrimary
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Persona, Live Mood, Session Timer & Turn Counter Row
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            item {
                BadgeChip("${settings.persona.emoji} ${settings.persona.titleBn}", tokens.accentPrimary)
            }
            item {
                BadgeChip(liveMood, tokens.accentTertiary)
            }
            item {
                BadgeChip("⏱ $timerLabel", tokens.accentSecondary)
            }
            item {
                BadgeChip("প্রশ্ন: ${telemetry.turnCount}", tokens.accentPrimary)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Animated Soundwave Equalizer Bars
        EqualizerBars(
            isActive = telemetry.isMasterSwitchOn || telemetry.state == LiveVoiceState.SPEAKING || isThinking,
            amplitude = telemetry.amplitude
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Sleek Live Readout Box
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val heard = telemetry.partialTranscript.ifBlank {
                    telemetry.lastHeardText.ifBlank { "মাইক রিং-এ একবার ট্যাপ করো, হাত না ছুঁয়েই কথা বলো।" }
                }
                Text(
                    text = "তুমি: $heard",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val reply = telemetry.lastAiReply.ifBlank {
                    "আমি প্রস্তুত আছি—তোমার মন যা বলছে বলে ফেলো!"
                }
                Text(
                    text = "${settings.persona.emoji} $reply",
                    style = MaterialTheme.typography.bodyLarge,
                    color = tokens.textPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Rounded "Ask me anything..." Quick Text Bar
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, tokens.cardBorder, RoundedCornerShape(30.dp)),
            shape = RoundedCornerShape(30.dp),
            color = tokens.cardSurface
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = askInput,
                    onValueChange = { askInput = it },
                    placeholder = {
                        Text("Ask me anything...", color = tokens.textSecondary.copy(alpha = 0.65f))
                    },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = tokens.textPrimary,
                        unfocusedTextColor = tokens.textPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("home_ask_input")
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(tokens.accentPrimary, tokens.accentTertiary))
                        )
                        .clickable {
                            if (askInput.isNotBlank()) {
                                val text = askInput
                                askInput = ""
                                onSendText(text)
                            }
                        }
                        .testTag("home_send_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send message",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 3 Sleek Glass Shortcut Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ShortcutGlassCard(
                title = "Chat",
                subtitle = "পার্সোনালিটি",
                icon = Icons.Filled.ChatBubbleOutline,
                accent = tokens.accentPrimary,
                modifier = Modifier.weight(1f).testTag("shortcut_chat"),
                onClick = { onNavigate(AppTab.CHAT) }
            )
            ShortcutGlassCard(
                title = "Create",
                subtitle = "ছবি ও ফাইল",
                icon = Icons.Filled.Description,
                accent = tokens.accentTertiary,
                modifier = Modifier.weight(1f).testTag("shortcut_create"),
                onClick = { onNavigate(AppTab.CONTROL) }
            )
            ShortcutGlassCard(
                title = "Control",
                subtitle = "ব্যাকগ্রাউন্ড টাস্ক",
                icon = Icons.Filled.SettingsRemote,
                accent = tokens.accentSecondary,
                modifier = Modifier.weight(1f).testTag("shortcut_control"),
                onClick = { onNavigate(AppTab.CONTROL) }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Horizontal Quick Persona Chip Selector
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(PersonaId.entries) { persona ->
                val selected = persona == settings.persona
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) tokens.accentPrimary.copy(alpha = 0.25f) else tokens.cardSurface,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .border(
                            1.dp,
                            if (selected) tokens.accentPrimary else tokens.cardBorder,
                            RoundedCornerShape(50)
                        )
                        .clickable { onSelectPersona(persona) }
                        .testTag("persona_chip_${persona.key}")
                ) {
                    Text(
                        text = "${persona.emoji} ${persona.titleBn}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) tokens.textPrimary else tokens.textSecondary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }
            }
        }

        // Dynamically Mounted Self-Evolve Widgets
        if (mountedWidgets.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            mountedWidgets.forEach { widget ->
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Timer,
                            contentDescription = widget.title,
                            tint = tokens.accentTertiary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(widget.title, style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                            Text(widget.subtitle, style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BadgeChip(text: String, accent: Color) {
    val tokens = LocalOmniTokens.current
    Surface(
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = 0.16f),
        modifier = Modifier.border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(50))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = tokens.textPrimary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun ShortcutGlassCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tokens = LocalOmniTokens.current
    GlassCard(modifier = modifier, onClick = onClick) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(18.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary, maxLines = 1)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
