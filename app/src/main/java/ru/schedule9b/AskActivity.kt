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
import android.text.InputType
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

// ИИ для уроков: сфоткал, и сразу решение. Облачные модели, у Gemini есть бесплатный лимит.
class AskActivity : Activity() {
    private class Prov(
        val name: String, val base: String, val defModel: String,
        val vision: Boolean, val keyUrl: String, val gemini: Boolean
    )

    private val provs = listOf(
        Prov("Gemini (бесплатно)", "", "gemini-4-hydrogen", true, "https://aistudio.google.com/apikey", true),
        Prov("OpenRouter (бесплатные модели)", "https://openrouter.ai/api/v1", "openrouter/free", true, "https://openrouter.ai/keys", false),
        Prov("DeepSeek (платный, дешёвый)", "https://api.deepseek.com", "deepseek-chat", false, "https://platform.deepseek.com/api_keys", false),
        Prov("ChatGPT (платный)", "https://api.openai.com/v1", "gpt-4o-mini", true, "https://platform.openai.com/api-keys", false)
    )

    private val SYS = "Ты решаешь школьные задания для 9 класса. Отвечай по-русски. " +
        "Первой строкой напиши «Ответ: …», потом решение по шагам, кратко."

    private lateinit var th: Theme
    private lateinit var out: TextView
    private lateinit var provBtn: Button
    private lateinit var modelIn: EditText
    private lateinit var keyIn: EditText
    private lateinit var keyLink: TextView
    private lateinit var input: EditText
    private lateinit var ask: Button
    private var cur = 0
    private var photo: Uri? = null
    private val sp by lazy { getSharedPreferences("ask", MODE_PRIVATE) }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun shape(c: Int, r: Int) = GradientDrawable().apply { setColor(c); cornerRadius = dp(r).toFloat() }
    private fun lp(top: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }
    private fun btn(label: String, bg: Int, fg: Int, click: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 16f
        setTextColor(fg); background = shape(bg, 14)
        setOnClickListener { click() }
    }
    private fun field(hint: String) = EditText(this).apply {
        this.hint = hint; setHintTextColor(Color.GRAY); setTextColor(Color.WHITE)
        maxLines = 1; isSingleLine = true
        background = shape(th.card, 12)
        setPadding(dp(12), dp(10), dp(12), dp(10))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        th = Themes.current(this)
        window.statusBarColor = th.bg
        window.navigationBarColor = th.bg
        cur = sp.getInt("prov", 0).coerceIn(0, provs.size - 1)

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(24))
        }
        box.addView(TextView(this).apply {
            text = "🤖 ИИ для уроков"; textSize = 26f; setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        })

        provBtn = btn("", th.chip, Color.WHITE) { chooseProv() }
        modelIn = field("Модель")
        keyIn = field("API-ключ").apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        keyLink = TextView(this).apply {
            text = "Получить бесплатный ключ →"; textSize = 14f
            setTextColor(th.accent)
            setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(provs[cur].keyUrl))) }
        }
        box.addView(provBtn, lp(14))
        box.addView(modelIn, lp(8))
        box.addView(keyIn, lp(8))
        box.addView(keyLink, lp(8))

        val row = LinearLayout(this)
        row.addView(btn("📷 Сфоткать", th.accent, th.card) { camera() },
            LinearLayout.LayoutParams(0, -2, 1.4f).apply { marginEnd = dp(6) })
        row.addView(btn("📎 Файл", th.chip, Color.WHITE) { pickFile() },
            LinearLayout.LayoutParams(0, -2, 1f))
        box.addView(row, lp(14))

        input = EditText(this).apply {
            hint = "или напиши вопрос"
            setHintTextColor(Color.GRAY); setTextColor(Color.WHITE)
            minLines = 3; gravity = Gravity.TOP
            background = shape(th.card, 14)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        ask = btn("Спросить", th.chip, Color.WHITE) {
            val q = input.text.toString().trim()
            if (q.isNotEmpty()) run(q, null)
        }
        out = TextView(this).apply {
            textSize = 16f; setTextColor(Color.WHITE); setTextIsSelectable(true)
            background = shape(th.row, 14)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            visibility = View.GONE
        }
        box.addView(input, lp(10))
        box.addView(ask, lp(8))
        box.addView(out, lp(14))
        box.addView(TextView(this).apply {
            text = "Офлайн-режим (слабый, без интернета)"; textSize = 13f
            setTextColor(Color.parseColor("#98A2C0"))
            setOnClickListener { startActivity(Intent(this@AskActivity, OfflineActivity::class.java)) }
        }, lp(18))

        loadProv()
        setContentView(ScrollView(this).apply {
            setBackgroundColor(th.bg)
            isFillViewport = true
            addView(box)
        })
    }

    override fun onPause() {
        super.onPause()
        saveProv()
    }

    // ---------- провайдеры ----------

    private fun chooseProv() {
        saveProv()
        android.app.AlertDialog.Builder(this)
            .setTitle("Какой ИИ")
            .setItems(provs.map { it.name }.toTypedArray()) { _, i ->
                cur = i; sp.edit().putInt("prov", i).apply(); loadProv()
            }.show()
    }

    private fun loadProv() {
        val p = provs[cur]
        provBtn.text = "ИИ: ${p.name}  ▾"
        modelIn.setText(sp.getString("model$cur", p.defModel))
        keyIn.setText(sp.getString("key$cur", ""))
        keyLink.text = if (cur == 0 || cur == 1) "Получить бесплатный ключ →" else "Получить ключ →"
    }

    private fun saveProv() {
        if (!::modelIn.isInitialized) return
        sp.edit().putString("model$cur", modelIn.text.toString().trim())
            .putString("key$cur", keyIn.text.toString().trim()).apply()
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

    private fun pickFile() {
        startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "text/plain")), 12)
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        if (result != RESULT_OK) return
        val uri = (if (request == 11) photo else data?.data) ?: return
        if (contentResolver.getType(uri) == "text/plain") {
            thread {
                val t = runCatching { contentResolver.openInputStream(uri)!!.use { it.reader().readText() } }.getOrDefault("")
                runOnUiThread { input.setText(t.take(4000)); show("Текст вставлен. Нажми «Спросить».") }
            }
        } else run("Реши задание на фото.", uri)   // сразу решаем, без лишних шагов
    }

    // ---------- запрос ----------

    private fun run(text: String, image: Uri?) {
        saveProv()
        val p = provs[cur]
        val key = keyIn.text.toString().trim()
        val model = modelIn.text.toString().trim().ifEmpty { p.defModel }
        if (key.isEmpty()) { show("Вставь API-ключ (кнопка «Получить ключ» ниже).") ; return }
        if (image != null && !p.vision) { show("${p.name} не видит фото. Выбери Gemini или ChatGPT."); return }
        ask.isEnabled = false
        show("Решаю…")
        thread {
            val ans = runCatching {
                val b64 = image?.let { encode(it) }
                if (p.gemini) gemini(key, model, text, b64) else chat(p, key, model, text, b64)
            }.getOrElse { "Нет связи: ${it.message}" }
            runOnUiThread { show(ans); ask.isEnabled = true }
        }
    }

    private fun post(url: String, headers: Map<String, String>, body: String): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 15000; c.readTimeout = 60000
        c.setRequestProperty("Content-Type", "application/json")
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        c.doOutput = true
        c.outputStream.use { it.write(body.toByteArray()) }
        val code = c.responseCode
        val txt = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: ""
        return code to txt
    }

    private fun err(r: Pair<Int, String>): String {
        val m = runCatching {
            val e = JSONObject(r.second).get("error")
            if (e is JSONObject) e.optString("message") else e.toString()
        }.getOrNull() ?: r.second.take(200)
        return "Ошибка ${r.first}: $m"
    }

    private fun gemini(key: String, model: String, text: String, img: String?): String {
        fun body(think: Boolean): String {
            val parts = JSONArray().put(JSONObject().put("text", text))
            if (img != null) parts.put(JSONObject().put("inline_data",
                JSONObject().put("mime_type", "image/jpeg").put("data", img)))
            val o = JSONObject()
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYS))))
                .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            if (think) o.put("generationConfig", JSONObject().put("thinkingConfig", JSONObject().put("thinkingLevel", "low")))
            return o.toString()
        }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
        val h = mapOf("x-goog-api-key" to key)
        var r = post(url, h, body(true))   // «low» — быстрее думает
        if (r.first == 400) r = post(url, h, body(false))
        if (r.first !in 200..299) return err(r)
        val parts = JSONObject(r.second).getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts")
        return (0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("text") }.trim()
    }

    private fun chat(p: Prov, key: String, model: String, text: String, img: String?): String {
        val content: Any = if (img == null) text else JSONArray()
            .put(JSONObject().put("type", "text").put("text", text))
            .put(JSONObject().put("type", "image_url").put("image_url",
                JSONObject().put("url", "data:image/jpeg;base64,$img")))
        val body = JSONObject().put("model", model).put("messages", JSONArray()
            .put(JSONObject().put("role", "system").put("content", SYS))
            .put(JSONObject().put("role", "user").put("content", content))).toString()
        val r = post("${p.base}/chat/completions", mapOf("Authorization" to "Bearer $key"), body)
        if (r.first !in 200..299) return err(r)
        return JSONObject(r.second).getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").optString("content").trim()
    }

    // фото сжимаем до 1280 px: быстрее уходит
    private fun encode(uri: Uri): String {
        val bmp: Bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val big = maxOf(info.size.width, info.size.height)
                if (big > 1280) d.setTargetSize(info.size.width * 1280 / big, info.size.height * 1280 / big)
            }
        } else {
            val o = BitmapFactory.Options().apply { inSampleSize = 2 }
            contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, o)!! }
        }
        val bos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 80, bos)
        return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
    }

    private fun show(t: String) {
        out.text = t
        out.visibility = View.VISIBLE
    }
}
