package io.github.razinhan.hintmark

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint as Brush
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.TextView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONException
import org.json.JSONObject

data class Tone(val id: String, val name: String, val argb: Long)
data class Letters(val id: String, val name: String, val scale: Float)
data class Outline(val id: String, val name: String, val width: Float)
data class Size(val name: String, val scale: Float)
data class Ready(val name: String, val spoken: LineLook, val printed: LineLook)
data class Paint(val bg: Long, val nav: Long, val card: Long, val track: Long, val text: Long, val soft: Long, val line: Long, val edge: Long,
    val main: Long, val onMain: Long)
data class Theme(val id: String, val name: String, val day: Paint, val night: Paint)

/** How one kind of subs looks. */
data class LineLook(val color: String, val font: String, val outline: String, val back: String, val opacity: Int) {
    fun toJson() = JSONObject().put("color", color).put("font", font).put("outline", outline).put("back", back).put("opacity", opacity)
}

/** The colors of the app and the look of both kinds of subs. */
data class Style(val theme: String = "hintmark", val mode: String = "auto", val spoken: LineLook = LOOKS[0].spoken, val printed: LineLook = LOOKS[0].printed) {
    fun toJson() = JSONObject().put("theme", theme).put("mode", mode).put("spoken", spoken.toJson()).put("printed", printed.toJson())

    companion object {
        var now by mutableStateOf(Style())
            private set
        private var opened = false

        /** null when you never chose one. */
        fun saved(context: Context): Style? = settings(context).getString("style", null)?.let {
            try { readStyle(JSONObject(it)) } catch (_: JSONException) { null }
        }

        fun open(context: Context) {
            if (!opened) now = saved(context) ?: Style()
            opened = true
        }

        @Synchronized fun set(context: Context, new: Style) {
            settings(context).edit().putString("style", new.toJson().toString()).apply()
            now = new
            opened = true
        }

        fun forget() {
            now = Style()
        }

        fun size(context: Context): Int = Overlay.saved(context).getInt("text size", 2).coerceIn(SIZES.indices)

        fun setSize(context: Context, size: Int) = Overlay.saved(context).edit().putInt("text size", size).apply()
    }
}

private fun readLine(data: JSONObject?, usual: LineLook): LineLook {
    fun pick(name: String, ids: List<String>, otherwise: String) = data?.optString(name).takeIf { it in ids } ?: otherwise
    return LineLook(pick("color", COLORS.map { it.id }, usual.color), pick("font", FONTS.map { it.id }, usual.font),
        pick("outline", OUTLINES.map { it.id }, usual.outline), pick("back", BACKS.map { it.id }, usual.back),
        data?.optInt("opacity", -1).takeIf { it in OPACITIES } ?: usual.opacity)
}

/** Checks a kept style. What this version does not know becomes the usual. */
fun readStyle(data: JSONObject): Style {
    val usual = Style()
    return Style(data.optString("theme").takeIf { id -> THEMES.any { it.id == id } } ?: usual.theme,
        data.optString("mode").takeIf { id -> MODES.any { it.first == id } } ?: usual.mode,
        readLine(data.optJSONObject("spoken"), usual.spoken), readLine(data.optJSONObject("printed"), usual.printed))
}

/** Captions are often printed at the bottom. Sideways, a spoken line with a strong background sits right on them.
 *  With less, both would be hard to read, so it goes just above. A part of the height of the video. */
fun usualBottom(spoken: LineLook) = if (spoken.opacity >= 75) .08f else .165f

object Fonts {
    private val open = mutableMapOf<String, Typeface>()

    @Synchronized fun get(context: Context, id: String): Typeface =
        if (id == "clean") Typeface.DEFAULT_BOLD else open.getOrPut(id) { Typeface.createFromAsset(context.applicationContext.assets, "fonts/$id.ttf") }
}

/** One line of subs in your style, for the video and for the example. */
@SuppressLint("AppCompatCustomView", "ViewConstructor")
class SubView(context: Context) : TextView(context) {
    private var look: LineLook? = null
    private var edge = 0f
    private var drawing = false

    init {
        gravity = Gravity.CENTER
        includeFontPadding = false
    }

    /** size is in pixels. */
    fun dress(new: LineLook, size: Float) {
        val font = FONTS.first { it.id == new.font }
        if (new == look && textSize == size * font.scale) return
        look = new
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * font.scale)
        typeface = Fonts.get(context, new.font)
        setTextColor(COLORS.first { it.id == new.color }.argb.toInt())
        edge = OUTLINES.first { it.id == new.outline }.width
        val back = BACKS.first { it.id == new.back }.argb.toInt()
        background = GradientDrawable().apply {
            setColor(Color.argb(new.opacity * 255 / 100, Color.red(back), Color.green(back), Color.blue(back)))
            cornerRadius = size * .3f
        }
        setPadding((size * .5f).toInt(), (size * .15f).toInt(), (size * .5f).toInt(), (size * .2f).toInt())
    }

    override fun invalidate() {
        if (!drawing) super.invalidate() // the outline changes the color while drawing, and that may not start another drawing
    }

    override fun onDraw(canvas: Canvas) {
        if (edge > 0) {
            val color = currentTextColor
            drawing = true
            paint.style = Brush.Style.STROKE
            paint.strokeJoin = Brush.Join.ROUND
            paint.strokeWidth = textSize * edge
            setTextColor(if (look?.color == "black") Color.WHITE else Color.BLACK)
            super.onDraw(canvas)
            paint.style = Brush.Style.FILL
            setTextColor(color)
            drawing = false
        }
        super.onDraw(canvas)
    }
}
