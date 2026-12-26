package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ChatMessageEntity
import com.example.data.MemoryEntity
import com.example.data.OmniSettings
import com.example.data.PersonaId
import com.example.ui.components.GlassCard
import com.example.ui.theme.LocalOmniTokens

@Composable
fun ChatPersonaScreen(
    settings: OmniSettings,
    liveMood: String,
    messages: List<ChatMessageEntity>,
    memories: List<MemoryEntity>,
    onSelectPersona: (PersonaId) -> Unit,
    onSendMessage: (String) -> Unit,
    onTriggerProactive: () -> Unit,
    onAddMemory: (String, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onClearChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOmniTokens.current
    var inputText by remember { mutableStateOf("") }
    var memoryInput by remember { mutableStateOf("") }
    var showMemoryBank by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(bottom = 104.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("পার্সোনালিটি ও চ্যাট", style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
                Text("মুড: $liveMood", style = MaterialTheme.typography.bodyMedium, color = tokens.accentTertiary)
            }
            Row {
                IconButton(onClick = onTriggerProactive, modifier = Modifier.testTag("proactive_checkin_button")) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = "Proactive check-in", tint = tokens.accentPrimary)
                }
                IconButton(onClick = { showMemoryBank = !showMemoryBank }, modifier = Modifier.testTag("toggle_memory_button")) {
                    Icon(Icons.Filled.Psychology, contentDescription = "Toggle Memory Bank", tint = tokens.accentTertiary)
                }
                IconButton(onClick = onClearChat, modifier = Modifier.testTag("clear_chat_button")) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Clear Chat", tint = tokens.textSecondary)
                }
            }
        }

        // 8 Immersive Persona Switcher Cards
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(PersonaId.entries) { persona ->
                val selected = persona == settings.persona
                GlassCard(
                    modifier = Modifier
                        .width(146.dp)
                        .border(
                            if (selected) 2.dp else 1.dp,
                            if (selected) tokens.accentPrimary else tokens.cardBorder,
                            RoundedCornerShape(tokens.cornerRadiusDp.dp)
                        ),
                    onClick = { onSelectPersona(persona) }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("${persona.emoji} ${persona.titleBn}", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary, maxLines = 1)
                        Text(persona.tagline, style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary, maxLines = 2)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (showMemoryBank) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("পার্সোনাল মেমোরি ব্যাংক (${memories.size})", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = memoryInput,
                            onValueChange = { memoryInput = it },
                            placeholder = { Text("নতুন স্মৃতি বা পছন্দ...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            if (memoryInput.isNotBlank()) {
                                onAddMemory("preference", memoryInput)
                                memoryInput = ""
                            }
                        }) {
                            Text("Save")
                        }
                    }
                    memories.take(5).forEach { mem ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("• ${mem.content}", style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onDeleteMemory(mem.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete memory", tint = tokens.textSecondary)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Chat Feed
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "${settings.persona.emoji} ${settings.persona.titleBn} মোড প্রস্তুত",
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "একটা কথা বলেই দেখো—কিংবা উপরের ✨ আইকনে ট্যাপ করে প্রোঅ্যাক্টিভ চেক-ইন নাও!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary
                            )
                        }
                    }
                }
            }
            items(messages, key = { it.id }) { msg ->
                val isUser = msg.sender == "user"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isUser) tokens.accentPrimary.copy(alpha = 0.25f) else tokens.cardSurface,
                        modifier = Modifier
                            .border(
                                1.dp,
                                if (isUser) tokens.accentPrimary.copy(alpha = 0.55f) else tokens.cardBorder,
                                RoundedCornerShape(18.dp)
                            )
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = tokens.textPrimary
                            )
                            if (!isUser) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = msg.mood,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.accentTertiary
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Message composer
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("${settings.persona.titleBn} কে কিছু বলো...") },
                singleLine = true,
                shape = RoundedCornerShape(26.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_input_field")
            )
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(tokens.accentPrimary, tokens.accentTertiary)))
                    .clickable {
                        if (inputText.isNotBlank()) {
                            val txt = inputText
                            inputText = ""
                            onSendMessage(txt)
                        }
                    }
                    .testTag("chat_send_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White)
            }
        }
    }
}
