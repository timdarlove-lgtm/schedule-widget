package ru.schedule9b

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

// Офлайн-ИИ через MediaPipe. Модель скачивается один раз (Qwen2.5 0.5B, ~550 МБ), дальше интернет не нужен.
class OfflineActivity : Activity() {
    private lateinit var th: Theme
    private lateinit var out: TextView
    private lateinit var ask: Button
    private lateinit var setup: LinearLayout
    private lateinit var input: EditText
    private var llm: LlmInference? = null
    private val buf = StringBuilder()
    private var photo: Uri? = null
    private var downloading = false

    private val MODEL_URL = "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task"
    private val model get() = File(filesDir, "model.task")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun shape(c: Int, r: Int) = GradientDrawable().apply { setColor(c); cornerRadius = dp(r).toFloat() }
    private fun lp(top: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }
    private fun btn(label: String, bg: Int, fg: Int, click: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 16f
        setTextColor(fg); background = shape(bg, 14)
        setOnClickListener { click() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        th = Themes.current(this)
        window.statusBarColor = th.bg
        window.navigationBarColor = th.bg

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(24))
        }
        box.addView(TextView(this).apply {
            text = "🤖 Офлайн ИИ (слабый)"; textSize = 26f; setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        })
        setup = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(setup)

        input = EditText(this).apply {
            hint = "Вопрос или задание"
            setHintTextColor(Color.GRAY); setTextColor(Color.WHITE)
            minLines = 3; gravity = Gravity.TOP
            background = shape(th.card, 14)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        val row = LinearLayout(this)
        row.addView(btn("📷 Фото", th.chip, Color.WHITE) { camera() },
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
        row.addView(btn("📎 Файл", th.chip, Color.WHITE) { pickContent() },
            LinearLayout.LayoutParams(0, -2, 1f))
        out = TextView(this).apply {
            textSize = 16f; setTextColor(Color.WHITE); setTextIsSelectable(true)
            background = shape(th.row, 14)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            visibility = View.GONE
        }
        ask = btn("Спросить", th.accent, th.card) {
            val q = input.text.toString().trim()
            if (q.isNotEmpty()) query(q)
        }
        box.addView(row, lp(14))
        box.addView(input, lp(10))
        box.addView(ask, lp(10))
        box.addView(out, lp(16))
        drawSetup()
        if (!model.exists() && savedInstanceState == null) askDownload()
        else if (model.exists()) thread { runCatching { ensureLlm() } }   // прогреваем заранее

        setContentView(ScrollView(this).apply {
            setBackgroundColor(th.bg)
            isFillViewport = true
            addView(box)
        })
    }

    // ---------- модель ----------

    private fun drawSetup() {
        setup.removeAllViews()
        if (model.exists()) {
            ask.isEnabled = true
            setup.addView(TextView(this).apply {
                text = "Заменить файл модели"; textSize = 13f
                setTextColor(Color.parseColor("#98A2C0"))
                setOnClickListener { pickModel() }
            }, lp(8))
        } else {
            ask.isEnabled = false
            setup.addView(TextView(this).apply {
                text = "Для ответов без интернета нужна офлайн-модель (~550 МБ). Скачай один раз, лучше по Wi-Fi."
                setTextColor(Color.parseColor("#C9D0E6")); textSize = 14f
            }, lp(12))
            setup.addView(btn("⬇ Скачать офлайн ИИ", th.accent, th.card) { download() }, lp(8))
            setup.addView(TextView(this).apply {
                text = "У меня уже есть файл .task"; textSize = 13f
                setTextColor(Color.parseColor("#98A2C0"))
                setOnClickListener { pickModel() }
            }, lp(10))
        }
    }

    private fun askDownload() {
        android.app.AlertDialog.Builder(this)
            .setTitle("Скачать офлайн ИИ?")
            .setMessage("Файл ~550 МБ, скачивается один раз. Потом ИИ работает без интернета. Лучше по Wi-Fi.")
            .setPositiveButton("Скачать") { _, _ -> download() }
            .setNegativeButton("Позже", null)
            .show()
    }

    private fun download() {
        if (downloading) return
        downloading = true
        ask.isEnabled = false
        show("Скачиваю… 0%")
        thread {
            val ok = runCatching {
                val c = URL(MODEL_URL).openConnection() as HttpURLConnection
                c.connectTimeout = 20000; c.readTimeout = 30000
                check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
                val total = c.contentLengthLong
                val tmp = File(filesDir, "model.tmp")
                var done = 0L
                var lastPct = -1
                c.inputStream.use { i ->
                    tmp.outputStream().use { o ->
                        val b = ByteArray(256 * 1024)
                        while (true) {
                            val n = i.read(b)
                            if (n < 0) break
                            o.write(b, 0, n)
                            done += n
                            val pct = if (total > 0) (done * 100 / total).toInt() else 0
                            if (pct != lastPct) { lastPct = pct; runOnUiThread { show("Скачиваю… $pct%") } }
                        }
                    }
                }
                check(total <= 0 || done == total) { "файл скачан не полностью" }
                model.delete(); tmp.renameTo(model)
            }
            downloading = false
            runOnUiThread {
                if (ok.isSuccess) {
                    show("Готово. Задавай вопрос.")
                    drawSetup()
                    thread { runCatching { ensureLlm() } }
                } else show("Не скачалось: ${ok.exceptionOrNull()?.message}. Проверь интернет и нажми «Скачать» ещё раз.")
            }
        }
    }

    private fun pickModel() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 7)
    }

    @Synchronized
    private fun ensureLlm(): LlmInference {
        llm?.let { return it }
        val o = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(model.absolutePath)
            .setMaxTokens(1024)
            .setPreferredBackend(LlmInference.Backend.CPU)
            .setResultListener { part, done -> onPart(part, done) }
            .build()
        return LlmInference.createFromOptions(this, o).also { llm = it }
    }

    // ---------- вопрос ----------

    private fun onPart(part: String?, done: Boolean) = runOnUiThread {
        if (part != null) buf.append(part)
        out.text = buf.toString().trim()
        if (done) ask.isEnabled = true
    }

    private fun query(q: String) {
        ask.isEnabled = false
        buf.setLength(0)
        show("Думаю…")
        // шаблон чата Qwen (ChatML): без него маленькая модель отвечает невпопад
        val prompt = "<|im_start|>system\nТы помощник школьника. Отвечай по-русски. " +
            "Сначала дай короткий ответ, потом решение по шагам.<|im_end|>\n" +
            "<|im_start|>user\n${q.take(1500)}<|im_end|>\n<|im_start|>assistant\n"
        thread {
            try {
                ensureLlm().generateResponseAsync(prompt)
            } catch (e: Throwable) {
                runOnUiThread { show("Ошибка: ${e.message}"); ask.isEnabled = true }
            }
        }
    }

    private fun show(t: String) {
        out.text = t
        out.visibility = View.VISIBLE
    }

    // ---------- фото и файлы ----------

    private fun camera() {
        try {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "ask_${System.currentTimeMillis()}.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            }
            photo = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            startActivityForResult(Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, photo), 11)
        } catch (e: Exception) {
            show("Камера не открылась. Сфоткай обычной камерой и нажми «Файл».")
        }
    }

    private fun pickContent() {
        startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "text/plain")), 12)
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        if (result != RESULT_OK) return
        when (request) {
            7 -> copyModel(data?.data ?: return)
            11 -> readContent(photo ?: return)
            12 -> readContent(data?.data ?: return)
        }
    }

    private fun copyModel(uri: Uri) {
        ask.isEnabled = false
        show("Копирую модель… подожди минуту")
        thread {
            val ok = runCatching {
                llm?.close(); llm = null
                val tmp = File(filesDir, "model.tmp")
                contentResolver.openInputStream(uri)!!.use { i -> tmp.outputStream().use { i.copyTo(it) } }
                model.delete(); tmp.renameTo(model)
            }.isSuccess
            runOnUiThread {
                if (ok) { show("Модель загружена. Задавай вопрос."); drawSetup(); thread { runCatching { ensureLlm() } } }
                else show("Не удалось скопировать файл.")
            }
        }
    }

    private fun readContent(uri: Uri) {
        show("Читаю…")
        thread {
            val text = runCatching {
                if (contentResolver.getType(uri) == "text/plain")
                    contentResolver.openInputStream(uri)!!.use { it.reader().readText() }
                else recognize(loadBitmap(uri))
            }
            runOnUiThread {
                val t = text.getOrNull()?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }?.joinToString("\n")
                if (t.isNullOrEmpty()) show("Не получилось прочитать${text.exceptionOrNull()?.message?.let { ": $it" } ?: ""}. Сфоткай ровнее и ближе.")
                else {
                    input.setText(t)
                    show("Текст вставлен. Проверь и нажми «Спросить».")
                }
            }
        }
    }

    private fun loadBitmap(uri: Uri): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val big = maxOf(info.size.width, info.size.height)
                if (big > 2000) d.setTargetSize(info.size.width * 2000 / big, info.size.height * 2000 / big)
            }.copy(Bitmap.Config.ARGB_8888, false)
        }
        val o = BitmapFactory.Options().apply { inSampleSize = 2 }
        return contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, o)!! }
    }

    // языковые данные: из assets, иначе скачиваются один раз
    private fun ensureLang(lang: String) {
        val dir = File(filesDir, "tessdata").apply { mkdirs() }
        val f = File(dir, "$lang.traineddata")
        if (f.exists() && f.length() > 100_000) return
        val tmp = File(dir, "$lang.tmp")
        val fromAssets = runCatching {
            assets.open("tessdata/$lang.traineddata").use { i -> tmp.outputStream().use { i.copyTo(it) } }
        }.isSuccess
        if (!fromAssets) {
            val c = URL("https://github.com/tesseract-ocr/tessdata_fast/raw/main/$lang.traineddata")
                .openConnection() as HttpURLConnection
            c.connectTimeout = 20000; c.readTimeout = 30000
            check(c.responseCode == 200) { "нет данных распознавания ($lang): нужен интернет" }
            c.inputStream.use { i -> tmp.outputStream().use { i.copyTo(it) } }
        }
        f.delete(); tmp.renameTo(f)
    }

    private fun recognize(image: Bitmap): String {
        ensureLang("rus"); ensureLang("eng")
        val tess = TessBaseAPI()
        try {
            check(tess.init(filesDir.absolutePath, "rus+eng"))
            tess.setImage(image)
            return tess.getUTF8Text() ?: ""
        } finally {
            tess.recycle()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        llm?.close()
    }
}
