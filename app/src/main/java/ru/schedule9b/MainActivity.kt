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
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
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
    private val FULL = listOf("", "Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота")
    private lateinit var progTrack: LinearLayout
    private lateinit var progFill: View

    private fun withA(color: Int, a: Int) = (color and 0x00FFFFFF) or (a shl 24)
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
        Schedule.load(this)
        sel = if (today in 1..Schedule.lastDay) today else 1

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(24))
        }

        val head = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Themes.current(context).top, CARD)).apply {
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), withA(YEL, 90))
            }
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
        progFill = View(this).apply { background = shape(YEL, 3) }
        progTrack = LinearLayout(this).apply {
            weightSum = 1f
            background = shape(withA(Color.WHITE, 36), 3)
            visibility = View.GONE
            addView(progFill, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0f))
        }
        head.addView(progTrack, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6))
            .apply { topMargin = dp(14) })
        Decor.drawable(this)?.let { head.clipToOutline = true; head.foreground = it }
        col.addView(head)
        val btnRow = LinearLayout(this)
        btnRow.addView(IconLabel(this, "ai", "Спросить ИИ", 14f, SOFT).apply {
            background = shape(CHIP, 12)
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { startActivity(android.content.Intent(context, AskActivity::class.java)) }
        }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(6) })
        btnRow.addView(IconLabel(this, "sigma", "Справочник", 14f, SOFT).apply {
            background = shape(CHIP, 12)
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { startActivity(android.content.Intent(context, ReferenceActivity::class.java)) }
        }, LinearLayout.LayoutParams(0, WRAP, 1f))
        col.addView(btnRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(12) })
        col.addView(IconLabel(this, "gear", "Настройки", 15f, SOFT).apply {
            background = shape(CHIP, 12)
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { settings() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(8) })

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
        // Вкладки: 1 — расписание, 2 — калькулятор оценок
        val th = Themes.current(this)
        val sched = (0 until col.childCount).map { col.getChildAt(it) }
        val grades = GradesPanel(this).apply { visibility = View.GONE }
        col.addView(grades)
        val t1 = IconLabel(this, "calendar", "Расписание", 15f, SOFT).apply { setPadding(0, dp(12), 0, dp(12)) }
        val t2 = IconLabel(this, "calc", "Оценки", 15f, SOFT).apply { setPadding(0, dp(12), 0, dp(12)) }
        fun select(i: Int) {
            sched.forEach { it.visibility = if (i == 0) View.VISIBLE else View.GONE }
            grades.visibility = if (i == 1) View.VISIBLE else View.GONE
            t1.background = shape(if (i == 0) th.accent else CHIP, 14); t1.setColor(if (i == 0) th.card else SOFT)
            t2.background = shape(if (i == 1) th.accent else CHIP, 14); t2.setColor(if (i == 1) th.card else SOFT)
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
        val now = LocalDate.now()
        var monday = now.with(DayOfWeek.MONDAY)
        if (now.dayOfWeek.value > Schedule.lastDay) monday = monday.plusWeeks(1)
        val todayDow = now.dayOfWeek.value
        for (d in 1..Schedule.lastDay) {
            val on = d == sel
            val isToday = d == todayDow
            val date = monday.plusDays((d - 1).toLong())
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = shape(if (on) YEL else CHIP, 14).apply {
                    if (isToday && !on) setStroke(dp(1), YEL)
                }
                setOnClickListener { sel = d; drawChips(); drawnKey = ""; update() }
            }
            cell.addView(tv(SH[d], 12f, if (on) CARD else MUTED, true).apply { gravity = Gravity.CENTER })
            cell.addView(tv(date.dayOfMonth.toString(), 18f, if (on) CARD else Color.WHITE, true).apply { gravity = Gravity.CENTER })
            chips.addView(cell, LinearLayout.LayoutParams(0, dp(58), 1f).apply {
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
        study.addView(tv("Время звонков", 16f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = shape(CHIP, 14)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setOnClickListener { bellsDialog() }
        }, full(10))
        toggle(study, "Записывать ДЗ (нажми на урок)", p.writeHw) { p.writeHw = it }
        toggle(study, "ДЗ в виджете", p.showHw) { p.showHw = it }
        toggle(study, "Суббота учебный день", Schedule.saturday) {
            Schedule.setSaturday(this, it)
            if (sel > Schedule.lastDay) sel = 1
            drawnKey = ""
            drawChips()
            changed()
        }

        val look = card("ОФОРМЛЕНИЕ")
        look.addView(tv("Стиль", 16f, Color.WHITE), full(10))
        fun tiles(from: Int, to: Int) {
            for (r in from until to step 2) {
                val row = LinearLayout(this)
                for (i in r until minOf(r + 2, to)) {
                    val th = Themes.list[i]
                    row.addView(tv(th.name, 15f, th.accent, true).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(14), dp(14), dp(14), dp(14))
                        background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(th.top, th.bg)).apply {
                            cornerRadius = dp(14).toFloat()
                            setStroke(dp(if (p.theme == i) 3 else 1), if (p.theme == i) th.accent else withA(th.accent, 90))
                        }
                        setOnClickListener {
                            p.theme = i
                            // цвет виджета меняется вместе со стилем
                            p.color = if (i == 0) 0 else i + 3
                            ScheduleWidget.refresh(context)
                            dialog.dismiss()
                            this@MainActivity.intent.putExtra("settings", true)
                            recreate()
                        }
                    }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(8) })
                }
                if (r + 1 >= to) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
                look.addView(row, full(8))
            }
        }
        tiles(0, Themes.list.size)
        look.addView(tv("Украшение виджета и шапки", 16f, Color.WHITE), full(16))
        for (r in Decor.names.indices step 2) {
            val row = LinearLayout(this)
            for (i in r until minOf(r + 2, Decor.names.size)) {
                row.addView(tv(Decor.names[i], 14f, Color.WHITE, true).apply {
                    gravity = Gravity.CENTER
                    setPadding(dp(8), dp(12), dp(8), dp(12))
                    background = shape(CHIP, 14).apply { setStroke(dp(if (p.decor == i) 3 else 1), if (p.decor == i) YEL else MUTED) }
                    setOnClickListener {
                        p.decor = i
                        ScheduleWidget.refresh(context)
                        dialog.dismiss()
                        this@MainActivity.intent.putExtra("settings", true)
                        recreate()
                    }
                }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(8) })
            }
            look.addView(row, full(8))
        }
        look.addView(tv("Цвет виджета", 16f, Color.WHITE), full(16))
        val colors = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun drawColors() {
            colors.removeAllViews()
            val per = 6
            for (r in Look.grads.indices step per) {
                val row = LinearLayout(this)
                for (i in r until minOf(r + per, Look.grads.size)) {
                    row.addView(View(this).apply {
                        contentDescription = Look.gradNames[i]
                        background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                            intArrayOf(Look.grads[i].first, Look.grads[i].second)).apply {
                            cornerRadius = dp(14).toFloat()
                            setStroke(dp(if (p.color == i) 3 else 1), if (p.color == i) YEL else MUTED)
                        }
                        setOnClickListener { p.color = i; drawColors(); changed() }
                    }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
                }
                for (k in 0 until per - (minOf(r + per, Look.grads.size) - r)) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
                colors.addView(row)
            }
        }
        drawColors()
        look.addView(colors, full(8))
        look.addView(tv("Фото для виджета", 16f, Color.WHITE), full(16))
        look.addView(tv("Своё фото станет фоном виджета расписания.", 12f, MUTED), full(4))
        val photoRow = LinearLayout(this)
        photoRow.addView(iconBtn(this, "camera", "Выбрать фото", YEL, CARD) {
            startActivityForResult(android.content.Intent(android.content.Intent.ACTION_GET_CONTENT).setType("image/*"), 77)
        }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(8) })
        photoRow.addView(iconBtn(this, "trash", "Убрать", CHIP, Color.WHITE) {
            PhotoWidget.removePhoto(this)
            ScheduleWidget.refresh(this)
            android.widget.Toast.makeText(this, "Фото убрано", android.widget.Toast.LENGTH_SHORT).show()
        }, LinearLayout.LayoutParams(0, WRAP, 1f))
        look.addView(photoRow, full(8))
        look.addView(tv("Копия данных", 16f, Color.WHITE), full(16))
        look.addView(tv("Расписание, оценки, ДЗ и настройки одним файлом. Пригодится, если приложение придётся переустановить.", 12f, MUTED), full(4))
        val backupRow = LinearLayout(this)
        backupRow.addView(iconBtn(this, "download", "Сохранить", YEL, CARD) {
            startActivityForResult(android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("application/json")
                .putExtra(android.content.Intent.EXTRA_TITLE, "dnevnik-kopiya.json"), 78)
        }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(8) })
        backupRow.addView(iconBtn(this, "file", "Восстановить", CHIP, Color.WHITE) {
            startActivityForResult(android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("*/*"), 79)
        }, LinearLayout.LayoutParams(0, WRAP, 1f))
        look.addView(backupRow, full(8))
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
        look.addView(tv("Анимация на виджете", 16f, Color.WHITE), full(16))
        val arts = LinearLayout(this)
        fun drawArts() {
            arts.removeAllViews()
            listOf("Цветок" to 1, "Глаз" to 2, "Выключить" to 0).forEach { (name, v) ->
                arts.addView(tv(name, 14f, if (p.art == v) CARD else Color.WHITE, true).apply {
                    gravity = Gravity.CENTER
                    background = shape(if (p.art == v) Color.WHITE else CHIP, 12)
                    setPadding(0, dp(10), 0, dp(10))
                    setOnClickListener { p.art = v; drawArts(); changed() }
                }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(6) })
            }
        }
        drawArts()
        look.addView(arts, full(8))
        toggle(look, "Прозрачная панель с уроками (видно анимацию)", p.clearPanel) { p.clearPanel = it }

        val about = card("ПРИЛОЖЕНИЕ")
        about.addView(tv("Версия ${AppUpdate.versionName(this)}", 14f, MUTED), full(10))
        about.addView(iconBtn(this, "download", "Проверить обновление", YEL, CARD) { AppUpdate.check(this) }, full(10))
        about.addView(tv("Репозиторий: ${AppUpdate.repo(this).ifEmpty { "не указан" }}. Нажми, чтобы изменить.", 12f, MUTED).apply {
            setOnClickListener { AppUpdate.askRepo(this@MainActivity) }
        }, full(10))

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

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(request: Int, result: Int, data: android.content.Intent?) {
        super.onActivityResult(request, result, data)
        if (result != RESULT_OK) return
        val uri = data?.data ?: return
        if (request == 78) {
            val ok = runCatching { contentResolver.openOutputStream(uri)!!.use { it.write(Backup.export(this).toByteArray()) } }.isSuccess
            android.widget.Toast.makeText(this, if (ok) "Копия сохранена" else "Не удалось сохранить", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        if (request == 79) {
            val ok = runCatching { Backup.import(this, contentResolver.openInputStream(uri)!!.use { it.reader().readText() }) }.getOrDefault(false)
            android.widget.Toast.makeText(this, if (ok) "Данные восстановлены" else "Это не копия Дневника", android.widget.Toast.LENGTH_LONG).show()
            if (ok) { ScheduleWidget.refresh(this); recreate() }
            return
        }
        if (request != 77) return
        Thread {
            val ok = runCatching { PhotoWidget.savePhoto(this, uri) }.isSuccess
            runOnUiThread {
                if (ok) ScheduleWidget.refresh(this)
                android.widget.Toast.makeText(this, if (ok) "Фото сохранено" else "Не удалось открыть фото", android.widget.Toast.LENGTH_SHORT).show()
            }
        }.start()
    }

    private fun bellsDialog() {
        Schedule.load(this)
        val input = EditText(this).apply {
            setText(Schedule.slotsText())
            minLines = 8
            gravity = Gravity.TOP
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        AlertDialog.Builder(this)
            .setTitle("Время звонков")
            .setMessage("Один урок на строку: 08:15-08:55")
            .setView(input)
            .setPositiveButton("Сохранить") { _, _ ->
                val list = Schedule.parseSlots(input.text.toString())
                if (list == null) android.widget.Toast.makeText(this, "Не получилось: проверь формат и порядок времени", android.widget.Toast.LENGTH_LONG).show()
                else { Schedule.saveSlots(this, list); changed() }
            }
            .setNeutralButton("Сбросить") { _, _ -> Schedule.saveSlots(this, null); changed() }
            .setNegativeButton("Отмена", null).show()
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

        if (st.cur >= 0) {
            val (s0, e0) = Schedule.slots[st.cur]
            val sec = now.toLocalTime().toSecondOfDay()
            val f = ((sec - s0 * 60).toFloat() / ((e0 - s0) * 60)).coerceIn(0f, 1f)
            val lp = progFill.layoutParams as LinearLayout.LayoutParams
            if (lp.weight != f) { lp.weight = f; progFill.layoutParams = lp }
            progTrack.visibility = View.VISIBLE
        } else progTrack.visibility = View.GONE

        val key = "$sel|${st.cur}|${st.title}"
        if (key != drawnKey) {
            drawnKey = key
            drawList(now, st.cur)
        }
    }

    // Первый запуск: расписания ещё нет, человек вводит его сам
    private fun drawOnboarding() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(22))
        }
        box.addView(android.widget.ImageView(this).apply { setImageDrawable(IconDrawable("calendar", YEL)) },
            LinearLayout.LayoutParams(dp(52), dp(52)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        box.addView(tv("Настрой расписание", 22f, Color.WHITE, true).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(12) })
        box.addView(tv("Сфоткай расписание из дневника или школьного сайта, я распознаю уроки. Или введи их вручную.",
            14f, MUTED).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(8) })
        fun go(camera: Boolean) = startActivity(android.content.Intent(this, ScanActivity::class.java)
            .putExtra("mode", "schedule").putExtra("camera", camera))
        box.addView(iconBtn(this, "camera", "Сфоткать расписание", YEL, CARD) { go(true) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(18) })
        box.addView(iconBtn(this, "file", "Ввести вручную", CHIP, Color.WHITE) { go(false) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(10) })
        box.addView(tv("Время звонков можно поменять в «Настройки → Время звонков».", 12f, MUTED).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP).apply { topMargin = dp(14) })
        listBox.addView(box)
    }

    private fun drawList(now: LocalDateTime, cur: Int) {
        listBox.removeAllViews()
        if (Schedule.isEmpty) { drawOnboarding(); return }
        val l = Schedule.days[sel]!!
        val isToday = sel == now.dayOfWeek.value
        val nowMin = now.hour * 60 + now.minute
        val count = l.count { it.isNotEmpty() }
        val last = l.indexOfLast { it.isNotEmpty() }
        val head = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(6))
        }
        head.addView(tv(FULL[sel], 17f, Color.WHITE, true), LinearLayout.LayoutParams(0, WRAP, 1f))
        val tail = if (last >= 0) "$count ур. · до ${Schedule.hm(Schedule.slots[last].second)}" else "уроков нет"
        head.addView(tv(tail, 12f, MUTED))
        listBox.addView(head)
        if (count == 0) {
            listBox.addView(tv("В этот день уроков нет. Добавить их можно в «Настройки → Изменить расписание».", 14f, MUTED)
                .apply { setPadding(dp(18), dp(6), dp(18), dp(18)) })
        }

        for (i in l.indices) {
            val (s, e) = Schedule.slots[i]
            val current = isToday && i == cur
            val past = isToday && !current && nowMin >= e
            val fg = if (current) CARD else Color.WHITE
            val sub = if (current) CARD else MUTED
            val row = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(10), dp(12), dp(10))
                if (current) background = shape(YEL, 18)
                alpha = if (past) 0.45f else 1f
            }
            val ico = android.widget.ImageView(this).apply {
                setImageDrawable(IconDrawable(Icons.forSubject(l[i]), if (current) Color.WHITE else YEL))
                setPadding(dp(9), dp(9), dp(9), dp(9))
                background = shape(if (current) withA(Color.BLACK, 40) else withA(YEL, 36), 14)
            }
            row.addView(ico, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(12) })
            val prefs = Prefs(this)
            val name = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            name.addView(tv(if (l[i].isEmpty()) "Окно" else l[i], 16f, fg, true))
            name.addView(tv("${i + 1} урок · ${Schedule.hm(s)}–${Schedule.hm(e)}", 12f, sub))
            if (prefs.writeHw && l[i].isNotEmpty()) {
                val hw = prefs.hw(l[i])
                if (hw.isNotEmpty()) name.addView(tv("ДЗ: $hw", 13f, if (current) CARD else SOFT).apply { setPadding(0, dp(2), 0, 0) })
                row.setOnClickListener { editHw(l[i]) }
            }
            row.addView(name, LinearLayout.LayoutParams(0, WRAP, 1f))
            if (current) row.addView(tv("идёт", 12f, YEL, true).apply {
                background = shape(CARD, 10)
                setPadding(dp(10), dp(4), dp(10), dp(4))
            }) else if (past) row.addView(android.widget.ImageView(this).apply { setImageDrawable(IconDrawable("check", MUTED)) },
                LinearLayout.LayoutParams(dp(20), dp(20)))
            listBox.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, WRAP)
                .apply { setMargins(dp(6), dp(2), dp(6), dp(2)) })
            if (i < l.size - 1 && !current && !(isToday && i + 1 == cur)) {
                listBox.addView(View(this).apply { setBackgroundColor(withA(Color.WHITE, 14)) },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
                        .apply { setMargins(dp(70), 0, dp(18), 0) })
            }
        }
        listBox.addView(View(this), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8)))
    }
}
