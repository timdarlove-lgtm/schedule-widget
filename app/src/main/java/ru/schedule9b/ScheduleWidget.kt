package ru.schedule9b

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min

class ScheduleWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refresh(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) {
        refresh(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_REFRESH,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> refresh(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "ru.schedule9b.REFRESH"

        fun refreshIntent(context: Context): PendingIntent {
            val i = Intent(context, ScheduleWidget::class.java).setAction(ACTION_REFRESH)
            return PendingIntent.getBroadcast(
                context, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        /** Собирает вид виджета нужного размера (в пикселях). */
        fun build(c: Context, w: Int, h: Int, scale: Float, now: LocalDateTime, st: Schedule.State): RemoteViews {
            val prefs = Prefs(c)
            val ws = Look.wstate(now, st)
            val pal = Look.pal(Cfg.theme(c), Cfg.accent(c), Cfg.fx(c), Cfg.particles(c))
            val d = c.resources.displayMetrics.density
            val idx = prefs.theme.coerceIn(0, Themes.list.size - 1)
            // у первых пяти тем свои цветные частицы, у остальных белые, их красит код
            val layout = if (idx <= 4) listOf(R.layout.widget_0, R.layout.widget_1, R.layout.widget_2, R.layout.widget_3, R.layout.widget_4)[idx]
            else when (Cfg.particles(c)) { 1 -> R.layout.widget_5; 2 -> R.layout.widget_6; 3 -> R.layout.widget_7; else -> R.layout.widget_0 }
            val rv = RemoteViews(c.packageName, layout)

            rv.setImageViewBitmap(R.id.bg, Look.render(c, w, h, Cfg.radius(c) * d * scale, max(2f, 1.5f * d * scale), pal))
            // Падающие частицы темы: покадровая анимация крутится прямо в лаунчере
            // частицы подгружаются только если включены (иначе лаунчер не тратит память)
            // цветок и глаз из символов, отключается в настройках
            rv.setInt(R.id.card, "setBackgroundResource", if (prefs.clearPanel) 0 else R.drawable.card)
            // на виджете только то, что выбрано: цветок или глаз
            fun show(stub: Int, view: Int, on: Boolean) {
                val vis = if (on) View.VISIBLE else View.GONE
                rv.setViewVisibility(stub, vis)
                rv.setViewVisibility(view, vis)
            }
            show(R.id.flowerstub, R.id.art_flower, prefs.art == 1)
            show(R.id.eyestub, R.id.art_eye, prefs.art == 2)
            if (prefs.snow) {
                rv.setViewVisibility(R.id.fxstub, View.VISIBLE)
                if (idx > 4 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                    rv.setColorStateList(R.id.fx, "setIndeterminateTintList", android.content.res.ColorStateList.valueOf(Cfg.fx(c)))
            }

            val k = listOf(0.85f, 1f, 1.1f)[prefs.size.coerceIn(0, 2)]
            fun txt(id: Int, s: String, sp: Float, color: Int) {
                rv.setTextViewText(id, s)
                rv.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sp * k)
                rv.setTextColor(id, color)
            }
            // длинное слово заголовка должно помещаться целиком
            val availDp = w / (d * scale) - 54f - 38f
            val longest = st.title.split(" ", "/").maxOfOrNull { it.length } ?: 1
            val titleSp = (availDp / (0.62f * k * max(longest, 1))).coerceIn(13f, 22f)

            // иконка предмета (та же, что в приложении)
            val kind = when {
                st.title == "Окно" -> "coffee"
                st.subj.isNotEmpty() -> Icons.forSubject(st.subj)
                else -> null
            }
            if (kind != null) {
                val bmp = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
                IconDrawable(kind, pal.accent).apply { setBounds(0, 0, 96, 96); draw(android.graphics.Canvas(bmp)) }
                rv.setImageViewBitmap(R.id.icon, bmp)
                rv.setViewVisibility(R.id.icon, View.VISIBLE)
            } else rv.setViewVisibility(R.id.icon, View.GONE)

            txt(R.id.kicker, st.kicker, 11f, pal.muted)
            txt(R.id.title, st.title, titleSp, pal.text)
            txt(R.id.next, st.next, 12f, Color.parseColor("#C9D0E6"))
            rv.setViewVisibility(R.id.next, if (st.next.isEmpty()) View.GONE else View.VISIBLE)

            if (st.countdownTo != null) {
                val ms = Duration.between(now, st.countdownTo).toMillis()
                rv.setViewVisibility(R.id.cd, View.VISIBLE)
                rv.setTextColor(R.id.cd, pal.accent)
                rv.setTextViewTextSize(R.id.cd, TypedValue.COMPLEX_UNIT_SP, 34f * k)
                rv.setChronometerCountDown(R.id.cd, true)
                rv.setChronometer(R.id.cd, SystemClock.elapsedRealtime() + ms, null, true)
            } else {
                rv.setViewVisibility(R.id.cd, View.GONE)
            }

            val hw = if (prefs.showHw && st.subj.isNotEmpty()) prefs.hw(st.subj) else ""
            if (hw.isEmpty()) {
                rv.setViewVisibility(R.id.hw, View.GONE)
            } else {
                txt(R.id.hw, "ДЗ: $hw", 11f, pal.accent)
                rv.setViewVisibility(R.id.hw, View.VISIBLE)
            }

            // Кнопка ИИ
            val games = Intent(c, AskActivity::class.java)
            rv.setOnClickPendingIntent(R.id.games, PendingIntent.getActivity(
                c, 2, games, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))

            // Нажатие на виджет — обновить вручную
            rv.setOnClickPendingIntent(R.id.root, refreshIntent(c))
            return rv
        }

        fun refresh(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, ScheduleWidget::class.java))
            if (ids.isEmpty()) return

            val now = LocalDateTime.now()
            Schedule.load(context)
            val st = Schedule.compute(now)
            val d = context.resources.displayMetrics.density
            val land = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

            for (id in ids) {
                val o = mgr.getAppWidgetOptions(id)
                var wDp = o.getInt(
                    if (land) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0
                )
                var hDp = o.getInt(
                    if (land) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0
                )
                if (wDp <= 0) wDp = 320
                if (hDp <= 0) hDp = 150
                val s = min(1f, 1100f / max(wDp * d, hDp * d))
                val w = max(100, (wDp * d * s).toInt())
                val h = max(60, (hDp * d * s).toInt())
                mgr.updateAppWidget(id, PhotoWidget.build(context, w, h, s, now, st))
            }

            // Следующее обновление — в момент смены урока/перемены
            val at = st.changeAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() + 1000
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            // Точный будильник, иначе Android задерживает его и таймер уходит в минус
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
                // самый надёжный тип будильника: прошивки его почти не задерживают
                am.setAlarmClock(AlarmManager.AlarmClockInfo(at, null), refreshIntent(context))
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, refreshIntent(context))
            }
        }
    }
}
