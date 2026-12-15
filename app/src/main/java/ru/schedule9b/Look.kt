package ru.schedule9b

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import java.time.LocalDateTime
import kotlin.random.Random

/** Настройки виджета (берутся из общих настроек приложения). */
object Cfg {
    fun theme(c: Context): Int = Prefs(c).color.coerceIn(0, Look.grads.size - 1)
    fun accent(c: Context): Int = Themes.current(c).accent
    fun radius(c: Context): Float = 26f
    fun fx(c: Context): Int = Themes.current(c).fx
    fun particles(c: Context): Int = Themes.current(c).particles
}

class Pal(
    val top: Int, val bot: Int, val panel: Int, val panelAlpha: Int,
    val text: Int, val muted: Int, val accent: Int,
    val fx: Int = Color.WHITE, val particles: Int = 0
)

class WState(
    val kicker: String, val subj: String, val title: String, val range: String,
    val cdFmt: String, val ups: List<Pair<String, String>>,
    val startedAt: LocalDateTime? = null, val elFmt: String = ""
)

object Look {
    // Фоны в том же порядке, что и Prefs.color
    val grads = listOf(
        "#2B4278" to "#101A33", "#2A2A33" to "#000000", "#5B3491" to "#1F1238", "#1D6650" to "#0A241D",
        "#2A0A4A" to "#0B0614", "#3A0A14" to "#0E0A0D", "#2B1066" to "#0F0824", "#06200F" to "#020A05"
    )

    fun pal(theme: Int, accent: Int, fx: Int = Color.WHITE, particles: Int = 0): Pal {
        val g = grads[theme.coerceIn(0, grads.size - 1)]
        return Pal(
            Color.parseColor(g.first), Color.parseColor(g.second),
            Color.BLACK, 90, Color.WHITE, Color.parseColor("#A8B1CE"), accent, fx, particles
        )
    }

    fun render(c: Context, w: Int, h: Int, radius: Float, stroke: Float, pal: Pal): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = RectF(stroke / 2, stroke / 2, w - stroke / 2, h - stroke / 2)
        p.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), pal.top, pal.bot, Shader.TileMode.CLAMP)
        cv.drawRoundRect(r, radius, radius, p)
        // мягкий блик сверху
        p.shader = LinearGradient(0f, 0f, 0f, h * 0.55f, Color.argb(34, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        cv.drawRoundRect(r, radius, radius, p)
        p.shader = null
        drawFx(cv, w, h, radius, stroke, pal)
        p.style = Paint.Style.STROKE
        p.strokeWidth = stroke
        p.color = Color.argb(51, 255, 255, 255)
        cv.drawRoundRect(r, radius, radius, p)
        return bmp
    }

    // Эффекты темы (на виджете они неподвижные): 0 снег, 1 неон-полосы, 2 искры, 3 цифры
    private fun drawFx(cv: Canvas, w: Int, h: Int, radius: Float, stroke: Float, pal: Pal) {
        val rnd = Random(7)
        val u = stroke / 1.5f   // примерно dp
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.fx }
        cv.save()
        cv.clipPath(android.graphics.Path().apply {
            addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, android.graphics.Path.Direction.CW)
        })
        repeat(if (pal.particles == 1) 22 else 45) {
            val x = rnd.nextFloat() * w
            val y = rnd.nextFloat() * h
            val r = rnd.nextFloat() * 2.5f + 1f
            p.alpha = (50 + r * 40).toInt()
            when (pal.particles) {
                1 -> { p.strokeWidth = u * 1.5f; cv.drawLine(x, y, x - 6 * u, y + 18 * u, p) }
                3 -> { p.textSize = (8 + r * 3) * u; cv.drawText(if (r > 2f) "1" else "0", x, y, p) }
                else -> cv.drawCircle(x, y, r * u, p)
            }
        }
        cv.restore()
    }

    fun emoji(s: String): String {
        val t = s.lowercase()
        return when {
            t.contains("окно") -> "☕"
            t.contains("математ") || t.contains("геометр") || t.contains("алгебр") || t.contains("куб") -> "📐"
            t.contains("русск") || t.contains("литер") -> "📖"
            t.contains("англ") -> "🔤"
            t.contains("физ-ра") || t.contains("физкульт") -> "🏃"
            t.contains("физик") -> "⚡"
            t.contains("хим") -> "🧪"
            t.contains("биолог") -> "🧬"
            t.contains("истор") || t.contains("общест") -> "🏛"
            t.contains("географ") -> "🌍"
            t.contains("информ") -> "💻"
            t.contains("обзр") -> "🛡"
            t.contains("труд") -> "🔧"
            t.contains("проект") || t.contains("горизонт") -> "🎯"
            t.contains("разговор") || t.contains("ком. мир") -> "💬"
            t.contains("🎉") -> "🎉"
            else -> "📚"
        }
    }

    private val short = listOf("", "Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

    fun wstate(now: LocalDateTime, st: Schedule.State): WState {
        val dow = now.dayOfWeek.value
        val ups = ArrayList<Pair<String, String>>()

        fun addDay(d: Int, from: Int, withDay: Boolean) {
            val l = Schedule.days[d] ?: return
            for (j in from until l.size) {
                if (ups.size >= 3) break
                if (l[j].isEmpty()) continue
                val t = Schedule.hm(Schedule.slots[j].first)
                ups.add(l[j] to (if (withDay) "${short[d]} $t" else t))
            }
        }

        // Сегодня уже идёт или скоро начнётся урок
        if (dow in 1..5 && st.countdownTo != null) {
            val l = Schedule.days[dow]!!
            val m = st.countdownTo.hour * 60 + st.countdownTo.minute
            return if (st.cur >= 0) {
                val (s, e) = Schedule.slots[st.cur]
                addDay(dow, st.cur + 1, false)
                WState(
                    "${st.cur + 1} урок", st.subj, st.title,
                    "${Schedule.hm(s)}–${Schedule.hm(e)}", "ещё %s", ups,
                    now.toLocalDate().atTime(s / 60, s % 60), "идёт %s"
                )
            } else {
                val i = Schedule.slots.indexOfFirst { it.first == m }.let { if (it < 0) 0 else it }
                addDay(dow, i + 1, false)
                val name = l.getOrElse(i) { "" }
                val brk = if (i > 0 && !st.kicker.startsWith("До начала")) Schedule.slots[i - 1].second else -1
                WState(
                    st.kicker, st.subj, if (name.isEmpty()) st.title else name,
                    "в ${Schedule.hm(m)}", "ещё %s", ups,
                    if (brk >= 0) now.toLocalDate().atTime(brk / 60, brk % 60) else null, "перемена %s"
                )
            }
        }

        // Уроки закончились или выходной: показываем следующий учебный день
        val nd = if (dow >= 5) 1 else dow + 1
        addDay(nd, 0, true)
        return WState(st.kicker, st.subj, st.title, "", "", ups)
    }
}
