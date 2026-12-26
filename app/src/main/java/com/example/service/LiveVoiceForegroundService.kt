package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

/**
 * Infinite hands-free voice foreground service implementing the 5-state machine:
 * OFF -> LISTENING -> THINKING -> SPEAKING -> RESUME (auto loops back to LISTENING).
 */
class LiveVoiceForegroundService : Service(), TextToSpeech.OnInitListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var timerJob: Job? = null
    private var silenceJob: Job? = null
    private var latestPartial = ""
    private var shouldResumeAfterSpeech = true
    private var isRestarting = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        try {
            tts = TextToSpeech(this, this)
        } catch (e: Exception) {
            VoiceStateBus.appendLog("TTS init unavailable: ${e.message}")
        }
        observeVoiceEvents()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    VoiceStateBus.update { it.copy(state = LiveVoiceState.SPEAKING, amplitude = 0.85f) }
                }

                override fun onDone(utteranceId: String?) {
                    scope.launch {
                        handleSpeechFinished()
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    scope.launch {
                        handleSpeechFinished()
                    }
                }
            })
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopMasterVoice()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MUTE -> {
                val muted = !VoiceStateBus.telemetry.value.isMuted
                VoiceStateBus.update { it.copy(isMuted = muted) }
                updateNotification()
                if (muted) stopRecognizerOnly() else scheduleRestartListening(200L)
                return START_STICKY
            }
            ACTION_START, null -> {
                if (startForegroundSafe()) {
                    startMasterVoice()
                } else {
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
        }
        return START_STICKY
    }

    private fun observeVoiceEvents() {
        scope.launch {
            VoiceStateBus.events.collect { event ->
                when (event) {
                    is VoiceEvent.SpeakRequest -> {
                        shouldResumeAfterSpeech = event.onCompleteResume
                        speakWithNativeTts(event.text)
                    }
                    is VoiceEvent.StopSpeakingBargeIn -> {
                        tts?.stop()
                        if (VoiceStateBus.telemetry.value.isMasterSwitchOn) {
                            VoiceStateBus.update { it.copy(state = LiveVoiceState.LISTENING) }
                            scheduleRestartListening(120L)
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun startForegroundSafe(): Boolean {
        val notification = buildNotification()
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val hasMic = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasMic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    VoiceStateBus.appendLog("Mic permission required before foreground voice start")
                    return false
                }
                val type = if (hasMic) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
                startForeground(NOTIFICATION_ID, notification, type)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, 0)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (e: Exception) {
            VoiceStateBus.appendLog("Foreground start failed: ${e.message}")
            false
        }
    }

    private fun startMasterVoice() {
        acquireWakeLock()
        VoiceStateBus.update {
            it.copy(
                isMasterSwitchOn = true,
                isMuted = false,
                state = LiveVoiceState.LISTENING,
                sessionSeconds = 0L
            )
        }
        startSessionTimer()
        updateNotification()
        scheduleRestartListening(150L)
        VoiceStateBus.appendLog("Live Hands-Free Voice ON (WakeLock active)")
    }

    private fun stopMasterVoice() {
        silenceJob?.cancel()
        timerJob?.cancel()
        stopRecognizerOnly()
        tts?.stop()
        releaseWakeLock()
        VoiceStateBus.update {
            it.copy(
                isMasterSwitchOn = false,
                state = LiveVoiceState.OFF,
                partialTranscript = "",
                amplitude = 0.06f
            )
        }
        VoiceStateBus.appendLog("Live Voice OFF")
    }

    private fun startSessionTimer() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive && VoiceStateBus.telemetry.value.isMasterSwitchOn) {
                delay(1000L)
                VoiceStateBus.update { it.copy(sessionSeconds = it.sessionSeconds + 1L) }
            }
        }
    }

    private fun scheduleRestartListening(delayMs: Long) {
        if (isRestarting || !VoiceStateBus.telemetry.value.isMasterSwitchOn || VoiceStateBus.telemetry.value.isMuted) {
            return
        }
        isRestarting = true
        scope.launch {
            delay(delayMs)
            isRestarting = false
            startListening()
        }
    }

    private fun startListening() {
        if (!VoiceStateBus.telemetry.value.isMasterSwitchOn || VoiceStateBus.telemetry.value.isMuted) return
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            VoiceStateBus.appendLog("Mic permission required for hands-free voice")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            VoiceStateBus.appendLog("SpeechRecognizer unavailable on this device")
            return
        }

        try {
            stopRecognizerOnly()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(createRecognitionListener())
            }
            val lang = VoiceStateBus.telemetry.value.languageCode.ifBlank { "bn-BD" }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            VoiceStateBus.update { it.copy(state = LiveVoiceState.LISTENING, partialTranscript = "") }
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            VoiceStateBus.appendLog("Watchdog restart after error: ${e.message}")
            scheduleRestartListening(450L)
        }
    }

    private fun createRecognitionListener() = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            latestPartial = ""
        }

        override fun onBeginningOfSpeech() {
            VoiceStateBus.update { it.copy(amplitude = 0.55f) }
        }

        override fun onRmsChanged(rmsdB: Float) {
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.08f, 1.0f)
            if (VoiceStateBus.telemetry.value.state == LiveVoiceState.LISTENING) {
                VoiceStateBus.update { it.copy(amplitude = normalized) }
            }
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() {
            if (latestPartial.isNotBlank()) {
                finalizeUtterance(latestPartial)
            }
        }

        override fun onError(error: Int) {
            silenceJob?.cancel()
            // Anti-stop watchdog: auto-restart on timeout / no-match / transient errors
            if (VoiceStateBus.telemetry.value.isMasterSwitchOn &&
                VoiceStateBus.telemetry.value.state == LiveVoiceState.LISTENING
            ) {
                scheduleRestartListening(280L)
            }
        }

        override fun onResults(results: Bundle?) {
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
                .ifBlank { latestPartial }
            if (text.isNotBlank()) {
                finalizeUtterance(text)
            } else {
                scheduleRestartListening(250L)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (partial.isNotBlank()) {
                latestPartial = partial
                VoiceStateBus.update { it.copy(partialTranscript = partial) }
                resetSilenceFinalizer()
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun resetSilenceFinalizer() {
        silenceJob?.cancel()
        val threshold = VoiceStateBus.telemetry.value.silenceThresholdMs.coerceIn(900L, 3000L)
        silenceJob = scope.launch {
            delay(threshold)
            if (latestPartial.isNotBlank() && VoiceStateBus.telemetry.value.state == LiveVoiceState.LISTENING) {
                finalizeUtterance(latestPartial)
            }
        }
    }

    private fun finalizeUtterance(rawText: String) {
        silenceJob?.cancel()
        val cleaned = rawText.trim()
        latestPartial = ""
        if (cleaned.isEmpty()) {
            scheduleRestartListening(250L)
            return
        }
        stopRecognizerOnly()
        VoiceStateBus.update {
            it.copy(
                state = LiveVoiceState.THINKING,
                partialTranscript = "",
                lastHeardText = cleaned,
                amplitude = 0.25f
            )
        }
        VoiceStateBus.emit(VoiceEvent.FinalUtterance(cleaned, fromVoice = true))
    }

    private fun speakWithNativeTts(text: String) {
        val clean = text.replace(Regex("[*#`_]"), "").trim()
        if (!ttsReady || clean.isBlank()) {
            scope.launch { handleSpeechFinished() }
            return
        }
        try {
            val langTag = VoiceStateBus.telemetry.value.languageCode
            val locale = when {
                langTag.startsWith("en") -> Locale.US
                else -> Locale("bn", "BD")
            }
            val langResult = tts?.setLanguage(locale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale("bn", "IN"))
            }
            tts?.setSpeechRate(VoiceStateBus.telemetry.value.ttsRate.coerceIn(0.7f, 1.4f))
            tts?.setPitch(VoiceStateBus.telemetry.value.ttsPitch.coerceIn(0.7f, 1.5f))
            VoiceStateBus.update {
                it.copy(
                    state = LiveVoiceState.SPEAKING,
                    lastAiReply = clean,
                    amplitude = 0.78f
                )
            }
            val utteranceId = UUID.randomUUID().toString()
            tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        } catch (e: Exception) {
            VoiceStateBus.appendLog("TTS speak error: ${e.message}")
            scope.launch { handleSpeechFinished() }
        }
    }

    private fun handleSpeechFinished() {
        val current = VoiceStateBus.telemetry.value
        if (!current.isMasterSwitchOn || !shouldResumeAfterSpeech) {
            VoiceStateBus.update { it.copy(state = LiveVoiceState.OFF, amplitude = 0.06f) }
            return
        }
        VoiceStateBus.update {
            it.copy(
                state = LiveVoiceState.RESUME,
                turnCount = it.turnCount + 1,
                amplitude = 0.14f
            )
        }
        scheduleRestartListening(200L)
    }

    private fun stopRecognizerOnly() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock?.isHeld == true) return
            val pm = getSystemService(POWER_SERVICE) as? PowerManager ?: return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "OmniPersona::LiveVoiceWakeLock")
                .apply { acquire(60 * 60 * 1000L) }
        } catch (e: Exception) {
            VoiceStateBus.appendLog("WakeLock warning: ${e.message}")
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.voice_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.voice_channel_description)
                }
                val nm = getSystemService(NotificationManager::class.java)
                nm?.createNotificationChannel(channel)
            } catch (_: Exception) {
            }
        }
    }

    private fun updateNotification() {
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.notify(NOTIFICATION_ID, buildNotification())
        } catch (_: Exception) {
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, LiveVoiceForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val muteIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, LiveVoiceForegroundService::class.java).apply { action = ACTION_TOGGLE_MUTE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val isMuted = VoiceStateBus.telemetry.value.isMuted
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_omni)
            .setContentTitle(getString(R.string.voice_notification_title))
            .setContentText(if (isMuted) "Muted. Tap Resume to continue." else getString(R.string.voice_notification_text))
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, if (isMuted) getString(R.string.voice_action_resume) else getString(R.string.voice_action_mute), muteIntent)
            .addAction(0, getString(R.string.voice_action_stop), stopIntent)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopMasterVoice()
        tts?.shutdown()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "omni_live_voice_channel"
        const val NOTIFICATION_ID = 7001
        const val ACTION_START = "com.example.action.VOICE_START"
        const val ACTION_STOP = "com.example.action.VOICE_STOP"
        const val ACTION_TOGGLE_MUTE = "com.example.action.VOICE_MUTE"
    }
}
