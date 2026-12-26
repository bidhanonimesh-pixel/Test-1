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
 * Stable Full-Duplex Always-Listening Hands-Free Voice Service.
 *
 * Key stability fixes to eliminate rapid ON/OFF microphone flapping:
 *  - Reuses a SINGLE SpeechRecognizer instance across listening cycles instead of
 *    destroying and recreating it on every quiet timeout or utterance.
 *  - Enforces a minimum restart gap (950ms) and progressive backoff on empty/error cycles,
 *    preventing rapid 10ms–1s start/stop beep loops.
 *  - Never double-finalizes in onEndOfSpeech() while onResults() is pending.
 *  - Uses generous Bengali-friendly speech silence windows so speech isn't cut off mid-sentence.
 *  - Keeps instant user-priority Barge-In whenever genuine non-echo words arrive during speech.
 */
class LiveVoiceForegroundService : Service(), TextToSpeech.OnInitListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var timerJob: Job? = null
    private var silenceJob: Job? = null
    private var endOfSpeechFallbackJob: Job? = null
    private var restartJob: Job? = null

    private var latestPartial = ""
    private var shouldResumeAfterSpeech = true
    private var currentUtteranceId: String? = null
    private var currentSpokenRaw: String = ""
    private var lastSpeechEndTimeMs: Long = 0L
    private var didBargeInThisTurn = false

    // Stability state guards
    private var isListeningActive = false
    private var isRestartScheduled = false
    private var lastStartAttemptMs = 0L
    private var consecutiveIdleErrors = 0
    private var lastFinalizedText = ""
    private var lastFinalizedAtMs = 0L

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
                    if (utteranceId == currentUtteranceId) {
                        VoiceStateBus.update { it.copy(state = LiveVoiceState.SPEAKING, amplitude = 0.82f) }
                    }
                }

                override fun onDone(utteranceId: String?) {
                    if (utteranceId == currentUtteranceId) {
                        currentUtteranceId = null
                        scope.launch { handleSpeechFinished() }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId == currentUtteranceId) {
                        currentUtteranceId = null
                        scope.launch { handleSpeechFinished() }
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
                VoiceStateBus.update { it.copy(isMuted = muted, isMicAlwaysOpen = !muted && it.isMasterSwitchOn) }
                updateNotification()
                if (muted) {
                    cancelAllRecognizerJobs()
                    destroyRecognizer()
                } else {
                    consecutiveIdleErrors = 0
                    scheduleRestartListening(400L, forceRecreate = false)
                }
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
                        stopNativeTtsOnly()
                        val telemetry = VoiceStateBus.telemetry.value
                        if (telemetry.isMasterSwitchOn && !telemetry.isMuted) {
                            if (telemetry.state == LiveVoiceState.SPEAKING) {
                                VoiceStateBus.update { it.copy(state = LiveVoiceState.LISTENING) }
                            }
                            if (!isListeningActive && !isRestartScheduled) {
                                scheduleRestartListening(700L, forceRecreate = false)
                            }
                        }
                    }
                    is VoiceEvent.SpeechCompleted -> {
                        handleSpeechFinished()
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
        if (VoiceStateBus.telemetry.value.isMasterSwitchOn && isListeningActive) {
            return
        }
        acquireWakeLock()
        didBargeInThisTurn = false
        latestPartial = ""
        consecutiveIdleErrors = 0
        VoiceStateBus.update {
            it.copy(
                isMasterSwitchOn = true,
                isMicAlwaysOpen = true,
                isMuted = false,
                state = LiveVoiceState.LISTENING,
                sessionSeconds = 0L
            )
        }
        startSessionTimer()
        updateNotification()
        scheduleRestartListening(200L, forceRecreate = true)
        VoiceStateBus.appendLog("Stable Full-Duplex Voice ON")
    }

    private fun stopMasterVoice() {
        cancelAllRecognizerJobs()
        timerJob?.cancel()
        destroyRecognizer()
        stopNativeTtsOnly()
        releaseWakeLock()
        VoiceStateBus.update {
            it.copy(
                isMasterSwitchOn = false,
                isMicAlwaysOpen = false,
                state = LiveVoiceState.OFF,
                partialTranscript = "",
                currentSpokenText = "",
                amplitude = 0.06f
            )
        }
        VoiceStateBus.appendLog("Live Voice OFF")
    }

    private fun cancelAllRecognizerJobs() {
        restartJob?.cancel()
        restartJob = null
        isRestartScheduled = false
        silenceJob?.cancel()
        silenceJob = null
        endOfSpeechFallbackJob?.cancel()
        endOfSpeechFallbackJob = null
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

    private fun scheduleRestartListening(requestedDelayMs: Long, forceRecreate: Boolean) {
        val telemetry = VoiceStateBus.telemetry.value
        if (!telemetry.isMasterSwitchOn || telemetry.isMuted) {
            return
        }
        if (isListeningActive && !forceRecreate) {
            return
        }
        val elapsedSinceStart = System.currentTimeMillis() - lastStartAttemptMs
        val enforcedMinGap = if (lastStartAttemptMs == 0L) 0L else (MIN_RESTART_GAP_MS - elapsedSinceStart).coerceAtLeast(0L)
        val safeDelay = maxOf(requestedDelayMs, enforcedMinGap)

        restartJob?.cancel()
        isRestartScheduled = true
        restartJob = scope.launch {
            delay(safeDelay)
            isRestartScheduled = false
            startListening(forceRecreate)
        }
    }

    private fun ensureRecognizer(forceRecreate: Boolean): SpeechRecognizer? {
        if (forceRecreate) {
            destroyRecognizer()
        }
        if (speechRecognizer == null) {
            speechRecognizer = try {
                SpeechRecognizer.createSpeechRecognizer(this).apply {
                    setRecognitionListener(createRecognitionListener())
                }
            } catch (e: Exception) {
                VoiceStateBus.appendLog("SpeechRecognizer create error: ${e.message}")
                null
            }
        }
        return speechRecognizer
    }

    private fun startListening(forceRecreate: Boolean) {
        val telemetry = VoiceStateBus.telemetry.value
        if (!telemetry.isMasterSwitchOn || telemetry.isMuted) return

        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            VoiceStateBus.appendLog("Mic permission required for hands-free voice")
            VoiceStateBus.update { it.copy(isMicAlwaysOpen = false) }
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            VoiceStateBus.appendLog("SpeechRecognizer unavailable on this device")
            VoiceStateBus.update { it.copy(isMicAlwaysOpen = false) }
            return
        }
        if (isListeningActive && !forceRecreate) return

        val recognizer = ensureRecognizer(forceRecreate) ?: run {
            scheduleRestartListening(2000L, forceRecreate = true)
            return
        }

        try {
            val lang = telemetry.languageCode.ifBlank { "bn-BD" }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 15_000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 4_000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3_000L)
            }
            lastStartAttemptMs = System.currentTimeMillis()
            isListeningActive = true

            // Keep state steady (no flapping between OFF/RESUME/LISTENING)
            VoiceStateBus.update { current ->
                val nextState = when (current.state) {
                    LiveVoiceState.OFF, LiveVoiceState.RESUME -> LiveVoiceState.LISTENING
                    else -> current.state
                }
                current.copy(state = nextState, isMicAlwaysOpen = true)
            }
            recognizer.startListening(intent)
        } catch (e: Exception) {
            isListeningActive = false
            VoiceStateBus.appendLog("Mic restart after error: ${e.message}")
            scheduleRestartListening(1600L, forceRecreate = true)
        }
    }

    private fun createRecognitionListener() = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            isListeningActive = true
            latestPartial = ""
            didBargeInThisTurn = false
            VoiceStateBus.update { it.copy(isMicAlwaysOpen = true) }
        }

        override fun onBeginningOfSpeech() {
            consecutiveIdleErrors = 0
            if (VoiceStateBus.telemetry.value.state == LiveVoiceState.LISTENING) {
                VoiceStateBus.update { it.copy(amplitude = 0.56f) }
            }
        }

        override fun onRmsChanged(rmsdB: Float) {
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.08f, 1.0f)
            if (VoiceStateBus.telemetry.value.state == LiveVoiceState.LISTENING) {
                VoiceStateBus.update { it.copy(amplitude = normalized) }
            }
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            // Do NOT destroy/restart or finalize prematurely! Wait for onResults().
            // Only fall back to latestPartial if onResults() never arrives within 1800ms.
            endOfSpeechFallbackJob?.cancel()
            val candidate = latestPartial.trim()
            if (candidate.isNotBlank()) {
                endOfSpeechFallbackJob = scope.launch {
                    delay(1800L)
                    if (latestPartial.isNotBlank() && !isLikelySelfEcho(latestPartial)) {
                        isListeningActive = false
                        finalizeUtterance(latestPartial)
                        scheduleRestartListening(900L, forceRecreate = false)
                    }
                }
            }
        }

        override fun onError(error: Int) {
            isListeningActive = false
            silenceJob?.cancel()
            endOfSpeechFallbackJob?.cancel()

            val telemetry = VoiceStateBus.telemetry.value
            if (!telemetry.isMasterSwitchOn || telemetry.isMuted) return

            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                VoiceStateBus.appendLog("Mic permission revoked")
                VoiceStateBus.update { it.copy(isMicAlwaysOpen = false) }
                return
            }

            // If we already captured a valid partial phrase before timeout/no-match, use it!
            if ((error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) &&
                latestPartial.isNotBlank() && !isLikelySelfEcho(latestPartial)
            ) {
                val captured = latestPartial
                finalizeUtterance(captured)
                scheduleRestartListening(850L, forceRecreate = false)
                return
            }

            val needRecreate = error == SpeechRecognizer.ERROR_CLIENT ||
                error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                error == SpeechRecognizer.ERROR_AUDIO ||
                error == SpeechRecognizer.ERROR_SERVER

            consecutiveIdleErrors = (consecutiveIdleErrors + 1).coerceAtMost(5)
            val backoffMs = when (error) {
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1800L
                SpeechRecognizer.ERROR_AUDIO -> 1600L
                SpeechRecognizer.ERROR_CLIENT -> 1500L
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> 1800L
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    when {
                        consecutiveIdleErrors <= 2 -> 1000L
                        consecutiveIdleErrors <= 4 -> 1700L
                        else -> 2500L
                    }
                }
                else -> 1200L
            }
            scheduleRestartListening(backoffMs, forceRecreate = needRecreate)
        }

        override fun onResults(results: Bundle?) {
            isListeningActive = false
            silenceJob?.cancel()
            endOfSpeechFallbackJob?.cancel()

            val candidates = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val text = candidates.firstOrNull { it.isNotBlank() }
                .orEmpty()
                .ifBlank { latestPartial }
                .trim()

            if (text.isBlank()) {
                consecutiveIdleErrors = (consecutiveIdleErrors + 1).coerceAtMost(5)
                scheduleRestartListening(1000L, forceRecreate = false)
                return
            }

            if (isLikelySelfEcho(text)) {
                latestPartial = ""
                scheduleRestartListening(900L, forceRecreate = false)
                return
            }

            consecutiveIdleErrors = 0
            val st = VoiceStateBus.telemetry.value.state
            if (st == LiveVoiceState.SPEAKING || st == LiveVoiceState.THINKING) {
                triggerInstantBargeIn(text)
            }
            finalizeUtterance(text)
            scheduleRestartListening(900L, forceRecreate = false)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
                .trim()
            if (partial.isBlank()) return
            if (isLikelySelfEcho(partial)) return

            consecutiveIdleErrors = 0
            val st = VoiceStateBus.telemetry.value.state
            if ((st == LiveVoiceState.SPEAKING || st == LiveVoiceState.THINKING) && !didBargeInThisTurn) {
                triggerInstantBargeIn(partial)
            }

            latestPartial = partial
            VoiceStateBus.update { it.copy(partialTranscript = partial) }
            resetSilenceFinalizer()
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun triggerInstantBargeIn(previewText: String) {
        didBargeInThisTurn = true
        stopNativeTtsOnly()
        VoiceStateBus.emit(VoiceEvent.StopSpeakingBargeIn)
        VoiceStateBus.emit(VoiceEvent.CancelActiveGeneration)
        VoiceStateBus.update {
            it.copy(
                state = LiveVoiceState.LISTENING,
                bargeInCount = it.bargeInCount + 1,
                partialTranscript = previewText,
                amplitude = 0.65f
            )
        }
        VoiceStateBus.appendLog("Barge-in: user interrupted -> listening live")
    }

    private fun isLikelySelfEcho(heardRaw: String): Boolean {
        val telemetry = VoiceStateBus.telemetry.value
        val activeSpeaking = telemetry.state == LiveVoiceState.SPEAKING
        val recentlyStopped = (System.currentTimeMillis() - maxOf(lastSpeechEndTimeMs, telemetry.lastSpeechStoppedAtMs)) < 750L
        if (!activeSpeaking && !recentlyStopped) return false

        val spokenSource = currentSpokenRaw.ifBlank { telemetry.currentSpokenText }
        if (spokenSource.isBlank()) return false

        val heardNorm = normalizeForEcho(heardRaw)
        if (heardNorm.isBlank()) return true

        val interruptKeywords = listOf(
            "থামো", "থাম", "শোনো", "শুনো", "দাঁড়াও", "দাড়াও", "চুপ", "হেই", "ওই", "আরেকটা", "আচ্ছা থামো",
            "stop", "wait", "hey", "listen", "hold on", "quiet", "excuse me", "cancel"
        )
        if (interruptKeywords.any { heardNorm.contains(it) }) return false

        val spokenNorm = normalizeForEcho(spokenSource)
        if (spokenNorm.isBlank()) return false

        val heardTokens = heardNorm.split(" ").filter { it.length >= 2 }
        if (heardTokens.isEmpty()) return true

        if (spokenNorm.contains(heardNorm) && heardTokens.size <= 4) {
            return true
        }

        val spokenSet = spokenNorm.split(" ").filter { it.length >= 2 }.toSet()
        val overlapCount = heardTokens.count { it in spokenSet }
        val overlapRatio = overlapCount.toFloat() / heardTokens.size.toFloat()
        return overlapRatio >= 0.65f && heardTokens.size <= 8
    }

    private fun normalizeForEcho(text: String): String = text
        .lowercase()
        .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun resetSilenceFinalizer() {
        silenceJob?.cancel()
        val threshold = VoiceStateBus.telemetry.value.silenceThresholdMs.coerceIn(1300L, 3200L)
        silenceJob = scope.launch {
            delay(threshold)
            val candidate = latestPartial.trim()
            if (candidate.isNotBlank() && !isLikelySelfEcho(candidate)) {
                isListeningActive = false
                try {
                    speechRecognizer?.stopListening()
                } catch (_: Exception) {
                }
                finalizeUtterance(candidate)
                scheduleRestartListening(950L, forceRecreate = false)
            }
        }
    }

    private fun finalizeUtterance(rawText: String) {
        silenceJob?.cancel()
        endOfSpeechFallbackJob?.cancel()
        val cleaned = rawText.trim()
        latestPartial = ""
        didBargeInThisTurn = false
        if (cleaned.isEmpty()) return

        // Deduplicate rapid double-callbacks within 1.5s
        val now = System.currentTimeMillis()
        if (cleaned.equals(lastFinalizedText, ignoreCase = true) && (now - lastFinalizedAtMs) < 1500L) {
            return
        }
        lastFinalizedText = cleaned
        lastFinalizedAtMs = now

        stopNativeTtsOnly()
        VoiceStateBus.emit(VoiceEvent.StopSpeakingBargeIn)

        VoiceStateBus.update {
            it.copy(
                state = LiveVoiceState.THINKING,
                partialTranscript = "",
                lastHeardText = cleaned,
                amplitude = 0.28f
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

            val utteranceId = UUID.randomUUID().toString()
            currentUtteranceId = utteranceId
            currentSpokenRaw = clean
            didBargeInThisTurn = false
            VoiceStateBus.markSpeechStarted(clean)
            tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, utteranceId)

            if (!isListeningActive && !isRestartScheduled) {
                scheduleRestartListening(900L, forceRecreate = false)
            }
        } catch (e: Exception) {
            VoiceStateBus.appendLog("TTS speak error: ${e.message}")
            currentUtteranceId = null
            scope.launch { handleSpeechFinished() }
        }
    }

    private fun stopNativeTtsOnly() {
        currentUtteranceId = null
        lastSpeechEndTimeMs = System.currentTimeMillis()
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        VoiceStateBus.markSpeechStopped()
    }

    private fun handleSpeechFinished() {
        lastSpeechEndTimeMs = System.currentTimeMillis()
        VoiceStateBus.markSpeechStopped()
        val current = VoiceStateBus.telemetry.value
        if (!current.isMasterSwitchOn) {
            VoiceStateBus.update { it.copy(state = LiveVoiceState.OFF, amplitude = 0.06f) }
            return
        }
        if (current.state == LiveVoiceState.SPEAKING) {
            VoiceStateBus.update {
                it.copy(
                    state = if (shouldResumeAfterSpeech) LiveVoiceState.LISTENING else LiveVoiceState.OFF,
                    turnCount = it.turnCount + 1,
                    amplitude = 0.14f
                )
            }
        }
        if (shouldResumeAfterSpeech && !isListeningActive && !isRestartScheduled && !current.isMuted) {
            scheduleRestartListening(750L, forceRecreate = false)
        }
    }

    private fun destroyRecognizer() {
        isListeningActive = false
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
            .setContentText(if (isMuted) "Muted. Tap Resume to continue." else "Stable Continuous Voice ON • Speak anytime")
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
        private const val MIN_RESTART_GAP_MS = 950L
    }
}
