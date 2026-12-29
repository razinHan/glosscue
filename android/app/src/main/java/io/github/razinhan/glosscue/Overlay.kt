package io.github.razinhan.glosscue

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/** The two lines of subs that float over YouTube. Drag one to move it, tap one for the buttons. */
class Overlay(private val context: Context, private val onHide: () -> Unit, private val onFix: (SubLine) -> Unit) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
    private val saved = saved(context)
    private val handler = Handler(Looper.getMainLooper())
    private val density = context.resources.displayMetrics.density
    private val screen = DisplayMetrics()
    private val top = Lane("top")
    private val bottom = Lane("bottom")
    private val controls = Controls()

    init {
        Style.open(context)
    }

    /** Milliseconds. Above zero shows the subs later. */
    var shift = saved.getLong("shift", 0)
        private set

    fun show(topLine: SubLine?, bottomLine: SubLine?) {
        if (!Settings.canDrawOverlays(context)) return
        @Suppress("DEPRECATION") display.getRealMetrics(screen)
        top.show(topLine)
        bottom.show(bottomLine)
    }

    fun close() {
        controls.hide()
        top.remove()
        bottom.remove()
    }

    private fun dp(value: Int) = (value * density).toInt()

    private fun params(gravity: Int) = LayoutParams(
        LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, LayoutParams.TYPE_APPLICATION_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply { this.gravity = gravity }

    private fun box(color: Int, radius: Int, edge: Int = 0) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (edge != 0) setStroke(dp(1), edge)
    }

    private inner class Lane(val name: String) {
        private var added = false
        private var line: SubLine? = null
        private var dragging = false
        private val params = params(Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        private val view = SubView(context)

        init {
            letDrag()
        }

        private val wide get() = screen.widthPixels > screen.heightPixels
        private val fromBottom get() = wide && name == "bottom" // so a second row grows upwards
        private val key get() = "$name-${if (wide) "wide" else "tall"}"

        /** Upright, the video is at the top of the screen. Sideways, it fills the screen. */
        private fun usualPlace() = when {
            wide && name == "top" -> screen.heightPixels / 20
            wide -> (screen.heightPixels * usualBottom(Style.now.spoken)).toInt()
            name == "top" -> dp(8)
            else -> screen.widthPixels * 9 / 16 + dp(8)
        }

        /** Returns true if the line has to move. */
        private fun place(): Boolean {
            view.maxWidth = screen.widthPixels * 92 / 100
            view.dress(if (name == "top") Style.now.printed else Style.now.spoken, TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,
                (if (wide) 20f else 16f) * SIZES[Style.size(context)].scale, context.resources.displayMetrics))
            val gravity = (if (fromBottom) Gravity.BOTTOM else Gravity.TOP) or Gravity.CENTER_HORIZONTAL
            val y = saved.getInt(key, usualPlace())
            if (gravity == params.gravity && y == params.y) return false
            params.gravity = gravity
            params.y = y
            return true
        }

        fun show(new: SubLine?) {
            if (new == null && !added) return
            val moved = !dragging && place()
            if (new != null) {
                line = new
                if (view.text.toString() != new.text) view.text = new.text
            }
            view.visibility = if (new == null) View.GONE else View.VISIBLE
            if (!added) windows.addView(view, params) else if (moved) windows.updateViewLayout(view, params)
            added = true
        }

        fun remove() {
            if (added) windows.removeViewImmediate(view)
            added = false
        }

        @SuppressLint("ClickableViewAccessibility")
        private fun letDrag() {
            val slop = ViewConfiguration.get(context).scaledTouchSlop
            var fingerStart = 0f
            var placeStart = 0
            view.setOnTouchListener { _, event ->
                val distance = event.rawY - fingerStart
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        fingerStart = event.rawY
                        placeStart = params.y
                    }
                    MotionEvent.ACTION_MOVE -> if (dragging || abs(distance) > slop) {
                        dragging = true
                        val change = if (fromBottom) -distance.toInt() else distance.toInt()
                        params.y = (placeStart + change).coerceIn(0, screen.heightPixels - dp(60))
                        windows.updateViewLayout(view, params)
                    }
                    MotionEvent.ACTION_UP -> {
                        if (dragging) saved.edit().putInt(key, params.y).apply() else line?.let(controls::show)
                        dragging = false
                    }
                    MotionEvent.ACTION_CANCEL -> dragging = false
                }
                true
            }
        }
    }

    /** The buttons for the timing, fixing a line and hiding the subs. They close by themselves. */
    private inner class Controls {
        private var bar: View? = null
        private val hideLater = Runnable { hide() }

        fun show(line: SubLine) {
            hide()
            val amount = TextView(context).apply {
                setTextColor(Color.WHITE)
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }
            fun change(by: Long) {
                shift += by
                saved.edit().putLong("shift", shift).apply()
                amount.text = if (shift == 0L) "On time" else "%+.2f s".format(shift / 1000.0)
                handler.removeCallbacks(hideLater)
                handler.postDelayed(hideLater, 6000)
            }
            fun button(words: String, strong: Boolean = false, action: () -> Unit) = TextView(context).apply {
                text = words
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (strong) INK else Color.WHITE)
                background = if (strong) box(CREAM, 12) else box(Color.TRANSPARENT, 12, EDGE)
                isClickable = true
                isFocusable = true
                setOnClickListener { action() }
            }
            fun row(vararg views: View) = LinearLayout(context).apply {
                views.forEach {
                    addView(it, LinearLayout.LayoutParams(0, dp(48), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
                }
            }
            bar = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = box(CARD, 18)
                setPadding(dp(8), dp(8), dp(8), dp(8))
                addView(row(button("Sooner") { change(-250) }, amount, button("Later") { change(250) }))
                addView(row(button("Fix this line", strong = true) { hide(); onFix(line) }, button("Hide subs") { hide(); onHide() }))
            }
            change(0)
            windows.addView(bar, params(Gravity.CENTER).apply { width = minOf(screen.widthPixels - dp(32), dp(360)) })
        }

        fun hide() {
            handler.removeCallbacks(hideLater)
            bar?.let { windows.removeViewImmediate(it) }
            bar = null
        }
    }

    companion object {
        private val CREAM = Color.rgb(243, 223, 200)
        private val INK = Color.rgb(29, 36, 51)
        private val CARD = Color.rgb(32, 36, 47)
        private val EDGE = Color.rgb(106, 110, 128)

        fun saved(context: Context) = context.getSharedPreferences("overlay", Context.MODE_PRIVATE)!!

        fun usualPlaces(context: Context) = saved(context).edit().apply { saved(context).all.keys.filter { it.startsWith("live-") || it.startsWith("logo ") }.forEach(::remove) }
            .remove("top-tall").remove("top-wide").remove("bottom-tall").remove("bottom-wide").apply()
    }
}
