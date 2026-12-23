package ru.schedule9b

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Калькулятор оценок за четверть.
 * Итог = сумма(оценка × вес) / сумма(весов), округление по правилам математики (4,5 и выше → 5).
 */
class GradesPanel(private val act: Activity) : LinearLayout(act) {

    private class G(val v: Int, val w: Float)

    private val th = Themes.current(act)
    private val sp = act.getSharedPreferences("grades", Context.MODE_PRIVATE)
    private val MUTED = Color.parseColor("#98A2C0")
    private val SOFT = Color.parseColor("#C9D0E6")
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT

    private var grade = 5
    private var wText = sp.getString("w", "1") ?: "1"
    private var subject = ""

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun shape(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
    private fun withA(color: Int, a: Int) = (color and 0x00FFFFFF) or (a shl 24)
    private fun tv(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(act).apply {
        this.text = text; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }
    private fun lp(top: Int) = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(top) }
    private fun fmtW(w: Float) = if (w == w.toInt().toFloat()) w.toInt().toString() else "%.1f".format(w)
    private fun gradeColor(v: Int) = when (v) {
        5 -> Color.parseColor("#4CD07D"); 4 -> Color.parseColor("#A5D65B")
        3 -> Color.parseColor("#FFC857"); else -> Color.parseColor("#FF6B6B")
    }

    private fun subjects(): List<String> {
        Schedule.load(act)
        return Schedule.days.toSortedMap().values.flatten().filter { it.isNotEmpty() }.distinct()
    }

    private fun load(): MutableList<G> {
        val raw = sp.getString("g:$subject", "") ?: ""
        return raw.split(";").filter { it.contains(":") }.mapNotNull {
            val p = it.split(":")
            val v = p[0].toIntOrNull(); val w = p[1].toFloatOrNull()
            if (v == null || w == null) null else G(v, w)
        }.toMutableList()
    }

    private fun save(list: List<G>) {
        sp.edit().putString("g:$subject", list.joinToString(";") { "${it.v}:${it.w}" }).apply()
    }

    init {
        orientation = VERTICAL
        val all = subjects()
        subject = sp.getString("subj", null) ?: all.firstOrNull() ?: ""
        build()
    }

    private fun build() {
        removeAllViews()
        val list = load()

        addView(tv("Калькулятор оценок", 22f, Color.WHITE, true))
        addView(iconBtn(act, "camera", "Загрузить оценки по фото", th.accent, th.card) {
            act.startActivity(android.content.Intent(act, GradeScanActivity::class.java))
        }, lp(12))
        addOverview()
        addView(IconLabel(act, "book", subject.ifEmpty { "Выбери предмет" }, 16f, Color.WHITE, start = true).apply {
            background = shape(th.chip, 14)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setOnClickListener { pickSubject() }
        }, lp(12))

        // Результат
        val res = LinearLayout(act).apply {
            orientation = VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(th.top, th.card)).apply {
                cornerRadius = dp(22).toFloat(); setStroke(dp(1), withA(th.accent, 90))
            }
            setPadding(dp(20), dp(16), dp(20), dp(16))
        }
        if (list.isEmpty()) {
            res.addView(tv("Добавь оценки ниже, и я посчитаю итог за четверть.", 14f, SOFT))
        } else {
            val sumW = list.sumOf { it.w.toDouble() }
            val sum = list.sumOf { it.v * it.w.toDouble() }
            val avg = sum / sumW
            val fin = floor(avg + 0.5).toInt().coerceIn(2, 5)
            val top = LinearLayout(act).apply { gravity = Gravity.CENTER_VERTICAL }
            val left = LinearLayout(act).apply { orientation = VERTICAL }
            left.addView(tv("Средний балл", 13f, MUTED))
            left.addView(tv("%.2f".format(avg), 34f, Color.WHITE, true))
            top.addView(left, LinearLayout.LayoutParams(0, WRAP, 1f))
            val right = LinearLayout(act).apply { orientation = VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
            right.addView(tv("Итог", 13f, MUTED))
            right.addView(tv("$fin", 40f, gradeColor(fin), true))
            top.addView(right)
            res.addView(top)
            val w = wText.replace(',', '.').toFloatOrNull()?.takeIf { it > 0 } ?: 1f
            val hint = if (fin >= 5) "Это максимальная оценка."
            else {
                val t = fin + 0.5
                val n = ceil((t * sumW - sum) / ((5 - t) * w)).toInt().coerceAtLeast(1)
                "До «${fin + 1}»: ещё $n × «5» с весом ${fmtW(w)}"
            }
            res.addView(tv(hint, 13f, SOFT).apply { setPadding(0, dp(10), 0, 0) })
        }
        addView(res, lp(14))

        // Форма добавления
        addView(tv("НОВАЯ ОЦЕНКА", 13f, MUTED, true), lp(20))
        val chips = LinearLayout(act)
        for (v in listOf(5, 4, 3, 2)) {
            val on = v == grade
            chips.addView(tv("$v", 20f, if (on) th.card else Color.WHITE, true).apply {
                gravity = Gravity.CENTER
                background = shape(if (on) gradeColor(v) else th.chip, 14)
                setOnClickListener { grade = v; build() }
            }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginEnd = dp(6) })
        }
        addView(chips, lp(8))

        val form = LinearLayout(act).apply { gravity = Gravity.CENTER_VERTICAL }
        val wIn = EditText(act).apply {
            hint = "Вес"; setHintTextColor(Color.GRAY); setTextColor(Color.WHITE)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setSingleLine(); setText(wText)
            background = shape(th.card, 14)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(e: Editable?) {
                    wText = e.toString(); sp.edit().putString("w", wText).apply()
                }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        form.addView(wIn, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(8) })
        form.addView(tv("Добавить", 16f, th.card, true).apply {
            gravity = Gravity.CENTER
            background = shape(th.accent, 14)
            setPadding(dp(16), dp(13), dp(16), dp(13))
            setOnClickListener {
                val w = wIn.text.toString().replace(',', '.').toFloatOrNull()
                if (subject.isEmpty()) return@setOnClickListener
                if (w == null || w <= 0f) {
                    Toast.makeText(act, "Вес должен быть больше нуля", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val l = load(); l.add(G(grade, w)); save(l); build()
            }
        }, LinearLayout.LayoutParams(0, WRAP, 1f))
        addView(form, lp(10))

        // Список оценок
        if (list.isNotEmpty()) {
            addView(tv("ОЦЕНКИ: ${list.size}", 13f, MUTED, true), lp(22))
            val box = LinearLayout(act).apply { orientation = VERTICAL; background = shape(th.row, 18) }
            list.forEachIndexed { i, g ->
                val row = LinearLayout(act).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                }
                row.addView(tv("${g.v}", 20f, gradeColor(g.v), true).apply {
                    gravity = Gravity.CENTER
                    background = shape(withA(gradeColor(g.v), 40), 12)
                }, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(12) })
                row.addView(tv("вес ${fmtW(g.w)}", 16f, Color.WHITE, true), LinearLayout.LayoutParams(0, WRAP, 1f))
                row.addView(ImageView(act).apply {
                    setImageDrawable(IconDrawable("close", MUTED))
                    setPadding(dp(8), dp(8), dp(8), dp(8))
                    setOnClickListener { val l = load(); l.removeAt(i); save(l); build() }
                }, LinearLayout.LayoutParams(dp(36), dp(36)))
                box.addView(row)
            }
            addView(box, lp(8))
            addView(tv("Очистить предмет", 15f, SOFT, true).apply {
                gravity = Gravity.CENTER
                background = shape(th.chip, 14)
                setPadding(0, dp(12), 0, dp(12))
                setOnClickListener {
                    AlertDialog.Builder(act).setTitle("Удалить все оценки по предмету?")
                        .setPositiveButton("Удалить") { _, _ -> save(emptyList()); build() }
                        .setNegativeButton("Отмена", null).show()
                }
            }, lp(14))
        }
    }

