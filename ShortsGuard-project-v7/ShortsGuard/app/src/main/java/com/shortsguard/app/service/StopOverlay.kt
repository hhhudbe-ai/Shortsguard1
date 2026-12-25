package com.shortsguard.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.shortsguard.app.util.clock

/** The night-time STOP screen. It covers everything, including the status bar. */
class StopOverlay(private val service: AccessibilityService) {
    private val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: LinearLayout? = null
    private var timer: TextView? = null

    val showing: Boolean get() = view != null

    fun show(remainingMs: Long, onEmergency: () -> Unit) {
        if (view == null) create(onEmergency)
        timer?.text = "Phone locked for ${clock(remainingMs / 1000)}"
    }

    private fun label(text: String, size: Float) = TextView(service).apply {
        this.text = text
        textSize = size
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        setPadding(40, 30, 40, 30)
    }

    private fun create(onEmergency: () -> Unit) {
        val box = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            isClickable = true
        }
        box.addView(label("STOP", 72f))
        box.addView(label("It is sleep time. Put the phone down.", 20f))
        val t = label("", 24f)
        box.addView(t)
        box.addView(Button(service).apply {
            text = "Emergency call"
            setOnClickListener { onEmergency() }
        })

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE,
        )
        if (Build.VERSION.SDK_INT >= 28) {
            params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (Build.VERSION.SDK_INT >= 30) params.fitInsetsTypes = 0
        try {
            wm.addView(box, params)
            view = box
            timer = t
        } catch (_: Throwable) {
        }
    }

    fun hide() {
        val v = view ?: return
        view = null
        timer = null
        try {
            wm.removeView(v)
        } catch (_: Throwable) {
        }
    }
}
