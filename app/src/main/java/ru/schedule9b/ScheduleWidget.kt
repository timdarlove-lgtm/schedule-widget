package ru.schedule9b

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId

class ScheduleWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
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

        fun refresh(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, ScheduleWidget::class.java))
            if (ids.isEmpty()) return

            val now = LocalDateTime.now()
            val st = Schedule.compute(now)
            val rv = RemoteViews(context.packageName, R.layout.widget)

            rv.setTextViewText(R.id.kicker, st.kicker)
            rv.setTextViewText(R.id.title, st.title)
            rv.setTextViewText(R.id.next, st.next)

            if (st.countdownTo != null) {
                val ms = Duration.between(now, st.countdownTo).toMillis()
                rv.setViewVisibility(R.id.cd, View.VISIBLE)
                rv.setChronometerCountDown(R.id.cd, true)
                rv.setChronometer(R.id.cd, SystemClock.elapsedRealtime() + ms, null, true)
            } else {
                rv.setViewVisibility(R.id.cd, View.GONE)
            }

            // Нажатие на виджет — обновить вручную
            rv.setOnClickPendingIntent(R.id.root, refreshIntent(context))
            mgr.updateAppWidget(ids, rv)

            // Следующее обновление — в момент смены урока/перемены
            val at = st.changeAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() + 1000
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, refreshIntent(context))
        }
    }
}
