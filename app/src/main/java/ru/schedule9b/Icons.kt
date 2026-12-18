package ru.schedule9b

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.min

/** Свои иконки, нарисованные линиями на сетке 24x24. Никаких эмодзи. */
object Icons {
    private val src = mapOf(
        "math" to "P:M5 19L5 5L19 19Z|P:M5 15H9V19",
        "book" to "P:M12 6C10 4.5 6.5 4.5 4 5.5V18.5C6.5 17.5 10 17.5 12 19C14 17.5 17.5 17.5 20 18.5V5.5C17.5 4.5 14 4.5 12 6Z|P:M12 6V19",
        "lang" to "R:4,5,20,16,3|P:M9 16L8 20L13 16|P:M9 13L12 7.5L15 13|P:M10.2 11.3H13.8",
        "sport" to "C:12,13.5,7|P:M12 13.5V10|P:M10 3H14|P:M12 3V6.5|P:M18 7L19.5 5.5",
        "bolt" to "P:M13 3L6 13.5H11.5L10.5 21L18 10H12.5Z",
        "flask" to "P:M9 3H15|P:M10 3V9L5 19Q4.5 21 6.5 21H17.5Q19.5 21 19 19L14 9V3|P:M7.5 15H16.5",
        "leaf" to "P:M5 19C5 9 11 5 19 5C19 13 15 19 5 19Z|P:M5 19L13 11",
        "history" to "P:M3.5 9L12 4L20.5 9Z|P:M6.5 11.5V17|P:M10.2 11.5V17|P:M13.8 11.5V17|P:M17.5 11.5V17|P:M4 20H20",
        "globe" to "C:12,12,8|O:8,4,16,20|P:M4 12H20",
        "laptop" to "R:5,5,19,16,2|P:M3 19H21|P:M9.5 8.5L12 10.5L9.5 12.5|P:M13 12.5H15.5",
        "shield" to "P:M12 3L19 6V11C19 16 15.5 19.5 12 21C8.5 19.5 5 16 5 11V6Z|P:M9 12L11 14L15 9.5",
        "tools" to "P:M4.5 19.5L12 12|P:M10 6L14 2.5L21.5 10L18 14Z",
        "target" to "C:12,12,8|C:12,12,4.5|F:12,12,1.2",
        "chat" to "R:4,5,20,16,3|P:M9 16L8 20L13 16|F:8.5,10.5,1|F:12,10.5,1|F:15.5,10.5,1",
        "coffee" to "P:M5 9H16V14Q16 18 12 18H9Q5 18 5 14Z|P:M16 10H17.5Q19.5 10 19.5 12Q19.5 14 17.5 14H16|P:M8.5 3.5Q9.5 5 8.5 6.5|P:M12 3.5Q13 5 12 6.5",
        "ai" to "P:M12 3Q13 11 21 12Q13 13 12 21Q11 13 3 12Q11 11 12 3Z|P:M19.5 2.5V6.5|P:M17.5 4.5H21.5",
        "gear" to "C:12,12,3|C:12,12,6.2|P:M18.20 12.00L20.70 12.00|P:M16.38 16.38L18.15 18.15|P:M12.00 18.20L12.00 20.70|P:M7.62 16.38L5.85 18.15|P:M5.80 12.00L3.30 12.00|P:M7.62 7.62L5.85 5.85|P:M12.00 5.80L12.00 3.30|P:M16.38 7.62L18.15 5.85",
        "calendar" to "R:4,6,20,20,3|P:M4 10.5H20|P:M8 3.5V7.5|P:M16 3.5V7.5|F:8.5,14.5,1|F:12,14.5,1|F:15.5,14.5,1",
        "school" to "P:M12 5L22 10L12 15L2 10Z|P:M6 12.5V17Q12 20.5 18 17V12.5|P:M22 10V15",
        "lock" to "R:5,11,19,20,3|P:M8 11V8Q8 4 12 4Q16 4 16 8V11|F:12,15.5,1.3",
        "check" to "P:M5 12.5L10 17.5L19 7",
        "back" to "P:M20 12H5|P:M11 6L5 12L11 18",
        "more" to "F:5,12,1.8|F:12,12,1.8|F:19,12,1.8",
        "camera" to "R:3,7,21,19,3|C:12,13,3.2|P:M8.5 7L10 4.5H14L15.5 7",
        "file" to "P:M7 3H14L19 8V21H7Z|P:M14 3V8H19|P:M10 13H16|P:M10 16.5H16",
        "download" to "P:M12 4V15|P:M7 11L12 16L17 11|P:M5 20H19",
        "calc" to "R:5,3,19,21,2|P:M8 7H16|P:M8 12H9|P:M12 12H13|P:M15 12H16|P:M8 16H9|P:M12 16H13|P:M15 16H16",
        "close" to "P:M6 6L18 18|P:M18 6L6 18",
        "send" to "P:M4 12L20 4L14 20L11.5 13Z|P:M11.5 13L20 4",
        "trash" to "P:M5 7H19|P:M9 7V4H15V7|P:M7 7L8 20H16L17 7|P:M10 11V16|P:M14 11V16",
        "search" to "C:11,11,6.5|P:M16 16L20.5 20.5",
        "sigma" to "P:M17.5 5H7L12.5 12L7 19H17.5",
        "palette" to "P:M12 3C7 3 3 7 3 12C3 17 7 21 12 21C13.5 21 14 20 14 19C14 18 13.5 17.5 13.5 16.5C13.5 15.5 14.5 15 15.5 15H18C19.7 15 21 13.7 21 12C21 7 17 3 12 3Z|F:7.5,11,1.2|F:10.5,7.5,1.2|F:15,8,1.2",
        "alert" to "C:12,12,9|P:M12 7V13|F:12,16.5,1.2"
    )

