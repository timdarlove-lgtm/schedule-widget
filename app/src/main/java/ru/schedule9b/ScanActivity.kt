package ru.schedule9b

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.widget.*
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import org.json.JSONObject
import kotlin.concurrent.thread

// mode: "schedule" — расписание, "hw" — домашнее задание
class ScanActivity : Activity() {
    private lateinit var input: EditText
    private lateinit var choice: Spinner
    private lateinit var status: TextView
    private var photo: Uri? = null
    private var hwMode = false
    private var aiWeek: MutableMap<Int, List<String>>? = null
    private var aiHw: List<Pair<String, String>>? = null
    private val dayNames get() = listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота").take(Schedule.lastDay)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Schedule.load(this)
        hwMode = intent.getStringExtra("mode") == "hw"
        photo = savedInstanceState?.getString("photo")?.let { Uri.parse(it) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 40, 40, 40)
            setBackgroundColor(Themes.current(this@ScanActivity).bg)
        }
        fun button(label: String, click: () -> Unit) = box.addView(Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 16f
            setTextColor(Themes.current(this@ScanActivity).card)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Themes.current(this@ScanActivity).accent)
                cornerRadius = 40f
            }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 24 }
            setOnClickListener { click() }
        })
        status = TextView(this).apply {
            textSize = 16f
            text = if (hwMode) "Сфоткай ДЗ, проверь текст и предмет, потом сохрани."
                else "Выбери день и впиши уроки: один урок на строку, например «Математика». Окно — это «-». Или сфоткай расписание: распознаю сам."
        }
        box.addView(status)
        button("Сфоткать") { camera() }
        button("Загрузить фото, скриншот или .txt") {
            startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "text/plain")), 2)
        }
        Schedule.load(this)
        val items = if (hwMode) Schedule.days.values.flatten().filter { it.isNotEmpty() }.distinct() else dayNames
        choice = Spinner(this).apply {
            adapter = ArrayAdapter(this@ScanActivity, android.R.layout.simple_spinner_dropdown_item, items)
        }
        box.addView(choice)
        input = EditText(this).apply { minLines = 9 }
        box.addView(input)
        if (!hwMode) choice.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            private var last = -1
            override fun onItemSelected(a: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                // не затираем текст, если день не менялся
                if (pos == last) return
                aiWeek?.let { w -> if (last != -1) w[last + 1] = lessonsOf(input.text.toString()) }
                if (last != -1 || input.text.isEmpty())
                    input.setText((aiWeek?.get(pos + 1) ?: Schedule.days[pos + 1]!!).joinToString("\n") { it.ifEmpty { "-" } })
                last = pos
            }
            override fun onNothingSelected(a: AdapterView<*>?) {}
        }
        button("Сохранить") { save() }
        if ((hwMode || intent.getBooleanExtra("camera", false)) && savedInstanceState == null) camera()
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(box)
        })
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putString("photo", photo?.toString())
    }

    private fun camera() {
        try {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "scan_${System.currentTimeMillis()}.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            }
            photo = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            startActivityForResult(Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, photo), 1)
        } catch (e: Exception) {
            status.text = "Камера не открылась. Сфоткай обычной камерой и нажми «Загрузить»."
        }
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        if (result != RESULT_OK) return
        val uri = (if (request == 1) photo else data?.data) ?: return
        status.text = "Распознаю…"
        thread {
            val text = runCatching {
                if (contentResolver.getType(uri) == "text/plain")
                    textScan(contentResolver.openInputStream(uri)!!.use { it.reader().readText() })
                else {
                    val ai = Ai.config(this)
                    if (ai != null) runCatching { aiScan(ai, uri) }.getOrElse { offlineScan(uri, it) }
                    else offlineScan(uri, null)
                }
            }
            runOnUiThread {
                val t = text.getOrNull()?.let { if (aiWeek != null || aiHw != null) it else clean(it) }
                if (t.isNullOrEmpty()) status.text = "Не получилось прочитать. Сфоткай ровнее и ближе."
                else {
                    status.text = "Проверь текст и исправь ошибки."
                    input.setText(t)
                    if (hwMode) guessSubject(t)
                }
            }
        }
    }

    // Чтение на телефоне: подготовка фото, Tesseract, разбор по дням и предметам
    private fun offlineScan(uri: Uri, err: Throwable?): String {
        runOnUiThread {
            status.text = if (err != null) "ИИ не ответил (${err.message?.take(80)}), читаю на телефоне. Это до минуты…"
            else "Читаю на телефоне. Это до минуты…"
        }
        // короткие обрывки, сохранённые раньше, в подсказки не берём
        val known = (Schedule.defaultSubjects + subjectsList().filter { Subjects.norm(it).length >= 5 }).distinct()
        val res = Ocr.scan(this, load(uri), !hwMode, false, known)
        return if (hwMode) offlineHw(res, known) else offlineSchedule(res, known)
    }

    private fun textScan(text: String): String {
        if (hwMode) return text
        return applyWeek(ScheduleParser.parseText(text, subjectsList()), text, -1)
    }

    private fun offlineSchedule(res: Ocr.Result, known: List<String>): String {
        val words = res.words.filter { Ocr.usable(it) }
        return applyWeek(ScheduleParser.parse(words, known), Ocr.plainText(res.words), res.conf)
    }

    private fun applyWeek(p: ScheduleParser.Parsed, rawText: String, conf: Int): String {
        val skippedSat = !Schedule.saturday && p.week[6]?.any { it.isNotEmpty() } == true
        val found = p.week.filterKeys { it in 1..Schedule.lastDay }
            .mapValues { it.value.take(Schedule.slots.size) }
            .filterValues { l -> l.any { it.isNotEmpty() } }
        val acc = if (conf >= 0) " Точность чтения $conf%." else ""
        if (found.isEmpty()) {
            aiWeek = null
            val loose = (p.week[0] ?: emptyList()).dropLastWhile { it.isEmpty() }
            runOnUiThread { status.text = "Дни недели не нашёл.$acc Проверь текст: один урок на строку, окно это «-»." }
            return if (loose.isNotEmpty()) loose.joinToString("\n") { it.ifEmpty { "-" } } else rawText
        }
        aiWeek = found.toMutableMap()
        val unc = p.uncertain.distinct()
        runOnUiThread {
            status.text = "Распознал дни: ${found.keys.sorted().joinToString(", ") { dayNames[it - 1] }}.$acc " +
                (if (unc.isNotEmpty()) "Не уверен в: ${unc.take(4).joinToString(", ")}. Проверь. " else "") +
                (if (skippedSat) "Субботу пропустил: её можно включить в настройках. " else "") +
                "Листай дни сверху, потом «Сохранить»: сохранятся все дни." +
                (if (conf >= 0) " Точнее читает ИИ: добавь бесплатный ключ в «Спросить ИИ»." else "")
        }
        val sel = choice.selectedItemPosition + 1
        return (found[sel] ?: Schedule.days[sel] ?: emptyList()).joinToString("\n") { it.ifEmpty { "-" } }
    }

    private fun offlineHw(res: Ocr.Result, known: List<String>): String {
        val text = Ocr.plainText(res.words)
        val items = HwParser.parse(text, known)
        val withSubj = items.filter { it.first.isNotEmpty() }
        val acc = "Точность чтения ${res.conf}%."
        if (withSubj.isEmpty()) {
            aiHw = null
            runOnUiThread { status.text = "Предмет не определил. $acc Выбери предмет и проверь текст." }
            return text
        }
        aiHw = withSubj
        runOnUiThread {
            guessSubject(withSubj[0].first)
            status.text = if (withSubj.size > 1) "Нашёл ДЗ по предметам: ${withSubj.joinToString(", ") { it.first }}. $acc «Сохранить» запишет всё."
            else "Проверь предмет и текст. $acc"
        }
        return if (withSubj.size > 1) withSubj.joinToString("\n") { "${it.first}: ${it.second}" } else withSubj[0].second
    }

    private fun lessonsOf(t: String) = t.lines().map { it.trim().let { s -> if (s == "-") "" else s } }
        .dropLastWhile { it.isEmpty() }.take(Schedule.slots.size)

    private fun subjectsList() = Schedule.days.values.flatten().filter { it.isNotEmpty() }.distinct()

    // Фото целиком уходит в ИИ: он сам разбирает дни, уроки и предметы
    private fun aiScan(ai: Ai.Config, uri: Uri): String {
        val img = Ai.encode(this, uri)
        if (!hwMode) {
            val r = Ai.call(ai,
                "Ты читаешь фото школьного расписания. Верни ТОЛЬКО JSON без пояснений.",
                "На фото расписание уроков. Верни JSON вида {\"1\":[...],\"2\":[...],\"3\":[...],\"4\":[...],\"5\":[...]}. " +
                    "Ключ — день недели (1 понедельник … 5 пятница), значение — список уроков сверху вниз, только названия, " +
                    (if (Schedule.saturday) "суббота это ключ 6, " else "субботу не включай, ") +
                    "названия дней в уроки не пиши, " +
                    "без номеров и времени. Если урока нет (окно) — \"-\". Исправь опечатки. " +
                    "Названия бери из этого списка, если подходят: ${subjectsList().joinToString(", ")}.", img)
            val j = try { Ai.json(r) } catch (e: org.json.JSONException) {
                Ai.json(Ai.call(ai, "Ты читаешь фото школьного расписания. Верни ТОЛЬКО валидный JSON без пояснений.",
                    "Верни JSON вида {\"1\":[...],\"2\":[...],\"3\":[...],\"4\":[...],\"5\":[...]} со списками уроков по дням.", img))
            }
            val week = mutableMapOf<Int, List<String>>()
            for (d in 1..Schedule.lastDay) {
                val a = j.optJSONArray("$d") ?: continue
                week[d] = (0 until a.length()).map { a.getString(it).trim().let { s -> if (s == "-" || s.equals("окно", true)) "" else ScheduleParser.normalize(s, subjectsList()) } }
                    .takeWhile { !ScheduleParser.isDayWord(it) }.dropLastWhile { it.isEmpty() }.take(Schedule.slots.size)
            }
            require(week.isNotEmpty()) { "расписание не найдено" }
            aiWeek = week
            runOnUiThread {
                status.text = "Распознал дни: ${week.keys.sorted().joinToString(", ") { dayNames[it - 1] }}. " +
                    "Проверь, листай дни сверху, потом «Сохранить» — сохранятся все дни."
            }
            val sel = choice.selectedItemPosition + 1
            return (week[sel] ?: Schedule.days[sel] ?: emptyList()).joinToString("\n") { it.ifEmpty { "-" } }
        } else {
            val r = Ai.call(ai,
                "Ты читаешь фото записи домашнего задания. Верни ТОЛЬКО JSON без пояснений.",
                "На фото домашнее задание. Верни JSON вида {\"items\":[{\"subject\":\"...\",\"text\":\"...\"}]}. " +
                    "subject — предмет, выбери из списка: ${subjectsList().joinToString(", ")}. " +
                    "text — само задание кратко и понятно. Каждый предмет отдельным элементом.", img)
            val arr = Ai.json(r).getJSONArray("items")
            val items = (0 until arr.length()).map { arr.getJSONObject(it) }
                .map { it.optString("subject").trim() to it.optString("text").trim() }
                .filter { it.second.isNotEmpty() }
            require(items.isNotEmpty()) { "задание не найдено" }
            aiHw = items
            val first = items[0]
            runOnUiThread {
                guessSubject(first.first)
                status.text = if (items.size > 1) "Нашёл ДЗ по предметам: ${items.joinToString(", ") { it.first }}. «Сохранить» запишет всё."
                    else "Проверь предмет и текст, потом сохрани."
            }
            return if (items.size > 1) items.joinToString("\n") { "${it.first}: ${it.second}" } else first.second
        }
    }

    private fun load(uri: Uri): Bitmap = Ocr.loadBitmap(this, uri, 2400)

    // убираем номера уроков, время и пустые строки
    private fun clean(text: String) = text.lines().map {
        if (hwMode) it.trim()
        else it.replace(Regex("\\d{1,2}[:.]\\d{2}"), "").replace(Regex("^[\\s\\d.)|–—-]+"), "").replace("|", "").trim()
    }.filter { it.isNotEmpty() }.joinToString("\n")

    private fun guessSubject(text: String) {
        var t = text.lowercase()
        if ("алгебр" in t || "геометр" in t) t += " матем"
        for (i in 0 until choice.count) {
            if (choice.getItemAtPosition(i).toString().lowercase().take(5) in t) {
                choice.setSelection(i)
                return
            }
        }
    }

    private fun save() {
        val text = input.text.toString().trim()
        if (hwMode) {
            val prefs = Prefs(this)
            val many = aiHw
            if (many != null && many.size > 1) {
                val all = subjectsList()
                many.forEach { (subj, t) ->
                    val name = all.firstOrNull { it.equals(subj, true) } ?: all.firstOrNull { it.lowercase().take(5) in subj.lowercase() } ?: subj
                    prefs.setHw(name, t)
                }
            } else prefs.setHw(choice.selectedItem.toString(), text)
            prefs.writeHw = true
            prefs.showHw = true
        } else {
            val lessons = lessonsOf(text)
            val week = aiWeek
            if (week != null) {
                week[choice.selectedItemPosition + 1] = lessons
                week.forEach { (d, l) -> if (l.any { it.isNotEmpty() }) Schedule.save(this, d, l) }
            } else {
                if (lessons.all { it.isEmpty() }) {
                    status.text = "Нужен хотя бы один урок."
                    return
                }
                Schedule.save(this, choice.selectedItemPosition + 1, lessons)
            }
        }
        ScheduleWidget.refresh(this)
        Toast.makeText(this, "Сохранено", Toast.LENGTH_SHORT).show()
    }
}
