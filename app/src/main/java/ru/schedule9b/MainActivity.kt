package ru.schedule9b

import android.app.Activity
import android.app.AlertDialog
import android.widget.CheckBox
import android.widget.EditText
import android.widget.RadioButton
import android.widget.RadioGroup
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.Duration
import java.time.LocalDateTime

class MainActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private var sel = 1
    private var drawnKey = ""
    private lateinit var kickerV: TextView
    private lateinit var titleV: TextView
    private lateinit var cdV: TextView
    private lateinit var nextV: TextView
    private lateinit var chips: LinearLayout
    private lateinit var listBox: LinearLayout

    private val BG = Color.parseColor("#0D1220")
    private val CARD = Color.parseColor("#14213D")
    private val ROW = Color.parseColor("#171E33")
    private val CHIP = Color.parseColor("#222B47")
    private val MUTED = Color.parseColor("#98A2C0")
    private val SOFT = Color.parseColor("#C9D0E6")
    private val YEL = Color.parseColor("#FFD23F")
    private val SH = listOf("", "Пн", "Вт", "Ср", "Чт", "Пт", "Сб")
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun shape(color: Int, r: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(r).toFloat()
    }

    private fun tv(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = BG
        val today = LocalDateTime.now().dayOfWeek.value
        sel = if (today in 1..6) today else 1

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(24))
        }

        val head = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(CARD, 24)
            setPadding(dp(20), dp(18), dp(20), dp(18))
        }
        kickerV = tv("", 13f, MUTED)
        val mid = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        titleV = tv("", 24f, Color.WHITE, true)
        cdV = tv("", 34f, YEL, true)
        mid.addView(titleV, LinearLayout.LayoutParams(0, WRAP, 1f))
        mid.addView(cdV)
        nextV = tv("", 14f, SOFT).apply { setPadding(0, dp(12), 0, 0) }
        head.addView(kickerV)
        head.addView(mid)
        head.addView(nextV)
        col.addView(head)
        col.addView(tv("⚙ Настройки", 15f, SOFT, true).apply {
            gravity = Gravity.CENTER
            background = shape(CHIP, 12)
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { settings() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(12) })

        chips = LinearLayout(this).apply { setPadding(0, dp(16), 0, dp(12)) }
        col.addView(chips)
        listBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(ROW, 18)
        }
        col.addView(listBox)

        setContentView(ScrollView(this).apply {
            setBackgroundColor(BG)
            addView(col)
        })
        drawChips()
    }

    override fun onResume() {
        super.onResume()
        ScheduleWidget.refresh(this)
        handler.post(object : Runnable {
            override fun run() {
                update()
                handler.postDelayed(this, 1000)
            }
        })
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacksAndMessages(null)
    }

    private fun fmt(sec: Long): String {
        val s = maxOf(0L, sec)
        val h = s / 3600
        val m = s % 3600 / 60
        val c = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, c) else "%d:%02d".format(m, c)
    }

    private fun drawChips() {
        chips.removeAllViews()
        for (d in 1..6) {
            val on = d == sel
            val t = tv(SH[d], 14f, if (on) CARD else MUTED, true).apply {
                gravity = Gravity.CENTER
                background = shape(if (on) Color.WHITE else CHIP, 12)
                setOnClickListener { sel = d; drawChips(); drawnKey = ""; update() }
            }
            chips.addView(t, LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                setMargins(dp(3), 0, dp(3), 0)
            })
        }
    }

    private fun changed() {
        drawnKey = ""
        update()
        ScheduleWidget.refresh(this)
    }

    private fun settings() {
        val p = Prefs(this)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        fun check(label: String, on: Boolean, save: (Boolean) -> Unit) = box.addView(CheckBox(this).apply {
            text = label
            isChecked = on
            setOnCheckedChangeListener { _, v -> save(v); changed() }
        })
        fun choice(label: String, items: List<String>, sel: Int, save: (Int) -> Unit) {
            box.addView(tv(label, 14f, MUTED, true).apply { setPadding(0, dp(12), 0, 0) })
            val g = RadioGroup(this)
            items.forEachIndexed { i, s ->
                g.addView(RadioButton(this).apply { text = s; id = i + 1 })
            }
            g.check(sel + 1)
            g.setOnCheckedChangeListener { _, id -> save(id - 1); changed() }
            box.addView(g)
        }
        check("Записывать ДЗ (нажми на урок)", p.writeHw) { p.writeHw = it }
        check("Показывать ДЗ в виджете", p.showHw) { p.showHw = it }
        choice("Цвет виджета", listOf("Синий", "Чёрный", "Фиолетовый", "Зелёный"), p.color) { p.color = it }
        choice("Размер текста", listOf("Мелкий", "Обычный", "Крупный"), p.size) { p.size = it }
        AlertDialog.Builder(this).setTitle("Настройки")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Готово", null).show()
    }

    private fun editHw(subject: String) {
        val p = Prefs(this)
        val input = EditText(this).apply { setText(p.hw(subject)) }
        AlertDialog.Builder(this).setTitle("ДЗ: $subject").setView(input)
            .setPositiveButton("Сохранить") { _, _ -> p.setHw(subject, input.text.toString()); changed() }
            .setNeutralButton("Удалить") { _, _ -> p.setHw(subject, ""); changed() }
            .setNegativeButton("Отмена", null).show()
    }

    private fun update() {
        val now = LocalDateTime.now()
        val st = Schedule.compute(now)
        kickerV.text = st.kicker
        titleV.text = st.title
        nextV.text = st.next
        nextV.visibility = if (st.next.isEmpty()) View.GONE else View.VISIBLE
        if (st.countdownTo != null) {
            cdV.visibility = View.VISIBLE
            cdV.text = fmt(Duration.between(now, st.countdownTo).seconds)
        } else cdV.visibility = View.GONE

        val key = "$sel|${st.cur}|${st.title}"
        if (key != drawnKey) {
            drawnKey = key
            drawList(now, st.cur)
        }
    }

    private fun drawList(now: LocalDateTime, cur: Int) {
        listBox.removeAllViews()
        if (sel == 6) {
            listBox.addView(tv("Суббота — Казарла 😄\nУроков нет", 16f, MUTED).apply {
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(32), dp(16), dp(32))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP))
            return
        }
        val l = Schedule.days[sel]!!
        val isToday = sel == now.dayOfWeek.value
        val nowMin = now.hour * 60 + now.minute
        for (i in l.indices) {
            val (s, e) = Schedule.slots[i]
            val current = isToday && i == cur
            val past = isToday && !current && nowMin >= e
            val fg = if (current) CARD else Color.WHITE
            val row = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(12), dp(16), dp(12))
                if (current) background = shape(YEL, 18)
                alpha = if (past) 0.45f else 1f
            }
            row.addView(tv("${i + 1}", 14f, if (current) CARD else MUTED, true),
                LinearLayout.LayoutParams(dp(28), WRAP))
            val prefs = Prefs(this)
            val name = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            name.addView(tv(if (l[i].isEmpty()) "окно" else l[i], 16f, fg, true))
            if (prefs.writeHw && l[i].isNotEmpty()) {
                val hw = prefs.hw(l[i])
                if (hw.isNotEmpty()) name.addView(tv("ДЗ: $hw", 13f, if (current) CARD else SOFT))
                row.setOnClickListener { editHw(l[i]) }
            }
            row.addView(name, LinearLayout.LayoutParams(0, WRAP, 1f))
            row.addView(tv("${Schedule.hm(s)}–${Schedule.hm(e)}", 13f, if (current) CARD else MUTED))
            listBox.addView(row)
        }
    }
}
