package ru.schedule9b

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread

/**
 * Оценки по фото: фото дневника или скриншот электронного журнала превращается в строки
 * «Предмет: 5 4 3», их можно поправить и сохранить. Средний балл и итог считает калькулятор.
 */
class GradeScanActivity : Activity() {
    private lateinit var th: Theme
    private lateinit var status: TextView
    private lateinit var input: EditText
    private lateinit var weightIn: EditText
    private lateinit var preview: TextView
    private var photo: Uri? = null

    private val MUTED = Color.parseColor("#98A2C0")
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun shape(c: Int, r: Int) = GradientDrawable().apply { setColor(c); cornerRadius = dp(r).toFloat() }
    private fun tv(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }
    private fun lp(top: Int) = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(top) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Schedule.load(this)
        th = Themes.current(this)
        window.statusBarColor = th.bg
        window.navigationBarColor = th.bg
        photo = savedInstanceState?.getString("photo")?.let { Uri.parse(it) }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(28))
        }
        box.addView(tv("Оценки по фото", 24f, Color.WHITE, true))
        status = tv("Сфоткай страницу дневника или выбери скриншот электронного журнала.", 14f, MUTED)
        box.addView(status, lp(6))
        box.addView(iconBtn(this, "camera", "Сфоткать", th.accent, th.card) { camera() }, lp(14))
        box.addView(iconBtn(this, "file", "Выбрать из галереи", th.chip, Color.WHITE) {
            startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 12)
        }, lp(8))

        box.addView(tv("Вес оценки, если на фото его нет", 13f, MUTED), lp(16))
        weightIn = EditText(this).apply {
            setText("1"); setTextColor(Color.WHITE)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            background = shape(th.card, 12); setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        box.addView(weightIn, lp(4))

        box.addView(tv("Проверь. Одна строка на предмет: «Алгебра: 5 4 3». Вес можно указать так: 5(3).", 13f, MUTED), lp(16))
        input = EditText(this).apply {
            setTextColor(Color.WHITE); textSize = 16f; minLines = 6; gravity = Gravity.TOP
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = shape(th.card, 14); setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        box.addView(input, lp(6))
        preview = tv("", 15f, Color.WHITE)
        box.addView(preview, lp(12))
        box.addView(iconBtn(this, "calc", "Посчитать", th.chip, Color.WHITE) { showPreview() }, lp(12))
        box.addView(iconBtn(this, "check", "Сохранить", th.accent, th.card) { save(false) }, lp(8))
        box.addView(tv("«Сохранить» заменяет оценки по этим предметам, чтобы не было дублей.", 12f, MUTED), lp(6))
        box.addView(tv("Добавить к уже записанным", 15f, th.accent, true).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { save(true) }
        }, lp(4))

        setContentView(ScrollView(this).apply { setBackgroundColor(th.bg); addView(box) })
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putString("photo", photo?.toString())
    }

    private fun camera() {
        try {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "grades_${System.currentTimeMillis()}.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            }
            photo = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            startActivityForResult(Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, photo), 11)
        } catch (e: Exception) {
            Toast.makeText(this, "Камера не открылась. Сфоткай обычной камерой и выбери из галереи.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        if (result != RESULT_OK) return
        val uri = (if (request == 11) photo else data?.data) ?: return
        status.text = "Читаю оценки. Это может занять до минуты…"
        thread {
            val res = runCatching {
                val ai = Ai.config(this)
                if (ai != null) runCatching { aiRead(ai, uri) }.getOrElse { offlineRead(uri) }
                else offlineRead(uri)
            }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                val text = res.getOrNull().orEmpty()
                if (text.isBlank()) {
                    status.text = "Не нашёл оценок. Сними ровнее и крупнее или впиши вручную."
                } else {
                    input.setText(text)
                    status.text = "Проверь строки, потом «Сохранить»."
                    showPreview()
                }
            }
        }
    }

    private fun known() = (Schedule.defaultSubjects + Schedule.days.values.flatten().filter { Subjects.norm(it).length >= 5 }).distinct()

    private fun aiRead(ai: Ai.Config, uri: Uri): String {
        val r = Ai.call(
            ai, "Ты читаешь фото школьного дневника или электронного журнала. Верни ТОЛЬКО валидный JSON без пояснений.",
            "Верни JSON вида {\"items\":[{\"subject\":\"Алгебра\",\"grades\":[{\"v\":5,\"w\":1}]}]}. " +
                "v это оценка от 2 до 5, w это вес оценки, если он виден на фото, иначе не пиши w. " +
                "Средние и итоговые баллы не включай. Названия предметов по возможности из списка: ${known().joinToString(", ")}.",
            Ai.encode(this, uri)
        )
        val items = Ai.json(r).getJSONArray("items")
        val out = ArrayList<String>()
        for (i in 0 until items.length()) {
            val o = items.getJSONObject(i)
            val g = o.getJSONArray("grades")
            val list = ArrayList<String>()
            for (j in 0 until g.length()) {
                val one = g.getJSONObject(j)
                val v = one.optInt("v")
                if (v !in 2..5) continue
                val w = one.optDouble("w", 0.0)
                list.add(if (w > 0) "$v(${fmt(w.toFloat())})" else "$v")
            }
            if (list.isNotEmpty()) out.add("${ScheduleParser.normalize(o.getString("subject").trim(), known())}: ${list.joinToString(" ")}")
        }
        return out.joinToString("\n")
    }

    // Без ИИ: в каждой строке фото сначала название предмета, дальше оценки
    private fun offlineRead(uri: Uri): String {
        val names = known()
        val res = Ocr.scan(this, Ocr.loadBitmap(this, uri, 2400), true, false, names)
        val words = res.words.filter { it.conf >= 30 }
        if (words.isEmpty()) return ""
        val medH = Ocr.median(words.map { it.h.toFloat() }).let { if (it > 0f) it else 20f }
        val found = LinkedHashMap<String, MutableList<String>>()
        var last: String? = null
        for (line in Ocr.groupLines(words, medH)) {
            val tokens = line.text().split(Regex("\\s+")).filter { it.isNotEmpty() }
            val namePart = tokens.takeWhile { t -> t.any { it.isLetter() } }
            val subject = if (namePart.isEmpty()) null
            else Subjects.match(Subjects.cleanLesson(namePart.joinToString(" ")), names)?.takeIf { it.score >= 0.62 }?.name
            if (subject != null) last = subject
            // строка без названия относится к предмету выше, только если в ней одни цифры
            val target = subject ?: if (namePart.isEmpty()) last else null
            if (target == null) continue
            for (t in tokens.drop(namePart.size)) {
                // «4,50» это средний балл, его пропускаем
                if (t.contains('.') || t.contains(',') && t.length > 1 && t.last().isDigit()) continue
                val digits = t.filter { it.isDigit() }
                if (digits.isNotEmpty() && digits.length <= 6 && digits.all { it in '2'..'5' }) {
                    digits.forEach { found.getOrPut(target) { ArrayList() }.add(it.toString()) }
                }
            }
        }
        return found.entries.joinToString("\n") { "${it.key}: ${it.value.joinToString(" ")}" }
    }

    private fun fmt(w: Float) = if (w == w.toInt().toFloat()) w.toInt().toString() else w.toString()

    private fun parse(): Map<String, List<Pair<Int, Float>>> {
        val def = weightIn.text.toString().replace(',', '.').toFloatOrNull()?.takeIf { it > 0 } ?: 1f
        val re = Regex("([2-5])(?:\\s*[(*×]\\s*(\\d+(?:[.,]\\d+)?)\\s*\\)?)?")
        val map = LinkedHashMap<String, MutableList<Pair<Int, Float>>>()
        for (line in input.text.toString().lines()) {
            val i = line.indexOf(':')
            if (i <= 0) continue
            val subject = line.substring(0, i).trim()
            if (subject.isEmpty()) continue
            for (m in re.findAll(line.substring(i + 1))) {
                val w = m.groupValues[2].replace(',', '.').toFloatOrNull()?.takeIf { it > 0 } ?: def
                map.getOrPut(subject) { ArrayList() }.add(m.groupValues[1].toInt() to w)
            }
        }
        return map
    }

    private fun showPreview() {
        val map = parse()
        preview.text = if (map.isEmpty()) "Нет строк вида «Алгебра: 5 4 3»."
        else map.entries.joinToString("\n") { (s, g) ->
            val avg = g.sumOf { it.first * it.second.toDouble() } / g.sumOf { it.second.toDouble() }
            "$s: средний ${"%.2f".format(avg)}, итог ${Math.floor(avg + 0.5).toInt()}"
        }
    }

    private fun save(append: Boolean) {
        val map = parse()
        if (map.isEmpty()) {
            Toast.makeText(this, "Нечего сохранять", Toast.LENGTH_SHORT).show()
            return
        }
        val sp = getSharedPreferences("grades", Context.MODE_PRIVATE)
        val ed = sp.edit()
        for ((subject, list) in map) {
            val fresh = list.joinToString(";") { "${it.first}:${it.second}" }
            val old = if (append) sp.getString("g:$subject", "").orEmpty() else ""
            ed.putString("g:$subject", if (old.isEmpty()) fresh else "$old;$fresh")
        }
        ed.putString("subj", map.keys.first())
        ed.apply()
        Toast.makeText(this, "Сохранено предметов: ${map.size}", Toast.LENGTH_SHORT).show()
        finish()
    }
}