    class Op(val type: Char, val nums: FloatArray, val path: Path?)

    private val cache = HashMap<String, List<Op>>()

    fun ops(kind: String): List<Op> = cache.getOrPut(kind) {
        (src[kind] ?: src["book"]!!).split("|").map { o ->
            val type = o[0]
            val body = o.substring(2)
            if (type == 'P') Op(type, FloatArray(0), parse(body))
            else Op(type, body.split(",").map { it.toFloat() }.toFloatArray(), null)
        }
    }

    // Мини-разбор SVG-пути: M L H V C Q Z (абсолютные координаты)
    private fun parse(d: String): Path {
        val path = Path()
        val t = Regex("[MLHVCQZ]|-?\\d*\\.?\\d+").findAll(d).map { it.value }.toList()
        var i = 0
        var cx = 0f; var cy = 0f; var sx = 0f; var sy = 0f
        fun n() = t[i++].toFloat()
        var cmd = ' '
        while (i < t.size) {
            if (t[i][0].isLetter()) cmd = t[i++][0]
            when (cmd) {
                'M' -> { cx = n(); cy = n(); sx = cx; sy = cy; path.moveTo(cx, cy); cmd = 'L' }
                'L' -> { cx = n(); cy = n(); path.lineTo(cx, cy) }
                'H' -> { cx = n(); path.lineTo(cx, cy) }
                'V' -> { cy = n(); path.lineTo(cx, cy) }
                'C' -> { val a = n(); val b = n(); val c = n(); val e = n(); cx = n(); cy = n(); path.cubicTo(a, b, c, e, cx, cy) }
                'Q' -> { val a = n(); val b = n(); cx = n(); cy = n(); path.quadTo(a, b, cx, cy) }
                'Z' -> { path.close(); cx = sx; cy = sy }
                else -> return path
            }
        }
        return path
    }

    /** Иконка предмета по названию урока. */
    fun forSubject(s: String): String {
        val t = s.lowercase()
        return when {
            t.isEmpty() || t.contains("окно") -> "coffee"
            t.contains("математ") || t.contains("геометр") || t.contains("алгебр") || t.contains("куб") -> "math"
            t.contains("русск") || t.contains("литер") -> "book"
            t.contains("англ") -> "lang"
            t.contains("физ-ра") || t.contains("физкульт") -> "sport"
            t.contains("физик") -> "bolt"
            t.contains("хим") -> "flask"
            t.contains("биолог") -> "leaf"
            t.contains("истор") || t.contains("общест") -> "history"
            t.contains("географ") -> "globe"
            t.contains("информ") -> "laptop"
            t.contains("обзр") || t.contains("обж") || t.contains("безопас") -> "shield"
            t.contains("труд") -> "tools"
            t.contains("проект") || t.contains("горизонт") -> "target"
            t.contains("разговор") || t.contains("ком. мир") -> "chat"
            else -> "book"
        }
    }
}

class IconDrawable(private val kind: String, color: Int, private val sizePx: Int = -1) : Drawable() {
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        this.color = color; strokeWidth = 1.9f
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; this.color = color }
    private val ops = Icons.ops(kind)

    override fun getIntrinsicWidth() = sizePx
    override fun getIntrinsicHeight() = sizePx

    override fun draw(c: Canvas) {
        val b = bounds
        val sc = min(b.width(), b.height()) / 24f
        c.save()
        c.translate(b.left + (b.width() - 24 * sc) / 2f, b.top + (b.height() - 24 * sc) / 2f)
        c.scale(sc, sc)
        for (o in ops) {
            val n = o.nums
            when (o.type) {
                'P' -> c.drawPath(o.path!!, stroke)
                'C' -> c.drawCircle(n[0], n[1], n[2], stroke)
                'F' -> c.drawCircle(n[0], n[1], n[2], fill)
                'R' -> c.drawRoundRect(RectF(n[0], n[1], n[2], n[3]), n[4], n[4], stroke)
                'O' -> c.drawOval(RectF(n[0], n[1], n[2], n[3]), stroke)
            }
        }
        c.restore()
    }

    override fun setAlpha(alpha: Int) { stroke.alpha = alpha; fill.alpha = alpha }
    override fun setColorFilter(cf: ColorFilter?) { stroke.colorFilter = cf; fill.colorFilter = cf }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Иконка + текст в одну строку, по центру. Цвет меняется через setColor. */
class IconLabel(
    c: Context, private val kind: String, text: String, sp: Float,
    private var color: Int, bold: Boolean = true, start: Boolean = false
) : LinearLayout(c) {
    private val label = TextView(c)
    private val icon = ImageView(c)

    init {
        orientation = HORIZONTAL
        gravity = if (start) Gravity.CENTER_VERTICAL or Gravity.START else Gravity.CENTER
        val d = c.resources.displayMetrics.density
        label.text = text
        label.textSize = sp
        if (bold) label.setTypeface(label.typeface, Typeface.BOLD)
        val px = (sp * 1.35f * d * 1.0f).toInt()
        addView(icon, LinearLayout.LayoutParams(px, px).apply { marginEnd = (8 * d).toInt() })
        addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setColor(color)
    }

    fun setColor(col: Int) {
        color = col
        label.setTextColor(col)
        icon.setImageDrawable(IconDrawable(kind, col))
    }
}

/** Кнопка с иконкой и текстом. */
fun iconBtn(c: Context, kind: String, label: String, bg: Int, fg: Int, click: () -> Unit): IconLabel {
    val d = c.resources.displayMetrics.density
    return IconLabel(c, kind, label, 16f, fg).apply {
        background = GradientDrawable().apply { setColor(bg); cornerRadius = 14 * d }
        setPadding((12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt())
        setOnClickListener { click() }
    }
}
