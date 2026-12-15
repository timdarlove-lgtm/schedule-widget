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
import kotlin.concurrent.thread

// mode: "schedule" — расписание, "hw" — домашнее задание
class ScanActivity : Activity() {
    private lateinit var input: EditText
    private lateinit var choice: Spinner
    private lateinit var status: TextView
    private var photo: Uri? = null
    private var hwMode = false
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
                else "Выбери день. Один урок на строку, лишние строки удали. Окно — это «-». Фоткай по одному дню."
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
                if (last != -1 || input.text.isEmpty())
                    input.setText(Schedule.days[pos + 1]!!.joinToString("\n") { it.ifEmpty { "-" } })
                last = pos
            }
            override fun onNothingSelected(a: AdapterView<*>?) {}
        }
        button("Сохранить") { save() }
        if (hwMode && savedInstanceState == null) camera()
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
                else recognize(load(uri))
            }
            runOnUiThread {
                val t = text.getOrNull()?.let { clean(it) }
                if (t.isNullOrEmpty()) status.text = "Не получилось прочитать. Сфоткай ровнее и ближе."
                else {
                    status.text = "Проверь текст и исправь ошибки."
                    input.setText(t)
                    if (hwMode) guessSubject(t)
                }
            }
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
            prefs.setHw(choice.selectedItem.toString(), text)
            prefs.writeHw = true
            prefs.showHw = true
        } else {
            val lessons = text.lines().map { it.trim().let { s -> if (s == "-") "" else s } }
                .dropLastWhile { it.isEmpty() }.take(Schedule.slots.size)
            if (lessons.all { it.isEmpty() }) {
                status.text = "Нужен хотя бы один урок."
                return
            }
            Schedule.save(this, choice.selectedItemPosition + 1, lessons)
        }
        ScheduleWidget.refresh(this)
        Toast.makeText(this, "Сохранено", Toast.LENGTH_SHORT).show()
    }
}
