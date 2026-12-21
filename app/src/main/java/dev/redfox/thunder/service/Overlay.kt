package dev.redfox.thunder.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.provider.Settings as AndroidSettings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import dev.redfox.thunder.data.Fmt
import dev.redfox.thunder.data.Live
import dev.redfox.thunder.data.TempUnit

/**
 * A small floating card over every app with live current, power, voltage and temperature. Drag it anywhere; it stays
 * where it's left. Drawn as a plain view in Bedrock's colours (surfaceRaised, warm white, Moss for charging).
 */
class Overlay(private val context: Context) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private var view: CardView? = null
    private val prefs = context.getSharedPreferences("overlay", Context.MODE_PRIVATE)

    fun canShow(): Boolean = AndroidSettings.canDrawOverlays(context)

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (view != null || !canShow()) return
        val v = CardView(context)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getInt("x", 32)
            y = prefs.getInt("y", 240)
        }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = params.x; startY = params.y }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (e.rawX - downX).toInt()
                    params.y = startY + (e.rawY - downY).toInt()
                    wm.updateViewLayout(v, params)
                }
                MotionEvent.ACTION_UP -> prefs.edit().putInt("x", params.x).putInt("y", params.y).apply()
            }
            true
        }
        runCatching { wm.addView(v, params) }.onSuccess { view = v }
    }

    fun hide() {
        view?.let { runCatching { wm.removeView(it) } }
        view = null
    }

    fun update(live: Live, unit: TempUnit) {
        view?.post { view?.set(live, unit) }
    }

    private class CardView(context: Context) : View(context) {
        private val d = context.resources.displayMetrics.density
        private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 0x23, 0x23, 0x26) }
        private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = d; color = Color.argb(28, 255, 255, 255) }
        private val value = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0xF3, 0xF2, 0xEF); textSize = 15 * d
            typeface = Typeface.create("sans-serif", Typeface.NORMAL); fontFeatureSettings = "tnum"
        }
        private val unit = Paint(value).apply { color = Color.argb(163, 0xF3, 0xF2, 0xEF); textSize = 11 * d }
        private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
        private var lines = listOf("–" to "mA", "–" to "W", "–" to "V", "–" to "°C")
        private var charging = false
        private val w = (96 * d).toInt()
        private val h = (100 * d).toInt()

        init { contentDescription = "Live battery readings" }

        fun set(live: Live, tempUnit: TempUnit) {
            val r = live.reading
            charging = r.plugged
            val (t, tu) = Fmt.temp(r.tempC, tempUnit)
            lines = listOf(
                Fmt.signed(r.currentMa) to "mA",
                Fmt.signedDecimal(r.powerW) to "W",
                Fmt.volts(r.voltageMv) to "V",
                t to tu,
            )
            invalidate()
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = setMeasuredDimension(w, h)

        override fun onDraw(canvas: Canvas) {
            val r = 16 * d
            val box = RectF(d / 2, d / 2, w - d / 2, h - d / 2)
            canvas.drawRoundRect(box, r, r, bg)
            canvas.drawRoundRect(box, r, r, rim)
            dot.color = if (charging) Color.rgb(0x5C, 0xC2, 0x8A) else Color.argb(107, 0xF3, 0xF2, 0xEF)
            canvas.drawCircle(w - 14 * d, 14 * d, 3.5f * d, dot)
            var y = 26 * d
            lines.forEach { (v, u) ->
                canvas.drawText(v, 12 * d, y, value)
                canvas.drawText(u, 12 * d + value.measureText(v) + 4 * d, y, unit)
                y += 21 * d
            }
        }
    }
}

