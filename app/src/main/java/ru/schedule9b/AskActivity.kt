package ru.schedule9b

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

// Офлайн-ИИ через MediaPipe. Модель скачивается один раз (Qwen2.5 0.5B, ~550 МБ), дальше интернет не нужен.
class AskActivity : Activity() {
    private lateinit var out: TextView
    private lateinit var ask: Button
    private lateinit var setup: LinearLayout
    private var llm: LlmInference? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private val model get() = File(filesDir, "model.task")
    private val MODEL_URL = "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task"
    private var downloading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val th = Themes.current(this)
        window.statusBarColor = th.bg
        window.navigationBarColor = th.bg

        fun shape(c: Int, r: Int) = GradientDrawable().apply { setColor(c); cornerRadius = dp(r).toFloat() }
        fun btn(label: String, bg: Int, fg: Int, click: () -> Unit) = Button(this).apply {
            text = label; isAllCaps = false; textSize = 16f
            setTextColor(fg); background = shape(bg, 14)
            setOnClickListener { click() }
        }
        val lp = { top: Int -> LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) } }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(24))
        }
        box.addView(TextView(this).apply {
            text = "🤖 ИИ (офлайн)"; textSize = 26f; setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        })

        setup = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(setup)

        val input = EditText(this).apply {
            hint = "Вопрос или задание"
            setHintTextColor(Color.GRAY); setTextColor(Color.WHITE)
            minLines = 3; gravity = Gravity.TOP
            background = shape(th.card, 14)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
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
        box.addView(input, lp(16))
        box.addView(ask, lp(10))
        box.addView(out, lp(16))
        drawSetup(th, ::btn, lp)
        if (!model.exists() && savedInstanceState == null) askDownload()

        setContentView(ScrollView(this).apply {
            setBackgroundColor(th.bg)
            isFillViewport = true
            addView(box)
        })
    }

    private fun drawSetup(th: Theme, btn: (String, Int, Int, () -> Unit) -> Button, lp: (Int) -> LinearLayout.LayoutParams) {
        setup.removeAllViews()
        if (model.exists()) {
            ask.isEnabled = true
            setup.addView(TextView(this).apply {
                text = "Заменить файл модели"; textSize = 13f
                setTextColor(Color.parseColor("#98A2C0"))
                setOnClickListener { pick() }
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
                setOnClickListener { pick() }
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
                        val buf = ByteArray(256 * 1024)
                        while (true) {
                            val n = i.read(buf)
                            if (n < 0) break
                            o.write(buf, 0, n)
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
                    drawSetup(Themes.current(this), { l, b, f, c -> Button(this).apply { text = l; setOnClickListener { c() } } },
                        { t -> LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(t) } })
                } else show("Не скачалось: ${ok.exceptionOrNull()?.message}. Проверь интернет и нажми «Скачать» ещё раз.")
            }
        }
    }

    private fun pick() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 7)
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        if (request != 7 || result != RESULT_OK) return
        val uri = data?.data ?: return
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
                if (ok) {
                    show("Модель загружена. Задавай вопрос.")
                    val th = Themes.current(this)
                    drawSetup(th, { l, b, f, c -> Button(this).apply { text = l; setOnClickListener { c() } } },
                        { t -> LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(t) } })
                } else show("Не удалось скопировать файл.")
            }
        }
    }

    private fun query(q: String) {
        ask.isEnabled = false
        show("Думаю…")
        thread {
            val ans = runCatching {
                if (llm == null) {
                    val o = LlmInference.LlmInferenceOptions.builder()
                        .setModelPath(model.absolutePath)
                        .setMaxTokens(768)
                        .setPreferredBackend(LlmInference.Backend.CPU)
                        .build()
                    llm = LlmInference.createFromOptions(this, o)
                }
                llm!!.generateResponse(
                    "Ты помощник школьника 9 класса. Отвечай по-русски, коротко: сначала ответ, потом 1–3 строки пояснения.\n\nВопрос: $q"
                )
            }.getOrElse { "Ошибка: ${it.message}" }
            runOnUiThread { show(ans); ask.isEnabled = true }
        }
    }

    private fun show(t: String) {
        out.text = t
        out.visibility = View.VISIBLE
    }

    override fun onDestroy() {
        super.onDestroy()
        llm?.close()
    }
}
