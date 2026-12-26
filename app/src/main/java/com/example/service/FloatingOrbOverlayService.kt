package com.example.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * Draws a sleek draggable glowing AI orb above all apps when SYSTEM_ALERT_WINDOW is granted.
 */
class FloatingOrbOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var orbView: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            VoiceStateBus.appendLog("Overlay permission not granted")
            stopSelf()
            return
        }
        createOrb()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createOrb() {
        windowManager = getSystemService(WINDOW_SERVICE) as? WindowManager ?: run {
            VoiceStateBus.appendLog("WindowManager unavailable")
            stopSelf()
            return
        }
        val sizePx = dp(60)
        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(18)
            y = dp(240)
        }

        val container = FrameLayout(this)
        val bg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                Color.parseColor("#FF4FD8"),
                Color.parseColor("#7C3AED"),
                Color.parseColor("#22D3EE")
            )
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(dp(2), Color.parseColor("#B3FFFFFF"))
        }
        container.background = bg
        container.elevation = dp(12).toFloat()

        val label = TextView(this).apply {
            text = "✦"
            setTextColor(Color.WHITE)
            textSize = 22f
            gravity = Gravity.CENTER
        }
        container.addView(
            label,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (touchX - event.rawX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = initX + dx
                    params.y = initY + dy
                    try {
                        windowManager?.updateViewLayout(container, params)
                    } catch (_: Exception) {
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val isSpeaking = VoiceStateBus.telemetry.value.state == LiveVoiceState.SPEAKING
                        if (isSpeaking) {
                            VoiceStateBus.emit(VoiceEvent.StopSpeakingBargeIn)
                            VoiceStateBus.appendLog("Orb barge-in: resumed listening")
                        } else {
                            VoiceStateBus.emit(VoiceEvent.ToggleMasterSwitch)
                            VoiceStateBus.appendLog("Orb toggled Master Voice Switch")
                        }
                    }
                    true
                }
                else -> false
            }
        }

        try {
            windowManager?.addView(container, params)
            orbView = container
            VoiceStateBus.update { it.copy(isOverlayActive = true) }
            VoiceStateBus.appendLog("Floating AI Orb active over apps")
        } catch (e: Exception) {
            VoiceStateBus.appendLog("Overlay failed: ${e.message}")
            stopSelf()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        orbView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {
            }
        }
        orbView = null
        VoiceStateBus.update { it.copy(isOverlayActive = false) }
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics
    ).toInt()
}
