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
    private val dayNames = listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница")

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
                    contentResolver.openInputStream(uri)!!.use { it.reader().readText() }
                else {
                    val ai = Ai.config(this)
                    if (ai != null) runCatching { aiScan(ai, uri) }.getOrElse { recognizeFallback(uri, it) }
                    else recognize(load(uri))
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

    private fun recognizeFallback(uri: Uri, e: Throwable): String {
        runOnUiThread { status.text = "ИИ не ответил (${e.message?.take(80)}), читаю по-старому…" }
        return recognize(load(uri))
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
                    "без номеров и времени. Если урока нет (окно) — \"-\". Исправь опечатки. " +
                    "Названия бери из этого списка, если подходят: ${subjectsList().joinToString(", ")}.", img)
            val j = Ai.json(r)
            val week = mutableMapOf<Int, List<String>>()
            for (d in 1..5) {
                val a = j.optJSONArray("$d") ?: continue
                week[d] = (0 until a.length()).map { a.getString(it).trim().let { s -> if (s == "-" || s.equals("окно", true)) "" else s } }
                    .dropLastWhile { it.isEmpty() }.take(Schedule.slots.size)
            }
            require(week.isNotEmpty()) { "расписание не найдено" }
            aiWeek = week
            runOnUiThread {
                status.text = "Распознал дни: ${week.keys.sorted().joinToString(", ") { dayNames[it - 1] }}. " +
                    "Проверь, листай дни сверху, потом «Сохранить» — сохранятся все дни."
            }
            return (week[choice.selectedItemPosition + 1] ?: emptyList()).joinToString("\n") { it.ifEmpty { "-" } }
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

    private fun load(uri: Uri): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val big = maxOf(info.size.width, info.size.height)
                if (big > 2400) d.setTargetSize(info.size.width * 2400 / big, info.size.height * 2400 / big)
            }.copy(Bitmap.Config.ARGB_8888, false)
        }
        val o = BitmapFactory.Options().apply { inSampleSize = 2 }
        return contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, o)!! }
    }

    private fun recognize(image: Bitmap): String {
        val dir = File(filesDir, "tessdata").apply { mkdirs() }
        val model = File(dir, "rus.traineddata")
        if (!model.exists()) {
            val tmp = File(dir, "tmp")
            assets.open("tessdata/rus.traineddata").use { i -> tmp.outputStream().use { i.copyTo(it) } }
            tmp.renameTo(model)
        }
        val tess = TessBaseAPI()
        try {
            check(tess.init(filesDir.absolutePath, "rus"))
            tess.setImage(image)
            return tess.getUTF8Text() ?: ""
        } finally {
            tess.recycle()
        }
    }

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
