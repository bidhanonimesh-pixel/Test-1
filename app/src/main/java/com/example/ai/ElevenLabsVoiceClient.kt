package com.example.ai

import android.content.Context
import android.media.MediaPlayer
import android.util.Log
import com.example.data.OmniSettings
import com.example.service.LiveVoiceState
import com.example.service.VoiceEvent
import com.example.service.VoiceStateBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

private const val TAG = "ElevenLabsVoice"

class ElevenLabsVoiceClient(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var mediaPlayer: MediaPlayer? = null

    suspend fun speakWithFallback(
        text: String,
        settings: OmniSettings,
        resumeListeningAfter: Boolean = true
    ): Boolean {
        val clean = text.replace(Regex("[*#`_]"), "").trim()
        if (clean.isBlank()) return false

        val apiKey = settings.elevenLabsKey.trim()
        if (apiKey.isBlank()) {
            VoiceStateBus.appendLog("ElevenLabs key empty -> Android TTS fallback")
            VoiceStateBus.emit(VoiceEvent.SpeakRequest(clean, resumeListeningAfter))
            return false
        }

        val audioFile = withContext(Dispatchers.IO) {
            fetchMp3(clean, apiKey, settings)
        }
        if (audioFile == null) {
            VoiceStateBus.appendLog("ElevenLabs unavailable -> Android TTS fallback")
            VoiceStateBus.emit(VoiceEvent.SpeakRequest(clean, resumeListeningAfter))
            return false
        }

        return withContext(Dispatchers.Main) {
            try {
                stopPlayback()
                VoiceStateBus.update {
                    it.copy(state = LiveVoiceState.SPEAKING, lastAiReply = clean, amplitude = 0.85f)
                }
                mediaPlayer = MediaPlayer().apply {
                    setDataSource(audioFile.absolutePath)
                    setOnCompletionListener {
                        audioFile.delete()
                        finishSpeaking(resumeListeningAfter)
                    }
                    setOnErrorListener { _, _, _ ->
                        audioFile.delete()
                        finishSpeaking(resumeListeningAfter)
                        true
                    }
                    prepare()
                    start()
                }
                true
            } catch (e: Exception) {
                Log.e(TAG, "Playback error", e)
                audioFile.delete()
                VoiceStateBus.emit(VoiceEvent.SpeakRequest(clean, resumeListeningAfter))
                false
            }
        }
    }

    private fun fetchMp3(text: String, apiKey: String, settings: OmniSettings): File? {
        return try {
            val voiceId = settings.elevenLabsVoiceId.trim().ifBlank { "21m00Tcm4TlvDq8ikWAM" }
            val payload = JSONObject().apply {
                put("text", text)
                put("model_id", settings.elevenLabsModel.ifBlank { "eleven_multilingual_v2" })
                put("voice_settings", JSONObject().apply {
                    put("stability", settings.stability.toDouble())
                    put("similarity_boost", settings.similarityBoost.toDouble())
                    put("style", settings.styleExaggeration.toDouble())
                    put("use_speaker_boost", true)
                })
            }
            val request = Request.Builder()
                .url("https://api.elevenlabs.io/v1/text-to-speech/$voiceId")
                .addHeader("xi-api-key", apiKey)
                .addHeader("Accept", "audio/mpeg")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "ElevenLabs HTTP ${resp.code}")
                    return null
                }
                val bytes = resp.body?.bytes() ?: return null
                val out = File(context.cacheDir, "omni_tts_${System.currentTimeMillis()}.mp3")
                out.writeBytes(bytes)
                out
            }
        } catch (e: Exception) {
            Log.e(TAG, "ElevenLabs fetch failed", e)
            null
        }
    }

    private fun finishSpeaking(resume: Boolean) {
        val current = VoiceStateBus.telemetry.value
        if (current.isMasterSwitchOn && resume) {
            VoiceStateBus.update {
                it.copy(state = LiveVoiceState.RESUME, turnCount = it.turnCount + 1, amplitude = 0.14f)
            }
            VoiceStateBus.emit(VoiceEvent.StopSpeakingBargeIn)
        } else {
            VoiceStateBus.update { it.copy(state = LiveVoiceState.OFF, amplitude = 0.06f) }
        }
    }

    fun stopPlayback() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }
}
