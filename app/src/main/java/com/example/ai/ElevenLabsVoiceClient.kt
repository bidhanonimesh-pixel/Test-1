package com.example.ai

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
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
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "ElevenLabsVoice"

/**
 * Handles ElevenLabs streaming TTS with safe async MediaPlayer lifecycle,
 * generation-based cancellation for instant barge-in priority, and an in-process
 * Android TextToSpeech fallback when LiveVoiceForegroundService is stopped.
 */
class ElevenLabsVoiceClient(private val context: Context) : TextToSpeech.OnInitListener {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val playbackGeneration = AtomicLong(0L)

    @Volatile
    private var mediaPlayer: MediaPlayer? = null

    @Volatile
    private var currentLocalUtteranceId: String? = null

    private var localTts: TextToSpeech? = null
    @Volatile
    private var localTtsReady = false

    init {
        try {
            localTts = TextToSpeech(context.applicationContext, this)
        } catch (e: Exception) {
            Log.w(TAG, "Local TTS unavailable", e)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            localTtsReady = true
            localTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    if (utteranceId == currentLocalUtteranceId) {
                        VoiceStateBus.update { it.copy(state = LiveVoiceState.SPEAKING, amplitude = 0.8f) }
                    }
                }

                override fun onDone(utteranceId: String?) {
                    if (utteranceId == currentLocalUtteranceId) {
                        currentLocalUtteranceId = null
                        finishSpeaking(VoiceStateBus.telemetry.value.isMasterSwitchOn)
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId == currentLocalUtteranceId) {
                        currentLocalUtteranceId = null
                        finishSpeaking(VoiceStateBus.telemetry.value.isMasterSwitchOn)
                    }
                }
            })
        }
    }

    fun speakLocalFallback(text: String, settings: OmniSettings, resumeAfter: Boolean) {
        val clean = text.replace(Regex("[*#`_]"), "").trim()
        if (clean.isBlank()) return
        // If ForegroundService is active, delegate to it so it controls echo tracking & full-duplex barge-in.
        if (VoiceStateBus.telemetry.value.isMasterSwitchOn) {
            VoiceStateBus.emit(VoiceEvent.SpeakRequest(clean, resumeAfter))
            return
        }
        try {
            if (!localTtsReady) {
                VoiceStateBus.appendLog("TTS initializing...")
                return
            }
            val locale = if (settings.languageCode.startsWith("en")) Locale.US else Locale("bn", "BD")
            val res = localTts?.setLanguage(locale)
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                localTts?.setLanguage(Locale("bn", "IN"))
            }
            localTts?.setSpeechRate(settings.speechRate.coerceIn(0.7f, 1.4f))
            localTts?.setPitch(settings.speechPitch.coerceIn(0.7f, 1.5f))
            val uid = UUID.randomUUID().toString()
            currentLocalUtteranceId = uid
            VoiceStateBus.markSpeechStarted(clean)
            localTts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, uid)
        } catch (e: Exception) {
            Log.e(TAG, "Local TTS error", e)
            currentLocalUtteranceId = null
            finishSpeaking(false)
        }
    }

    suspend fun speakWithFallback(
        text: String,
        settings: OmniSettings,
        resumeListeningAfter: Boolean = true
    ): Pair<Boolean, String?> {
        val clean = text.replace(Regex("[*#`_]"), "").trim()
        if (clean.isBlank()) return false to null

        val myGen = playbackGeneration.incrementAndGet()

        val apiKey = settings.elevenLabsKey.trim()
        if (apiKey.isBlank()) {
            VoiceStateBus.appendLog("ElevenLabs key empty -> Android TTS fallback")
            if (playbackGeneration.get() == myGen) {
                speakLocalFallback(clean, settings, resumeListeningAfter)
            }
            return false to "ElevenLabs API key নেই — Android TTS ব্যবহার করা হলো।"
        }

        val (audioFile, fetchError) = withContext(Dispatchers.IO) {
            fetchMp3(clean, apiKey, settings)
        }

        // If user interrupted while MP3 was downloading, discard immediately.
        if (playbackGeneration.get() != myGen) {
            audioFile?.delete()
            return false to null
        }

        if (audioFile == null) {
            VoiceStateBus.appendLog("ElevenLabs fallback: $fetchError")
            speakLocalFallback(clean, settings, resumeListeningAfter)
            return false to (fetchError ?: "ElevenLabs error")
        }

        return withContext(Dispatchers.Main) {
            if (playbackGeneration.get() != myGen) {
                audioFile.delete()
                return@withContext false to null
            }
            try {
                releaseCurrentMediaPlayerOnly()
                VoiceStateBus.markSpeechStarted(clean)
                val mp = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    setDataSource(audioFile.absolutePath)
                    setOnPreparedListener { player ->
                        if (playbackGeneration.get() != myGen) {
                            releasePlayer(player, audioFile)
                            return@setOnPreparedListener
                        }
                        try {
                            player.start()
                        } catch (e: Exception) {
                            Log.e(TAG, "MediaPlayer start failed", e)
                            releasePlayer(player, audioFile)
                            if (playbackGeneration.get() == myGen) {
                                finishSpeaking(resumeListeningAfter)
                            }
                        }
                    }
                    setOnCompletionListener { player ->
                        releasePlayer(player, audioFile)
                        if (playbackGeneration.get() == myGen) {
                            finishSpeaking(resumeListeningAfter)
                        }
                    }
                    setOnErrorListener { player, _, _ ->
                        releasePlayer(player, audioFile)
                        if (playbackGeneration.get() == myGen) {
                            finishSpeaking(resumeListeningAfter)
                        }
                        true
                    }
                    prepareAsync()
                }
                mediaPlayer = mp
                true to null
            } catch (e: Exception) {
                Log.e(TAG, "Playback error", e)
                audioFile.delete()
                if (playbackGeneration.get() == myGen) {
                    speakLocalFallback(clean, settings, resumeListeningAfter)
                }
                false to (e.localizedMessage ?: "Audio playback error")
            }
        }
    }

    private fun fetchMp3(text: String, apiKey: String, settings: OmniSettings): Pair<File?, String?> {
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
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    Log.w(TAG, "ElevenLabs HTTP ${resp.code}: $body")
                    return null to "ElevenLabs HTTP ${resp.code}"
                }
                val bytes = resp.body?.bytes() ?: return null to "Empty audio bytes"
                val out = File(context.cacheDir, "omni_tts_${System.currentTimeMillis()}.mp3")
                out.writeBytes(bytes)
                out to null
            }
        } catch (e: Exception) {
            Log.e(TAG, "ElevenLabs fetch failed", e)
            null to (e.localizedMessage ?: "ElevenLabs network error")
        }
    }

    private fun releaseCurrentMediaPlayerOnly() {
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            try {
                if (mp.isPlaying) mp.stop()
                mp.reset()
                mp.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun releasePlayer(player: MediaPlayer, file: File?) {
        try {
            player.reset()
            player.release()
        } catch (_: Exception) {
        }
        if (mediaPlayer === player) mediaPlayer = null
        file?.delete()
    }

    private fun finishSpeaking(resume: Boolean) {
        VoiceStateBus.markSpeechStopped()
        val current = VoiceStateBus.telemetry.value
        if (current.isMasterSwitchOn && resume) {
            VoiceStateBus.emit(VoiceEvent.SpeechCompleted(resume = true))
        } else {
            VoiceStateBus.update {
                it.copy(
                    state = if (it.isMasterSwitchOn) LiveVoiceState.LISTENING else LiveVoiceState.OFF,
                    amplitude = 0.08f
                )
            }
        }
    }

    /** Stops speaker audio immediately without interrupting the always-open microphone. */
    fun stopPlayback() {
        playbackGeneration.incrementAndGet()
        currentLocalUtteranceId = null
        releaseCurrentMediaPlayerOnly()
        try {
            localTts?.stop()
        } catch (_: Exception) {
        }
        VoiceStateBus.markSpeechStopped()
    }

    fun shutdown() {
        stopPlayback()
        try {
            localTts?.shutdown()
        } catch (_: Exception) {
        }
        localTts = null
    }
}
