package com.example.ai

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Bidirectional WebSocket client implementing the /ws/live JSON protocol.
 */
class LiveWebSocketClient(
    private val onServerMessage: (JSONObject) -> Unit,
    private val onConnectionState: (Boolean, String) -> Unit
) {
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private var webSocket: WebSocket? = null

    fun connect(serverHttpUrl: String) {
        disconnect()
        val trimmed = serverHttpUrl.trim().trimEnd('/')
        if (trimmed.isBlank() ||
            (!trimmed.startsWith("http://") && !trimmed.startsWith("https://") &&
                !trimmed.startsWith("ws://") && !trimmed.startsWith("wss://"))
        ) {
            onConnectionState(false, "Invalid Server URL (use http:// or https://)")
            return
        }
        val wsUrl = trimmed
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://") + "/ws/live"

        val request = try {
            Request.Builder().url(wsUrl).build()
        } catch (e: Exception) {
            onConnectionState(false, "Invalid WebSocket URL")
            return
        }

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                onConnectionState(true, "Connected to $wsUrl")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    onServerMessage(JSONObject(text))
                } catch (_: Exception) {
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                onConnectionState(false, "Disconnected")
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                onConnectionState(false, t.message ?: "Connection failed")
            }
        })
    }

    fun sendVoiceUtterance(
        sessionId: String,
        personaKey: String,
        mood: String,
        language: String,
        userName: String,
        turnNumber: Int,
        text: String
    ) {
        val msg = JSONObject().apply {
            put("type", "voice_utterance")
            put("session_id", sessionId)
            put("persona", personaKey)
            put("mood", mood)
            put("language", language)
            put("user_name", userName)
            put("turn_number", turnNumber)
            put("text", text)
            put("timestamp", System.currentTimeMillis())
        }
        webSocket?.send(msg.toString())
    }

    fun sendDeviceStatus(
        batteryPct: Int,
        wifiOn: Boolean,
        bluetoothOn: Boolean,
        silentMode: Boolean,
        overlayActive: Boolean,
        accessibilityConnected: Boolean
    ) {
        val msg = JSONObject().apply {
            put("type", "device_status")
            put("battery_pct", batteryPct)
            put("wifi_on", wifiOn)
            put("bluetooth_on", bluetoothOn)
            put("silent_mode", silentMode)
            put("overlay_active", overlayActive)
            put("accessibility_connected", accessibilityConnected)
        }
        webSocket?.send(msg.toString())
    }

    fun disconnect() {
        webSocket?.close(1000, "Closing")
        webSocket = null
    }
}
