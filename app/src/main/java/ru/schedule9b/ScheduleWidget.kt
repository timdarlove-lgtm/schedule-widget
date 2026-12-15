package ru.schedule9b

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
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

        private fun refreshIntent(context: Context): PendingIntent {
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
            val rv = RemoteViews(c.packageName, R.layout.widget)

            rv.setImageViewBitmap(R.id.bg, Look.render(c, w, h, Cfg.radius(c) * d * scale, max(2f, 1.5f * d * scale), pal))
            rv.setInt(R.id.panel, "setColorFilter", pal.panel)
            rv.setInt(R.id.panel, "setImageAlpha", pal.panelAlpha)

            val k = listOf(0.85f, 1f, 1.1f)[prefs.size.coerceIn(0, 2)]
            fun txt(id: Int, s: String, sp: Float, color: Int) {
                rv.setTextViewText(id, s)
                rv.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sp * k)
                rv.setTextColor(id, color)
            }

            // Подбираем размер, чтобы длинное слово («Вероятность») помещалось целиком
            val wDp = w / (d * scale)
            val leftW = (wDp - 38f) * 1.25f / 2.25f - 44f
            val rightW = (wDp - 38f) / 2.25f - 20f - 24f
            fun fit(text: String, avail: Float, maxSp: Float, minSp: Float, byWord: Boolean): Float {
                val len = if (byWord) (text.split(" ", "/").maxOfOrNull { it.length } ?: 1) else text.length
                return (avail / (0.66f * k * max(len, 1))).coerceIn(minSp, maxSp)
            }

            txt(R.id.kicker, ws.kicker, 10f, pal.muted)
            txt(R.id.icon, Look.emoji(if (ws.subj.isNotEmpty()) ws.subj else ws.title), 20f, pal.text)
            txt(R.id.title, ws.title, fit(ws.title, leftW, 18f, 11f, true), pal.text)
            txt(R.id.time, ws.range, 20f, pal.text)
            rv.setViewVisibility(R.id.time, if (ws.range.isEmpty()) View.GONE else View.VISIBLE)

            if (st.countdownTo != null && ws.cdFmt.isNotEmpty()) {
                val ms = Duration.between(now, st.countdownTo).toMillis()
                rv.setViewVisibility(R.id.cd, View.VISIBLE)
                rv.setTextColor(R.id.cd, pal.accent)
                rv.setTextViewTextSize(R.id.cd, TypedValue.COMPLEX_UNIT_SP, 12f * k)
                rv.setChronometerCountDown(R.id.cd, true)
                rv.setChronometer(R.id.cd, SystemClock.elapsedRealtime() + ms, ws.cdFmt, true)
            } else {
                rv.setViewVisibility(R.id.cd, View.GONE)
            }

            if (ws.startedAt != null && st.countdownTo != null && ws.elFmt.isNotEmpty()) {
                val el = Duration.between(ws.startedAt, now).toMillis().coerceAtLeast(0)
                rv.setViewVisibility(R.id.el, View.VISIBLE)
                rv.setTextColor(R.id.el, pal.muted)
                rv.setTextViewTextSize(R.id.el, TypedValue.COMPLEX_UNIT_SP, 12f * k)
                rv.setChronometerCountDown(R.id.el, false)
                rv.setChronometer(R.id.el, SystemClock.elapsedRealtime() - el, ws.elFmt, true)
            } else {
                rv.setViewVisibility(R.id.el, View.GONE)
            }

            val hw = if (prefs.showHw && ws.subj.isNotEmpty()) prefs.hw(ws.subj) else ""
            if (hw.isEmpty()) {
                rv.setViewVisibility(R.id.hw, View.GONE)
            } else {
                txt(R.id.hw, "ДЗ: $hw", 11f, pal.muted)
                rv.setViewVisibility(R.id.hw, View.VISIBLE)
            }

            txt(R.id.rh, "ДАЛЬШЕ", 10f, pal.muted)
            val rows = listOf(
                listOf(R.id.r1, R.id.r1i, R.id.r1n, R.id.r1t),
                listOf(R.id.r2, R.id.r2i, R.id.r2n, R.id.r2t),
                listOf(R.id.r3, R.id.r3i, R.id.r3n, R.id.r3t)
            )
            val items = if (ws.ups.isEmpty()) listOf("Больше уроков нет" to "") else ws.ups
            rows.forEachIndexed { i, ids ->
                val u = items.getOrNull(i)
                if (u == null) {
                    rv.setViewVisibility(ids[0], View.INVISIBLE)
                } else {
                    rv.setViewVisibility(ids[0], View.VISIBLE)
                    txt(ids[1], Look.emoji(u.first), 15f, pal.text)
                    txt(ids[2], u.first, fit(u.first, rightW, 13f, 10f, false), pal.text)
                    txt(ids[3], u.second, 11f, pal.muted)
                }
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
                mgr.updateAppWidget(id, build(context, w, h, s, now, st))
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
