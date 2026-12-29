package io.github.razinhan.hintmark

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/** What floats over a live: the Hintmark logo that turns the subs on, and up to two rows of subs in your style. Both can be moved. */
@SuppressLint("ClickableViewAccessibility", "SetTextI18n")
class LiveOverlay(private val context: Context, private val app: String, private val onStart: () -> Unit, private val onPause: () -> Unit,
                  private val onClose: () -> Unit) {
    private class Row(val text: String, val until: Long)

    private val windows = context.getSystemService(WindowManager::class.java)
    private val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
    private val saved = Overlay.saved(context)
    private val handler = Handler(Looper.getMainLooper())
    private val screen = DisplayMetrics()
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var on = false
    private var closed = false

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()
    private fun params(gravity: Int) = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, LayoutParams.TYPE_APPLICATION_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply { this.gravity = gravity }
    private fun box(color: Int, radius: Int, edge: Int = 0, width: Int = 1) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (edge != 0) setStroke(dp(width), edge)
    }
    private val wide get() = screen.widthPixels > screen.heightPixels

    // ---------- the logo ----------
    private val word = TextView(context).apply {
        text = "LIVE"
        textSize = 10f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE)
        background = box(RED, 8)
        setPadding(dp(5), dp(1), dp(5), dp(1))
        visibility = View.GONE
    }
    private val logo = FrameLayout(context).apply {
        contentDescription = "Hintmark live subs"
        addView(ImageView(context).apply { setImageResource(R.drawable.logo_badge) }, FrameLayout.LayoutParams(dp(50), dp(50)).apply {
            setMargins(dp(4), dp(4), dp(4), dp(8)) })
        addView(word, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        alpha = .85f
    }
    private val logoPlace = params(Gravity.TOP or Gravity.LEFT)

    // ---------- the rows ----------
    private val upper = SubView(context)
    private val lower = SubView(context)
    private val box = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        for (row in listOf(upper, lower)) addView(row, LinearLayout.LayoutParams(-2, -2).apply { setMargins(0, dp(2), 0, dp(2)) })
        visibility = View.GONE
    }
    private val boxPlace = params(Gravity.CENTER_HORIZONTAL)
    private var dragging = false
    private var rows = listOf<Row>()
    private var draft: Row? = null
    private var steady = false
    private var hint: Row? = null

    private val tick = object : Runnable {
        override fun run() {
            draw()
            handler.postDelayed(this, 200)
        }
    }

    init {
        Style.open(context)
        measure()
        logoPlace.x = saved.getInt("logo x", screen.widthPixels - dp(66)).coerceIn(0, maxOf(0, screen.widthPixels - dp(58)))
        logoPlace.y = saved.getInt("logo y", screen.heightPixels * 30 / 100).coerceIn(0, maxOf(0, screen.heightPixels - dp(90)))
        letMove(logo, { logoPlace.x to logoPlace.y }, { x, y ->
            logoPlace.x = x.coerceIn(0, maxOf(0, screen.widthPixels - dp(58)))
            logoPlace.y = y.coerceIn(0, maxOf(0, screen.heightPixels - dp(90)))
            windows.updateViewLayout(logo, logoPlace)
        }, { saved.edit().putInt("logo x", logoPlace.x).putInt("logo y", logoPlace.y).apply() }) { if (on) menu() else onStart() }
        letMove(box, { 0 to boxPlace.y }, { _, y ->
            dragging = true
            boxPlace.y = y.coerceIn(0, screen.heightPixels - dp(60))
            windows.updateViewLayout(box, boxPlace)
        }, {
            dragging = false
            saved.edit().putInt(key, boxPlace.y).apply()
        }) { if (on) menu() }
        place()
        windows.addView(box, boxPlace)
        windows.addView(logo, logoPlace) // last, so it is always on top
        handler.post(tick)
    }

    private fun measure() = @Suppress("DEPRECATION") display.getRealMetrics(screen)

    /** Every app has its own place. Upright, a live often fills the screen with its chat at the bottom, so the rows go above that. */
    private val key get() = "live-$app-${if (wide) "wide" else "tall"}"
    private val fromBottom get() = wide || app != SubsService.YOUTUBE // so a second row grows upwards
    private fun usualPlace() = when {
        wide -> (screen.heightPixels * usualBottom(Style.now.spoken)).toInt()
        app == SubsService.YOUTUBE -> screen.widthPixels * 9 / 16 + dp(8)
        else -> screen.heightPixels * 40 / 100
    }

    private fun place(): Boolean {
        val size = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, (if (wide) 20f else 16f) * SIZES[Style.size(context)].scale, context.resources.displayMetrics)
        for (row in listOf(upper, lower)) {
            row.maxWidth = screen.widthPixels * (if (wide) 80 else 92) / 100
            row.dress(Style.now.spoken, size)
        }
        val gravity = (if (fromBottom) Gravity.BOTTOM else Gravity.TOP) or Gravity.CENTER_HORIZONTAL
        val y = saved.getInt(key, usualPlace())
        if (gravity == boxPlace.gravity && y == boxPlace.y) return false
        boxPlace.gravity = gravity
        boxPlace.y = y
        return true
    }

    private fun draw() {
        if (closed) return
        val now = SystemClock.elapsedRealtime()
        measure()
        if (!dragging && place()) windows.updateViewLayout(box, boxPlace)
        rows = rows.filter { now < it.until }
        draft = draft?.takeIf { now < it.until }
        hint = hint?.takeIf { now < it.until }
        val hint = hint
        val draft = draft
        val (first, second) = when {
            draft != null -> rows.lastOrNull()?.text to draft.text
            rows.isNotEmpty() -> rows.dropLast(1).lastOrNull()?.text to rows.last().text
            else -> null to hint?.text
        }
        set(upper, first)
        set(lower, second)
        lower.alpha = if (draft != null && !steady) .68f else 1f
        box.visibility = if (second == null) View.GONE else View.VISIBLE
    }

    private fun set(row: SubView, text: String?) {
        row.visibility = if (text == null) View.GONE else View.VISIBLE
        if (text != null && row.text.toString() != text) row.text = text
    }

    // ---------- what the live tells ----------
    fun line(text: String) {
        draft = null
        hint = null
        val now = SystemClock.elapsedRealtime()
        if (text.isNotEmpty()) rows = (rows + Row(text, now + (text.length * 85L).coerceIn(2600, 9000))).takeLast(2)
        draw()
    }

    fun draft(text: String, steady: Boolean) {
        this.steady = steady
        hint = null
        draft = if (text.isEmpty()) null else Row(text, SystemClock.elapsedRealtime() + 6000)
        draw()
    }

    /** A message from Hintmark itself. Subs take its place at once. */
    fun say(text: String, forMs: Long) {
        hint = Row(text, SystemClock.elapsedRealtime() + forMs)
        draw()
    }

    fun listening() { if (rows.isEmpty() && draft == null) say("Listening. The first line can take a few seconds.", 5000) }

    fun turnedOn(now: Boolean) {
        if (closed) return
        on = now
        word.visibility = if (now) View.VISIBLE else View.GONE
        logo.alpha = if (now) 1f else .85f
        rows = emptyList()
        draft = null
        hint = null
        hideMenu()
        draw()
    }

    // ---------- moving and tapping ----------
    private fun letMove(view: View, start: () -> Pair<Int, Int>, move: (Int, Int) -> Unit, done: () -> Unit, tap: () -> Unit) {
        var fingerX = 0f
        var fingerY = 0f
        var from = 0 to 0
        var moving = false
        view.setOnTouchListener { _, event ->
            val x = event.rawX - fingerX
            val y = event.rawY - fingerY
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    fingerX = event.rawX
                    fingerY = event.rawY
                    from = start()
                    moving = false
                }
                MotionEvent.ACTION_MOVE -> if (moving || abs(x) > slop || abs(y) > slop) {
                    moving = true
                    move(from.first + x.toInt(), from.second + (if (view === box && fromBottom) -y else y).toInt())
                }
                MotionEvent.ACTION_UP -> if (moving) done() else tap()
                MotionEvent.ACTION_CANCEL -> if (moving) done()
            }
            true
        }
    }

    private var menu: View? = null
    private val hideLater = Runnable { hideMenu() }

    private fun menu() {
        hideMenu()
        fun button(words: String, strong: Boolean, action: () -> Unit) = TextView(context).apply {
            text = words
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(if (strong) INK else Color.WHITE)
            background = if (strong) box(CREAM, 12) else box(Color.TRANSPARENT, 12, EDGE)
            isClickable = true
            setOnClickListener { hideMenu(); action() }
        }
        val made = LinearLayout(context).apply {
            background = box(CARD, 18)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            for (one in listOf(button("Pause subs", true, onPause), button("Close Hintmark", false, onClose)))
                addView(one, LinearLayout.LayoutParams(0, dp(48), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
        }
        windows.addView(made, params(Gravity.CENTER).apply { width = minOf(screen.widthPixels - dp(32), dp(340)) })
        menu = made
        handler.postDelayed(hideLater, 5000)
    }

    private fun hideMenu() {
        handler.removeCallbacks(hideLater)
        menu?.let { windows.removeViewImmediate(it) }
        menu = null
    }

    fun close() {
        hideMenu()
        closed = true
        handler.removeCallbacks(tick)
        windows.removeViewImmediate(box)
        windows.removeViewImmediate(logo)
    }

    private companion object {
        val CREAM = Color.rgb(243, 223, 200)
        val INK = Color.rgb(29, 36, 51)
        val CARD = Color.rgb(32, 36, 47)
        val EDGE = Color.rgb(106, 110, 128)
        val RED = Color.rgb(179, 38, 30)
    }
}
