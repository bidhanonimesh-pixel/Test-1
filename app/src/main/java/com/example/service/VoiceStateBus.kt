package com.example.service

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LiveVoiceState {
    OFF,
    LISTENING,
    THINKING,
    SPEAKING,
    RESUME
}

data class VoiceTelemetry(
    val state: LiveVoiceState = LiveVoiceState.OFF,
    val isMasterSwitchOn: Boolean = false,
    val isMuted: Boolean = false,
    val isOverlayActive: Boolean = false,
    val isAccessibilityConnected: Boolean = false,
    val isScreenVisionOn: Boolean = false,
    val partialTranscript: String = "",
    val lastHeardText: String = "",
    val lastAiReply: String = "",
    val amplitude: Float = 0.08f,
    val sessionSeconds: Long = 0L,
    val turnCount: Int = 0,
    val activePackage: String = "",
    val lastOsActionLog: String = "সিস্টেম প্রস্তুত।",
    val languageCode: String = "bn-BD",
    val silenceThresholdMs: Long = 1500L,
    val ttsRate: Float = 1.0f,
    val ttsPitch: Float = 1.02f
)

sealed interface VoiceEvent {
    data class FinalUtterance(val text: String, val fromVoice: Boolean = true) : VoiceEvent
    data class SpeakRequest(val text: String, val onCompleteResume: Boolean = true) : VoiceEvent
    data class OsLog(val message: String) : VoiceEvent
    data object StopSpeakingBargeIn : VoiceEvent
    data object ToggleMasterSwitch : VoiceEvent
}

object VoiceStateBus {
    private val _telemetry = MutableStateFlow(VoiceTelemetry())
    val telemetry: StateFlow<VoiceTelemetry> = _telemetry.asStateFlow()

    private val _events = MutableSharedFlow<VoiceEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<VoiceEvent> = _events.asSharedFlow()

    private val _osLogs = MutableStateFlow<List<String>>(
        listOf("OmniPersona OS Bridge ready")
    )
    val osLogs: StateFlow<List<String>> = _osLogs.asStateFlow()

    fun update(transform: (VoiceTelemetry) -> VoiceTelemetry) {
        _telemetry.value = transform(_telemetry.value)
    }

    fun emit(event: VoiceEvent) {
        _events.tryEmit(event)
    }

    fun appendLog(message: String) {
        val updated = (listOf(message) + _osLogs.value).take(25)
        _osLogs.value = updated
        _telemetry.value = _telemetry.value.copy(lastOsActionLog = message)
    }
}
