package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EvolutionPatchEntity
import com.example.data.OmniSettings
import com.example.ui.components.GlassCard
import com.example.ui.theme.LocalOmniTokens

@Composable
fun EvolveScreen(
    settings: OmniSettings,
    patchCode: String,
    history: List<EvolutionPatchEntity>,
    onPatchCodeChange: (String) -> Unit,
    onGeneratePatch: (String) -> Unit,
    onApplyLivePatch: (String) -> Unit,
    onRollback: () -> Unit,
    onResetDefault: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOmniTokens.current
    var prompt by remember { mutableStateOf("") }

    val quickPresets = listOf(
        "থিমটা সোনালি ও রাজকীয় করো",
        "বাটনগুলো আরও রাউন্ড করো",
        "একটা কুইক নোট উইজেট যোগ করো",
        "একটা ফোকাস টাইমার বসাও",
        "Cyber Mint থিম দাও"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Self-Evolving Live Builder", style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
                Text("বর্তমান ভার্সন: ${settings.currentVersion}", style = MaterialTheme.typography.bodyMedium, color = tokens.accentTertiary)
            }
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = tokens.accentPrimary)
        }

        // Quick Prompts
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(quickPresets) { preset ->
                FilterChip(
                    selected = false,
                    onClick = {
                        prompt = preset
                        onGeneratePatch(preset)
                    },
                    label = { Text(preset) }
                )
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("কী পরিবর্তন করতে চাও?") },
                    placeholder = { Text("যেমন: থিমটা সোনালি ও রাজকীয় করো") },
                    modifier = Modifier.fillMaxWidth().testTag("evolve_prompt_input")
                )
                Button(
                    onClick = { onGeneratePatch(prompt.ifBlank { "gold theme" }) },
                    modifier = Modifier.fillMaxWidth().testTag("generate_patch_button")
                ) {
                    Text("প্যাচ কোড তৈরি করো")
                }

                Text("লাইভ UI প্যাচ এডিটর (JSON)", style = MaterialTheme.typography.labelLarge, color = tokens.textSecondary)
                OutlinedTextField(
                    value = patchCode,
                    onValueChange = onPatchCodeChange,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    minLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = { onApplyLivePatch(prompt.ifBlank { "Live UI Patch" }) },
                    modifier = Modifier.fillMaxWidth().testTag("apply_live_patch_button")
                ) {
                    Text("এখনই লাইভ অ্যাপে প্রয়োগ করো")
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onRollback,
                        enabled = history.isNotEmpty(),
                        modifier = Modifier.weight(1f).testTag("rollback_patch_button")
                    ) {
                        Icon(Icons.Filled.Undo, contentDescription = "Undo")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Undo")
                    }
                    OutlinedButton(
                        onClick = onResetDefault,
                        modifier = Modifier.weight(1f).testTag("reset_default_button")
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = "Reset")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset")
                    }
                }
            }
        }

        // Evolution History
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.History, contentDescription = null, tint = tokens.accentTertiary)
            Spacer(modifier = Modifier.width(6.dp))
            Text("ইভোলিউশন হিস্ট্রি (${history.size})", style = MaterialTheme.typography.titleMedium, color = tokens.textSecondary)
        }
        history.forEach { item ->
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("${item.version} • ${item.label}", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                    Text(item.promptText, style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
                }
            }
        }
    }
}
