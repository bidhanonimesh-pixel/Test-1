package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.AiProvider
import com.example.data.OmniSettings
import com.example.data.ThemePreset
import com.example.data.VoiceEngine
import com.example.ui.theme.LocalOmniTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    settings: OmniSettings,
    apiTestStatus: String?,
    isTestingApi: Boolean,
    onDismiss: () -> Unit,
    onUpdateSettings: ((OmniSettings) -> OmniSettings) -> Unit,
    onTestApi: () -> Unit,
    onTestVoice: () -> Unit
) {
    val tokens = LocalOmniTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.bgMid,
        contentColor = tokens.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("সেটিংস ও API কী", style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_settings_button")) {
                    Icon(Icons.Filled.Close, contentDescription = "Close Settings", tint = tokens.textSecondary)
                }
            }

            // User Name
            OutlinedTextField(
                value = settings.userName,
                onValueChange = { v -> onUpdateSettings { it.copy(userName = v) } },
                label = { Text("তোমার নাম / ডাকনাম") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("settings_username_input")
            )

            // Theme Preset selector
            Text("থিম প্রিসেট", style = MaterialTheme.typography.titleMedium, color = tokens.textSecondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ThemePreset.entries) { preset ->
                    FilterChip(
                        selected = settings.themePreset == preset,
                        onClick = { onUpdateSettings { it.copy(themePreset = preset, customAccentHex = "") } },
                        label = { Text(preset.label) }
                    )
                }
            }

            // AI Provider Router
            Text("AI প্রোভাইডার রাউটার", style = MaterialTheme.typography.titleMedium, color = tokens.textSecondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AiProvider.entries) { prov ->
                    FilterChip(
                        selected = settings.provider == prov,
                        onClick = { onUpdateSettings { it.copy(provider = prov) } },
                        label = { Text(prov.label) },
                        modifier = Modifier.testTag("provider_chip_${prov.name.lowercase()}")
                    )
                }
            }

            when (settings.provider) {
                AiProvider.DEMO -> {
                    Surface(
                        color = tokens.cardSurface,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, tokens.cardBorder, RoundedCornerShape(14.dp))
                    ) {
                        Text(
                            text = "অফলাইন ডেমো মোড চালু আছে — কোনো API কী ছাড়াই চলবে। লাইভ AI উত্তরের জন্য উপরে Gemini (API Key), OpenRouter অথবা Claude বেছে নিয়ে তোমার কী বসাও।",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                AiProvider.GEMINI_API_KEY -> {
                    ApiKeyTextField(
                        value = settings.geminiApiKey,
                        onValueChange = { v -> onUpdateSettings { it.copy(geminiApiKey = v) } },
                        label = "Gemini API Key (AIza...)",
                        placeholder = "AIzaSy...",
                        testTag = "gemini_api_key_input"
                    )
                    Text("Gemini মডেল", style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash")) { model ->
                            FilterChip(
                                selected = settings.geminiModel == model,
                                onClick = { onUpdateSettings { it.copy(geminiModel = model) } },
                                label = { Text(model) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = settings.geminiModel,
                        onValueChange = { v -> onUpdateSettings { it.copy(geminiModel = v) } },
                        label = { Text("Custom Gemini Model ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("gemini_model_input")
                    )
                }

                AiProvider.GEMINI_LIVE -> {
                    Surface(
                        color = tokens.cardSurface,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, tokens.cardBorder, RoundedCornerShape(14.dp))
                    ) {
                        Text(
                            text = "এটি Firebase AI Logic ব্যবহার করে (কোনো কী লাগে না)। GitHub থেকে বানানো APK-তে App Check কাজ না করলে নিচের অপশনাল Gemini API Key ব্যবহার করে অটো-ফলব্যাক হবে।",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    ApiKeyTextField(
                        value = settings.geminiApiKey,
                        onValueChange = { v -> onUpdateSettings { it.copy(geminiApiKey = v) } },
                        label = "Fallback Gemini API Key (Optional)",
                        placeholder = "AIzaSy...",
                        testTag = "gemini_fallback_key_input"
                    )
                }

                AiProvider.OPENROUTER -> {
                    ApiKeyTextField(
                        value = settings.openRouterKey,
                        onValueChange = { v -> onUpdateSettings { it.copy(openRouterKey = v) } },
                        label = "OpenRouter API Key (sk-or-...)",
                        placeholder = "sk-or-v1-...",
                        testTag = "openrouter_api_key_input"
                    )
                    OutlinedTextField(
                        value = settings.openRouterModel,
                        onValueChange = { v -> onUpdateSettings { it.copy(openRouterModel = v) } },
                        label = { Text("OpenRouter Model ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("openrouter_model_input")
                    )
                }

                AiProvider.CLAUDE_DIRECT -> {
                    ApiKeyTextField(
                        value = settings.claudeApiKey,
                        onValueChange = { v -> onUpdateSettings { it.copy(claudeApiKey = v) } },
                        label = "Anthropic Claude API Key (sk-ant-...)",
                        placeholder = "sk-ant-api03-...",
                        testTag = "claude_api_key_input"
                    )
                    Text("Claude মডেল", style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(
                            listOf(
                                "claude-sonnet-4-20250514",
                                "claude-3-5-sonnet-20241022",
                                "claude-3-5-haiku-20241022"
                            )
                        ) { model ->
                            FilterChip(
                                selected = settings.claudeModel == model,
                                onClick = { onUpdateSettings { it.copy(claudeModel = model) } },
                                label = { Text(model.removePrefix("claude-")) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = settings.claudeModel,
                        onValueChange = { v -> onUpdateSettings { it.copy(claudeModel = v) } },
                        label = { Text("Custom Claude Model ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("claude_model_input")
                    )
                }

                AiProvider.CLAUDE_PROXY -> {
                    OutlinedTextField(
                        value = settings.serverUrl,
                        onValueChange = { v -> onUpdateSettings { it.copy(serverUrl = v) } },
                        label = { Text("Python FastAPI Server URL") },
                        placeholder = { Text("http://192.168.0.105:8000") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("server_url_input")
                    )
                    ApiKeyTextField(
                        value = settings.claudeApiKey,
                        onValueChange = { v -> onUpdateSettings { it.copy(claudeApiKey = v) } },
                        label = "Optional Anthropic API Key (forwards to proxy)",
                        placeholder = "sk-ant-...",
                        testTag = "claude_proxy_key_input"
                    )
                    OutlinedTextField(
                        value = settings.claudeModel,
                        onValueChange = { v: String -> onUpdateSettings { it.copy(claudeModel = v) } },
                        label = { Text("Claude Model ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // API Connection Test button + status readout
            OutlinedButton(
                onClick = onTestApi,
                enabled = !isTestingApi,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("test_api_button")
            ) {
                if (isTestingApi) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.CheckCircle, contentDescription = "Test API Connection", modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isTestingApi) "টেস্ট করা হচ্ছে..." else "API কানেকশন টেস্ট করো")
            }

            if (!apiTestStatus.isNullOrBlank()) {
                val isOk = apiTestStatus.startsWith("OK:")
                Surface(
                    color = tokens.cardSurface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (isOk) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                            RoundedCornerShape(12.dp)
                        )
                ) {
                    Text(
                        text = apiTestStatus,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isOk) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Text(
                text = "নিরাপত্তা নোট: API কীগুলো শুধু তোমার ফোনের লোকাল স্টোরেজে সেভ থাকে, APK-এর মধ্যে হার্ডকোড করা নেই।",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary
            )

            // Voice Engine & ElevenLabs
            Text("ভয়েস ইঞ্জিন", style = MaterialTheme.typography.titleMedium, color = tokens.textSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VoiceEngine.entries.forEach { engine ->
                    FilterChip(
                        selected = settings.voiceEngine == engine,
                        onClick = { onUpdateSettings { it.copy(voiceEngine = engine) } },
                        label = { Text(engine.label) }
                    )
                }
            }

            if (settings.voiceEngine == VoiceEngine.ELEVENLABS) {
                ApiKeyTextField(
                    value = settings.elevenLabsKey,
                    onValueChange = { v -> onUpdateSettings { it.copy(elevenLabsKey = v) } },
                    label = "ElevenLabs xi-api-key",
                    placeholder = "sk_...",
                    testTag = "elevenlabs_api_key_input"
                )
                OutlinedTextField(
                    value = settings.elevenLabsVoiceId,
                    onValueChange = { v -> onUpdateSettings { it.copy(elevenLabsVoiceId = v) } },
                    label = { Text("Voice ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("eleven_multilingual_v2", "eleven_flash_v2_5").forEach { model ->
                        FilterChip(
                            selected = settings.elevenLabsModel == model,
                            onClick = { onUpdateSettings { it.copy(elevenLabsModel = model) } },
                            label = { Text(if (model.contains("flash")) "Flash v2.5" else "Multilingual v2") }
                        )
                    }
                }
                Text("Stability: ${"%.2f".format(settings.stability)}", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = settings.stability,
                    onValueChange = { v -> onUpdateSettings { it.copy(stability = v) } },
                    valueRange = 0.10f..0.95f
                )
                Text("Emotion Style: ${"%.2f".format(settings.styleExaggeration)}", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = settings.styleExaggeration,
                    onValueChange = { v -> onUpdateSettings { it.copy(styleExaggeration = v) } },
                    valueRange = 0.00f..1.00f
                )
            }

            // Speaking Rate & Silence Detection
            Text("Speaking Rate: ${"%.2f".format(settings.speechRate)}", style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = settings.speechRate,
                onValueChange = { v -> onUpdateSettings { it.copy(speechRate = v) } },
                valueRange = 0.70f..1.40f
            )
            Text("Pitch: ${"%.2f".format(settings.speechPitch)}", style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = settings.speechPitch,
                onValueChange = { v -> onUpdateSettings { it.copy(speechPitch = v) } },
                valueRange = 0.70f..1.50f
            )

            Text("নীরবতা শনাক্তকরণ (Silence Auto-Send)", style = MaterialTheme.typography.titleMedium, color = tokens.textSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1100L to "Fast 1.1s", 1500L to "Normal 1.5s", 2200L to "Slow 2.2s").forEach { (ms, label) ->
                    FilterChip(
                        selected = settings.silenceThresholdMs == ms,
                        onClick = { onUpdateSettings { it.copy(silenceThresholdMs = ms) } },
                        label = { Text(label) }
                    )
                }
            }

            // Language selector
            Text("ভাষা", style = MaterialTheme.typography.titleMedium, color = tokens.textSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("bn-BD" to "বাংলা", "en-US" to "English", "bn-IN" to "বাংলিশ").forEach { (code, label) ->
                    FilterChip(
                        selected = settings.languageCode == code,
                        onClick = { onUpdateSettings { it.copy(languageCode = code) } },
                        label = { Text(label) }
                    )
                }
            }

            // Proactive Check-in toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, tokens.cardBorder, RoundedCornerShape(16.dp))
                    .clickable { onUpdateSettings { it.copy(proactiveCheckIns = !it.proactiveCheckIns) } }
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("প্রোঅ্যাক্টিভ চেক-ইন", style = MaterialTheme.typography.titleMedium)
                    Text("স্ব-উদ্যোগে খোঁজ নেওয়া ও মনে করিয়ে দেওয়া", style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
                }
                Switch(
                    checked = settings.proactiveCheckIns,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(proactiveCheckIns = v) } }
                )
            }

            Button(
                onClick = onTestVoice,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("test_voice_button")
            ) {
                Icon(Icons.Filled.VolumeUp, contentDescription = "Test Voice")
                Spacer(modifier = Modifier.width(8.dp))
                Text("টেস্ট ভয়েস চালাও")
            }
        }
    }
}

@Composable
private fun ApiKeyTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    testTag: String
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.trim()) },
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (visible) "Hide API Key" else "Show API Key"
                )
            }
        },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}