    // все предметы с оценками сразу: средний балл и итог
    private fun addOverview() {
        val names = sp.all.keys.filter { it.startsWith("g:") }.map { it.removePrefix("g:") }.sorted()
        val rows = names.mapNotNull { name ->
            val list = (sp.getString("g:$name", "") ?: "").split(";").mapNotNull {
                val p = it.split(":")
                val v = p.getOrNull(0)?.toIntOrNull()
                val w = p.getOrNull(1)?.toFloatOrNull()
                if (v == null || w == null) null else v to w
            }
            if (list.isEmpty()) null
            else name to list.sumOf { it.first * it.second.toDouble() } / list.sumOf { it.second.toDouble() }
        }
        if (rows.isEmpty()) return
        addView(tv("ВСЕ ПРЕДМЕТЫ", 13f, MUTED, true), lp(18))
        val box = LinearLayout(act).apply { orientation = VERTICAL; background = shape(th.row, 18) }
        for ((name, avg) in rows) {
            val fin = floor(avg + 0.5).toInt().coerceIn(2, 5)
            val row = LinearLayout(act).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(10), dp(16), dp(10))
                setOnClickListener {
                    subject = name
                    sp.edit().putString("subj", name).apply()
                    build()
                }
            }
            row.addView(tv(name, 15f, Color.WHITE, name == subject), LinearLayout.LayoutParams(0, WRAP, 1f))
            row.addView(tv("%.2f".format(avg), 14f, SOFT), LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(14) })
            row.addView(tv("$fin", 20f, gradeColor(fin), true))
            box.addView(row)
        }
        addView(box, lp(8))
        addView(tv("ПО ПРЕДМЕТУ", 13f, MUTED, true), lp(18))
    }

    // вернулись с экрана «по фото»: перечитываем сохранённое
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == android.view.View.VISIBLE && subject.isNotEmpty()) {
            subject = sp.getString("subj", subject) ?: subject
            build()
        }
    }

    private fun pickSubject() {
        val all = subjects()
        val items = (all + "Другой предмет…").toTypedArray()
        AlertDialog.Builder(act).setTitle("Предмет")
            .setItems(items) { _, i ->
                if (i < all.size) {
                    subject = all[i]
                    sp.edit().putString("subj", subject).apply()
                    build()
                } else {
                    val input = EditText(act).apply { hint = "Название предмета"; setSingleLine() }
                    AlertDialog.Builder(act).setTitle("Свой предмет").setView(input)
                        .setPositiveButton("Выбрать") { _, _ ->
                            val n = input.text.toString().trim()
                            if (n.isNotEmpty()) {
                                subject = n
                                sp.edit().putString("subj", subject).apply()
                                build()
                            }
                        }.setNegativeButton("Отмена", null).show()
                }
            }.show()
    }
}
