package ru.schedule9b

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.io.File
import java.time.Duration
import java.time.LocalDateTime
import kotlin.math.max
import kotlin.math.min

/**
 * Виджет «Расписание с фото»: фон — своё фото, слева урок и живые часы с секундами,
 * справа панель «Дальше» с ближайшими уроками.
 */
class PhotoWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ScheduleWidget.refresh(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: android.os.Bundle) {
        ScheduleWidget.refresh(context)
    }

    companion object {
        fun photoFile(c: Context) = File(c.filesDir, "widget_photo.jpg")

        fun hasPhoto(c: Context) = photoFile(c).exists()

        /** Фото сохраняется в приложении (до 1100 px), чтобы виджет не зависел от галереи. */
        fun savePhoto(c: Context, uri: Uri) {
            val bmp = Ocr.loadBitmap(c, uri, 1100)
            photoFile(c).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        }

        fun removePhoto(c: Context) {
            photoFile(c).delete()
        }

        private fun background(c: Context, w: Int, h: Int, radius: Float, stroke: Float, pal: Pal): Bitmap {
            val f = photoFile(c)
            val photo = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
            if (photo == null) return Look.render(c, w, h, radius, stroke, pal)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val cv = Canvas(bmp)
            val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
            cv.clipPath(Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) })
            val sc = max(w.toFloat() / photo.width, h.toFloat() / photo.height)
            val m = Matrix().apply {
                postScale(sc, sc)
                postTranslate((w - photo.width * sc) / 2f, (h - photo.height * sc) / 2f)
            }
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            cv.drawBitmap(photo, m, p)
            // затемнение, чтобы белый текст читался на любом фото
            p.shader = LinearGradient(
                0f, 0f, w.toFloat(), 0f,
                intArrayOf(0xB0000000.toInt(), 0x55000000, 0x99000000.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
            )
            cv.drawRect(rect, p)
            p.shader = null
            p.style = Paint.Style.STROKE
            p.strokeWidth = stroke
            p.color = Color.argb(70, 255, 255, 255)
            cv.drawRoundRect(RectF(stroke / 2, stroke / 2, w - stroke / 2, h - stroke / 2), radius, radius, p)
            photo.recycle()
            return bmp
        }

        private fun iconBitmap(kind: String, color: Int, size: Int, tile: Boolean): Bitmap {
            val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val cv = Canvas(b)
            var pad = 0
            if (tile) {
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                p.color = Color.argb(64, 255, 255, 255)
                cv.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), size * 0.24f, size * 0.24f, p)
                pad = (size * 0.2f).toInt()
            }
            IconDrawable(kind, color).apply { setBounds(pad, pad, size - pad, size - pad); draw(cv) }
            return b
        }

        fun build(c: Context, w: Int, h: Int, scale: Float, now: LocalDateTime, st: Schedule.State): RemoteViews {
            val prefs = Prefs(c)
            val pal = Look.pal(Cfg.theme(c), Cfg.accent(c), Cfg.fx(c), Cfg.particles(c))
            val d = c.resources.displayMetrics.density
            val k = listOf(0.85f, 1f, 1.1f)[prefs.size.coerceIn(0, 2)]
            val idx = prefs.theme.coerceIn(0, Themes.list.size - 1)
            // у первых пяти тем свои цветные частицы, у остальных белые, их красит код
            val layouts = listOf(
                R.layout.widget_photo_0, R.layout.widget_photo_1, R.layout.widget_photo_2, R.layout.widget_photo_3,
                R.layout.widget_photo_4, R.layout.widget_photo_5, R.layout.widget_photo_6, R.layout.widget_photo_7
            )
            val layout = if (idx <= 4) layouts[idx]
            else when (Cfg.particles(c)) { 1 -> layouts[5]; 2 -> layouts[6]; 3 -> layouts[7]; else -> layouts[0] }
            val rv = RemoteViews(c.packageName, layout)
            // цветок и глаз из символов, отключается в настройках
            rv.setInt(R.id.panel, "setBackgroundResource", if (prefs.clearPanel) 0 else R.drawable.photo_panel)
            // на виджете только то, что выбрано: цветок или глаз
            fun show(stub: Int, view: Int, on: Boolean) {
                val vis = if (on) android.view.View.VISIBLE else android.view.View.GONE
                rv.setViewVisibility(stub, vis)
                rv.setViewVisibility(view, vis)
            }
            show(R.id.flowerstub, R.id.art_flower, prefs.art == 1)
            show(R.id.eyestub, R.id.art_eye, prefs.art == 2)
            if (prefs.snow) {
                rv.setViewVisibility(R.id.fxstub, View.VISIBLE)
                if (idx > 4 && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S)
                    rv.setColorStateList(R.id.fx, "setIndeterminateTintList", android.content.res.ColorStateList.valueOf(Cfg.fx(c)))
            }
            val radius = Cfg.radius(c) * d * scale
            val bg = background(c, w, h, radius, max(2f, 1.5f * d * scale), pal)
            Decor.draw(c, bg, radius)
            rv.setImageViewBitmap(R.id.bg, bg)

            fun txt(id: Int, s: String, sp: Float, color: Int) {
                rv.setTextViewText(id, s)
                rv.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sp * k)
                rv.setTextColor(id, color)
            }

            val wDp = w / (d * scale)
            val leftDp = wDp * 0.55f - 30f
            val ws = Look.wstate(now, st)

            // Точный промежуток: сколько длится урок, окно или перемена
            val slots = Schedule.slots
            var span = ""
            var durMin = 0
            var label = st.kicker.uppercase()
            var untilText = st.kicker
            val cd = st.countdownTo
            if (st.cur >= 0) {
                val (s0, e0) = slots[st.cur]
                span = "${Schedule.hm(s0)}–${Schedule.hm(e0)}"
                durMin = e0 - s0
                label = if (st.subj.isEmpty()) "ОКНО" else "ИДЁТ ${st.cur + 1} УРОК"
                untilText = if (st.subj.isEmpty()) "до конца окна" else "до конца урока"
            } else if (cd != null && st.kicker.startsWith("Перемена")) {
                val startMin = cd.hour * 60 + cd.minute
                val j = slots.indexOfFirst { it.first == startMin }
                if (j > 0) {
                    val prevEnd = slots[j - 1].second
                    span = "${Schedule.hm(prevEnd)}–${Schedule.hm(startMin)}"
                    durMin = startMin - prevEnd
                }
                label = "ПЕРЕМЕНА"
                untilText = "до конца перемены"
            } else if (cd != null && st.kicker.startsWith("До начала")) {
                val startMin = cd.hour * 60 + cd.minute
                val j = slots.indexOfFirst { it.first == startMin }
                if (j >= 0) {
                    span = "${Schedule.hm(slots[j].first)}–${Schedule.hm(slots[j].second)}"
                    durMin = slots[j].second - slots[j].first
                }
                label = "ДО НАЧАЛА УРОКОВ"
                untilText = "до начала уроков"
            }
            if (durMin > 0) label += " · $durMin МИН"
            if (span.isNotEmpty()) untilText += " · $span"
            txt(R.id.kicker, label, 11f, Color.argb(204, 255, 255, 255))

            val name = if (st.subj.isNotEmpty()) st.subj else st.title
            val kind = when {
                name == "Окно" -> "coffee"
                st.subj.isNotEmpty() -> Icons.forSubject(st.subj)
                else -> null
            }
            if (kind != null) {
                rv.setImageViewBitmap(R.id.icon, iconBitmap(kind, Color.WHITE, 96, true))
                rv.setViewVisibility(R.id.icon, View.VISIBLE)
            } else rv.setViewVisibility(R.id.icon, View.GONE)
            val longest = name.split(" ", "/", "-").maxOfOrNull { it.length } ?: 1
            val titleSp = ((leftDp - 50f) / (0.62f * k * max(longest, 1))).coerceIn(12f, 20f)
            txt(R.id.title, name, titleSp, Color.WHITE)

            txt(R.id.day, untilText, 14f, Color.argb(230, 255, 255, 255))
            if (cd != null) {
                // крупный обратный отсчёт: сколько осталось до конца урока или перемены
                val ms = Duration.between(now, cd).toMillis()
                val cdSp = (leftDp / (0.62f * k * 5.5f)).coerceIn(24f, 42f)
                rv.setViewVisibility(R.id.cd, View.VISIBLE)
                rv.setTextColor(R.id.cd, Color.WHITE)
                rv.setTextViewTextSize(R.id.cd, TypedValue.COMPLEX_UNIT_SP, cdSp * k)
                rv.setChronometerCountDown(R.id.cd, true)
                rv.setChronometer(R.id.cd, SystemClock.elapsedRealtime() + ms, null, true)
            } else rv.setViewVisibility(R.id.cd, View.GONE)

            // правая панель: ближайшие уроки
            val rows = listOf(Triple(R.id.row1, R.id.ic1, R.id.nm1), Triple(R.id.row2, R.id.ic2, R.id.nm2), Triple(R.id.row3, R.id.ic3, R.id.nm3))
            val times = listOf(R.id.tm1, R.id.tm2, R.id.tm3)
            if (ws.ups.isEmpty()) rv.setViewVisibility(R.id.panel, View.GONE)
            else {
                rv.setViewVisibility(R.id.panel, View.VISIBLE)
                rv.setTextViewTextSize(R.id.panelTitle, TypedValue.COMPLEX_UNIT_SP, 10f * k)
                for (i in rows.indices) {
                    val (row, ic, nm) = rows[i]
                    if (i < ws.ups.size) {
                        val (lesson, time) = ws.ups[i]
                        rv.setViewVisibility(row, View.VISIBLE)
                        rv.setImageViewBitmap(ic, iconBitmap(Icons.forSubject(lesson), Color.WHITE, 64, false))
                        rv.setTextViewText(nm, lesson)
                        rv.setTextViewTextSize(nm, TypedValue.COMPLEX_UNIT_SP, 14f * k)
                        rv.setTextViewText(times[i], time)
                        rv.setTextViewTextSize(times[i], TypedValue.COMPLEX_UNIT_SP, 11f * k)
                    } else rv.setViewVisibility(row, View.INVISIBLE)
                }
            }
            rv.setOnClickPendingIntent(R.id.root, ScheduleWidget.refreshIntent(c))
            rv.setOnClickPendingIntent(
                R.id.ai,
                android.app.PendingIntent.getActivity(
                    c, 1, android.content.Intent(c, AskActivity::class.java),
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                )
            )
            return rv
        }
    }
}
