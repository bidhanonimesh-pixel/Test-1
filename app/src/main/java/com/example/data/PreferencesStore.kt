package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.omniDataStore by preferencesDataStore(name = "omnipersona_prefs")

class PreferencesStore(private val context: Context) {

    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val PERSONA = stringPreferencesKey("persona")
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val PROVIDER = stringPreferencesKey("provider")
        val VOICE_ENGINE = stringPreferencesKey("voice_engine")
        val OPENROUTER_KEY = stringPreferencesKey("openrouter_key")
        val OPENROUTER_MODEL = stringPreferencesKey("openrouter_model")
        val ELEVENLABS_KEY = stringPreferencesKey("elevenlabs_key")
        val ELEVENLABS_VOICE_ID = stringPreferencesKey("elevenlabs_voice_id")
        val ELEVENLABS_MODEL = stringPreferencesKey("elevenlabs_model")
        val STABILITY = floatPreferencesKey("stability")
        val SIMILARITY = floatPreferencesKey("similarity")
        val STYLE = floatPreferencesKey("style")
        val RATE = floatPreferencesKey("speech_rate")
        val PITCH = floatPreferencesKey("speech_pitch")
        val SILENCE_MS = longPreferencesKey("silence_ms")
        val LANGUAGE = stringPreferencesKey("language_code")
        val SERVER_URL = stringPreferencesKey("server_url")
        val PROACTIVE = booleanPreferencesKey("proactive_check_ins")
        val AVATAR_URI = stringPreferencesKey("custom_avatar_uri")
        val CORNER_RADIUS = intPreferencesKey("corner_radius_dp")
        val CUSTOM_ACCENT = stringPreferencesKey("custom_accent_hex")
        val VERSION = stringPreferencesKey("current_version")
        val MOUNTED_WIDGETS = stringPreferencesKey("mounted_widgets_json")
    }

    val settings: Flow<OmniSettings> = context.omniDataStore.data.map { p ->
        OmniSettings(
            userName = p[Keys.USER_NAME] ?: "বন্ধু",
            persona = PersonaId.fromKey(p[Keys.PERSONA] ?: PersonaId.GIRLFRIEND.key),
            themePreset = ThemePreset.fromKey(p[Keys.THEME_PRESET] ?: ThemePreset.AURORA_NEON.key),
            provider = AiProvider.fromKey(p[Keys.PROVIDER] ?: AiProvider.GEMINI_LIVE.key),
            voiceEngine = VoiceEngine.fromKey(p[Keys.VOICE_ENGINE] ?: VoiceEngine.ANDROID_TTS.key),
            openRouterKey = p[Keys.OPENROUTER_KEY] ?: "",
            openRouterModel = p[Keys.OPENROUTER_MODEL] ?: "openai/gpt-4o-mini",
            elevenLabsKey = p[Keys.ELEVENLABS_KEY] ?: "",
            elevenLabsVoiceId = p[Keys.ELEVENLABS_VOICE_ID] ?: "21m00Tcm4TlvDq8ikWAM",
            elevenLabsModel = p[Keys.ELEVENLABS_MODEL] ?: "eleven_multilingual_v2",
            stability = p[Keys.STABILITY] ?: 0.42f,
            similarityBoost = p[Keys.SIMILARITY] ?: 0.80f,
            styleExaggeration = p[Keys.STYLE] ?: 0.65f,
            speechRate = p[Keys.RATE] ?: 1.0f,
            speechPitch = p[Keys.PITCH] ?: 1.04f,
            silenceThresholdMs = p[Keys.SILENCE_MS] ?: 1500L,
            languageCode = p[Keys.LANGUAGE] ?: "bn-BD",
            serverUrl = p[Keys.SERVER_URL] ?: "http://10.0.2.2:8000",
            proactiveCheckIns = p[Keys.PROACTIVE] ?: true,
            customAvatarUri = p[Keys.AVATAR_URI] ?: "",
            cornerRadiusDp = p[Keys.CORNER_RADIUS] ?: 22,
            customAccentHex = p[Keys.CUSTOM_ACCENT] ?: "",
            currentVersion = p[Keys.VERSION] ?: "v2.0.0",
            mountedWidgetsJson = p[Keys.MOUNTED_WIDGETS] ?: "[]"
        )
    }

    suspend fun update(transform: (OmniSettings) -> OmniSettings) {
        context.omniDataStore.edit { p ->
            val current = OmniSettings(
                userName = p[Keys.USER_NAME] ?: "বন্ধু",
                persona = PersonaId.fromKey(p[Keys.PERSONA] ?: PersonaId.GIRLFRIEND.key),
                themePreset = ThemePreset.fromKey(p[Keys.THEME_PRESET] ?: ThemePreset.AURORA_NEON.key),
                provider = AiProvider.fromKey(p[Keys.PROVIDER] ?: AiProvider.GEMINI_LIVE.key),
                voiceEngine = VoiceEngine.fromKey(p[Keys.VOICE_ENGINE] ?: VoiceEngine.ANDROID_TTS.key),
                openRouterKey = p[Keys.OPENROUTER_KEY] ?: "",
                openRouterModel = p[Keys.OPENROUTER_MODEL] ?: "openai/gpt-4o-mini",
                elevenLabsKey = p[Keys.ELEVENLABS_KEY] ?: "",
                elevenLabsVoiceId = p[Keys.ELEVENLABS_VOICE_ID] ?: "21m00Tcm4TlvDq8ikWAM",
                elevenLabsModel = p[Keys.ELEVENLABS_MODEL] ?: "eleven_multilingual_v2",
                stability = p[Keys.STABILITY] ?: 0.42f,
                similarityBoost = p[Keys.SIMILARITY] ?: 0.80f,
                styleExaggeration = p[Keys.STYLE] ?: 0.65f,
                speechRate = p[Keys.RATE] ?: 1.0f,
                speechPitch = p[Keys.PITCH] ?: 1.04f,
                silenceThresholdMs = p[Keys.SILENCE_MS] ?: 1500L,
                languageCode = p[Keys.LANGUAGE] ?: "bn-BD",
                serverUrl = p[Keys.SERVER_URL] ?: "http://10.0.2.2:8000",
                proactiveCheckIns = p[Keys.PROACTIVE] ?: true,
                customAvatarUri = p[Keys.AVATAR_URI] ?: "",
                cornerRadiusDp = p[Keys.CORNER_RADIUS] ?: 22,
                customAccentHex = p[Keys.CUSTOM_ACCENT] ?: "",
                currentVersion = p[Keys.VERSION] ?: "v2.0.0",
                mountedWidgetsJson = p[Keys.MOUNTED_WIDGETS] ?: "[]"
            )
            val next = transform(current)
            p[Keys.USER_NAME] = next.userName
            p[Keys.PERSONA] = next.persona.key
            p[Keys.THEME_PRESET] = next.themePreset.key
            p[Keys.PROVIDER] = next.provider.key
            p[Keys.VOICE_ENGINE] = next.voiceEngine.key
            p[Keys.OPENROUTER_KEY] = next.openRouterKey
            p[Keys.OPENROUTER_MODEL] = next.openRouterModel
            p[Keys.ELEVENLABS_KEY] = next.elevenLabsKey
            p[Keys.ELEVENLABS_VOICE_ID] = next.elevenLabsVoiceId
            p[Keys.ELEVENLABS_MODEL] = next.elevenLabsModel
            p[Keys.STABILITY] = next.stability
            p[Keys.SIMILARITY] = next.similarityBoost
            p[Keys.STYLE] = next.styleExaggeration
            p[Keys.RATE] = next.speechRate
            p[Keys.PITCH] = next.speechPitch
            p[Keys.SILENCE_MS] = next.silenceThresholdMs
            p[Keys.LANGUAGE] = next.languageCode
            p[Keys.SERVER_URL] = next.serverUrl
            p[Keys.PROACTIVE] = next.proactiveCheckIns
            p[Keys.AVATAR_URI] = next.customAvatarUri
            p[Keys.CORNER_RADIUS] = next.cornerRadiusDp
            p[Keys.CUSTOM_ACCENT] = next.customAccentHex
            p[Keys.VERSION] = next.currentVersion
            p[Keys.MOUNTED_WIDGETS] = next.mountedWidgetsJson
        }
    }
}
