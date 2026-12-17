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

    private val BG by lazy { Themes.current(this).bg }
    private val CARD by lazy { Themes.current(this).card }
    private val ROW by lazy { Themes.current(this).row }
    private val CHIP by lazy { Themes.current(this).chip }
    private val MUTED = Color.parseColor("#98A2C0")
    private val SOFT = Color.parseColor("#C9D0E6")
    private val YEL by lazy { Themes.current(this).accent }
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
        col.addView(tv("🤖 Спросить ИИ", 15f, SOFT, true).apply {
            gravity = Gravity.CENTER
            background = shape(CHIP, 12)
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { startActivity(android.content.Intent(context, AskActivity::class.java)) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(12) })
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

        val root = android.widget.FrameLayout(this)
        root.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Themes.current(this).top, BG))
        snowView = SnowView(this).apply { visibility = if (Prefs(context).snow) View.VISIBLE else View.GONE }
        root.addView(snowView)
        root.addView(ScrollView(this).apply {
            addView(col)
        })
        col.addView(cameraButton(), 0, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP)
            .apply { bottomMargin = dp(8) })
        // Вкладки: 1 — расписание, 2 — оценки (пока в разработке)
        val th = Themes.current(this)
        val sched = (0 until col.childCount).map { col.getChildAt(it) }
        val grades = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(CARD, 24)
            setPadding(dp(20), dp(28), dp(20), dp(28))
            gravity = Gravity.CENTER_HORIZONTAL
            visibility = View.GONE
        }
        grades.addView(tv("📊", 44f, Color.WHITE).apply { gravity = Gravity.CENTER })
        grades.addView(tv("Оценки", 24f, Color.WHITE, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) })
        grades.addView(tv("В разработке 🚧", 16f, YEL, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(6), 0, 0) })
        grades.addView(tv("Здесь появятся оценки и средний балл по предметам. Подключение к школьному электронному дневнику готовится.",
            14f, MUTED).apply { gravity = Gravity.CENTER; setPadding(0, dp(14), 0, 0) })
        col.addView(grades)
        val t1 = tv("📅 Расписание", 15f, SOFT, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(12)) }
        val t2 = tv("📊 Оценки", 15f, SOFT, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(12)) }
        fun select(i: Int) {
            sched.forEach { it.visibility = if (i == 0) View.VISIBLE else View.GONE }
            grades.visibility = if (i == 1) View.VISIBLE else View.GONE
            t1.background = shape(if (i == 0) th.accent else CHIP, 14); t1.setTextColor(if (i == 0) th.card else SOFT)
            t2.background = shape(if (i == 1) th.accent else CHIP, 14); t2.setTextColor(if (i == 1) th.card else SOFT)
        }
        t1.setOnClickListener { select(0) }
        t2.setOnClickListener { select(1) }
        val tabs = LinearLayout(this)
        tabs.addView(t1, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(6) })
        tabs.addView(t2, LinearLayout.LayoutParams(0, WRAP, 1f))
        col.addView(tabs, 0, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { bottomMargin = dp(12) })
        select(0)
        setContentView(root)
        drawChips()
        if (intent.getBooleanExtra("settings", false)) {
            intent.removeExtra("settings")
            settings()
        }
    }

    override fun onResume() {
        super.onResume()
        drawnKey = ""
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

    private lateinit var snowView: SnowView

    private fun changed() {
        snowView.visibility = if (Prefs(this).snow) View.VISIBLE else View.GONE
        drawnKey = ""
        update()
        ScheduleWidget.refresh(this)
    }

    private var cameraLabel: View? = null

    // кружок камеры: нажатие выдвигает подпись, повторное убирает
    private fun cameraButton(): LinearLayout {
        val label = tv("Сфоткать домашнее задание", 14f, CARD, true).apply {
            background = shape(Color.WHITE, 22)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            visibility = View.GONE
            setOnClickListener {
                visibility = View.GONE
                startActivity(android.content.Intent(context, ScanActivity::class.java).putExtra("mode", "hw"))
            }
        }
        cameraLabel = label
        val circle = android.widget.ImageButton(this).apply {
            setImageResource(R.drawable.ic_camera)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            setPadding(dp(11), dp(11), dp(11), dp(11))
            contentDescription = "Сфоткать домашнее задание"
            background = shape(YEL, 22)
            setOnClickListener {
                if (label.visibility == View.VISIBLE) label.visibility = View.GONE else {
                    label.visibility = View.VISIBLE
                    label.translationX = dp(50).toFloat()
                    label.alpha = 0f
                    label.animate().translationX(0f).alpha(1f).setDuration(220).start()
                }
            }
        }
        return LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
            addView(label, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(8) })
            addView(circle, LinearLayout.LayoutParams(dp(44), dp(44)))
        }
    }

    // кнопка «назад» сначала убирает подпись
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val label = cameraLabel
        if (label != null && label.visibility == View.VISIBLE) label.visibility = View.GONE
        else super.onBackPressed()
    }

    private fun settings() {
        val p = Prefs(this)
        val dialog = android.app.Dialog(this, android.R.style.Theme_Material_NoActionBar)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(24))
        }
        fun full(top: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP)
            .apply { topMargin = dp(top) }
        fun card(title: String): LinearLayout {
            box.addView(tv(title, 13f, MUTED, true), full(20))
            val c = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = shape(CARD, 20)
                setPadding(dp(16), dp(6), dp(16), dp(12))
            }
            box.addView(c, full(8))
            return c
        }
        fun toggle(c: LinearLayout, label: String, on: Boolean, save: (Boolean) -> Unit) =
            c.addView(android.widget.Switch(this).apply {
                text = label
                textSize = 16f
                setTextColor(Color.WHITE)
                isChecked = on
                thumbTintList = android.content.res.ColorStateList.valueOf(YEL)
                setPadding(0, dp(12), 0, dp(6))
                setOnCheckedChangeListener { _, v -> save(v); changed() }
            }, full(0))
        box.addView(tv("Настройки", 28f, Color.WHITE, true))

        val study = card("УЧЁБА")
        study.addView(tv("Изменить расписание", 16f, CARD, true).apply {
            gravity = Gravity.CENTER
            background = shape(YEL, 14)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_note, 0, 0, 0)
            setOnClickListener {
                startActivity(android.content.Intent(context, ScanActivity::class.java).putExtra("mode", "schedule"))
            }
        }, full(10))
        toggle(study, "Записывать ДЗ (нажми на урок)", p.writeHw) { p.writeHw = it }
        toggle(study, "ДЗ в виджете", p.showHw) { p.showHw = it }

        val look = card("ОФОРМЛЕНИЕ")
        look.addView(tv("Стиль", 16f, Color.WHITE), full(10))
        Themes.list.forEachIndexed { i, th ->
            look.addView(tv(if (p.theme == i) "✓  ${th.name}" else th.name, 16f, th.accent, true).apply {
                setPadding(dp(16), dp(12), dp(16), dp(12))
                background = shape(th.bg, 14).apply { setStroke(dp(if (p.theme == i) 2 else 1), th.accent) }
                setOnClickListener {
                    p.theme = i
                    // цвет виджета меняется вместе со стилем
                    p.color = if (i == 0) 0 else i + 3
                    ScheduleWidget.refresh(context)
                    dialog.dismiss()
                    this@MainActivity.intent.putExtra("settings", true)
                    recreate()
                }
            }, full(8))
        }
        look.addView(tv("Цвет виджета", 16f, Color.WHITE), full(10))
        val colors = LinearLayout(this)
        fun drawColors() {
            colors.removeAllViews()
            listOf("#2B4278", "#000000", "#5B3491", "#1D6650").forEachIndexed { i, hex ->
                colors.addView(View(this).apply {
                    contentDescription = listOf("Синий", "Чёрный", "Фиолетовый", "Зелёный")[i]
                    background = shape(Color.parseColor(hex), 24).apply {
                        setStroke(dp(if (p.color == i) 3 else 1), if (p.color == i) YEL else MUTED)
                    }
                    setOnClickListener { p.color = i; drawColors(); changed() }
                }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(14) })
            }
        }
        drawColors()
        look.addView(colors, full(10))
        look.addView(tv("Размер текста", 16f, Color.WHITE), full(16))
        val sizes = LinearLayout(this)
        fun drawSizes() {
            sizes.removeAllViews()
            listOf("Мелкий", "Обычный", "Крупный").forEachIndexed { i, name ->
                sizes.addView(tv(name, 14f, if (p.size == i) CARD else Color.WHITE, true).apply {
                    gravity = Gravity.CENTER
                    background = shape(if (p.size == i) Color.WHITE else CHIP, 12)
                    setPadding(0, dp(10), 0, dp(10))
                    setOnClickListener { p.size = i; drawSizes(); changed() }
                }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(6) })
            }
        }
        drawSizes()
        look.addView(sizes, full(8))
        toggle(look, "Эффекты (снег и т. п.)", p.snow) { p.snow = it }

        box.addView(tv("Готово", 16f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = shape(CHIP, 14)
            setPadding(0, dp(14), 0, dp(14))
            setOnClickListener { dialog.dismiss() }
        }, full(24))

        dialog.setContentView(ScrollView(this).apply {
            setBackgroundColor(BG)
            addView(box)
        })
        dialog.window?.statusBarColor = BG
        dialog.window?.navigationBarColor = BG
        dialog.show()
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
        Schedule.load(this)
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
