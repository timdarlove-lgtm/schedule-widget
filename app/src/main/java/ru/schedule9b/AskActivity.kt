package ru.schedule9b

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

// Маленький помощник: вопрос -> короткий ответ от ИИ (Claude Haiku)
class AskActivity : Activity() {
    private lateinit var out: TextView
    private lateinit var ask: Button

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val th = Themes.current(this)
        val prefs = Prefs(this)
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
            text = "🤖 Спросить ИИ"; textSize = 26f; setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        })

        val keyBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val keyIn = EditText(this).apply {
            hint = "API-ключ Anthropic (sk-ant-…)"
            setHintTextColor(Color.GRAY); setTextColor(Color.WHITE)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            maxLines = 1
        }
        val input = EditText(this).apply {
            hint = "Вопрос или задание"
            setHintTextColor(Color.GRAY); setTextColor(Color.WHITE)
            minLines = 3; gravity = android.view.Gravity.TOP
            background = shape(th.card, 14)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        out = TextView(this).apply {
            textSize = 16f; setTextColor(Color.WHITE); setTextIsSelectable(true)
            background = shape(th.row, 14)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            visibility = android.view.View.GONE
        }
        ask = btn("Спросить", th.accent, th.card) {
            val q = input.text.toString().trim()
            if (q.isNotEmpty()) query(q)
        }

        fun showKey() {
            keyBox.removeAllViews()
            if (prefs.aiKey.isEmpty()) {
                keyBox.addView(TextView(this).apply {
                    text = "Нужен ключ с console.anthropic.com. Вставь один раз."
                    setTextColor(Color.parseColor("#98A2C0")); textSize = 13f
                }, lp(12))
                keyBox.addView(keyIn, lp(4))
                keyBox.addView(btn("Сохранить ключ", th.chip, Color.WHITE) {
                    prefs.aiKey = keyIn.text.toString(); showKey()
                }, lp(4))
            } else {
                keyBox.addView(TextView(this).apply {
                    text = "Сменить ключ"; textSize = 13f
                    setTextColor(Color.parseColor("#98A2C0"))
                    setOnClickListener { prefs.aiKey = ""; showKey() }
                }, lp(8))
            }
        }
        showKey()
        box.addView(keyBox)
        box.addView(input, lp(16))
        box.addView(ask, lp(10))
        box.addView(out, lp(16))

        setContentView(ScrollView(this).apply {
            setBackgroundColor(th.bg)
            isFillViewport = true
            addView(box)
        })
    }

    private fun query(q: String) {
        val key = Prefs(this).aiKey
        if (key.isEmpty()) { show("Сначала вставь API-ключ."); return }
        ask.isEnabled = false
        show("Думаю…")
        thread {
            val ans = runCatching {
                val body = JSONObject()
                    .put("model", "claude-haiku-5-5")
                    .put("max_tokens", 700)
                    .put("system", "Ты помощник школьника 9 класса. Отвечай по-русски, коротко: сначала ответ, потом 1–3 строки пояснения.")
                    .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", q)))
                val c = URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection
                c.requestMethod = "POST"
                c.connectTimeout = 15000; c.readTimeout = 60000
                c.setRequestProperty("content-type", "application/json")
                c.setRequestProperty("x-api-key", key)
                c.setRequestProperty("anthropic-version", "2023-06-01")
                c.doOutput = true
                c.outputStream.use { it.write(body.toString().toByteArray()) }
                val code = c.responseCode
                val txt = (if (code in 200..299) c.inputStream else c.errorStream).bufferedReader().readText()
                if (code !in 200..299) "Ошибка $code: ${JSONObject(txt).optJSONObject("error")?.optString("message") ?: txt.take(200)}"
                else {
                    val arr = JSONObject(txt).getJSONArray("content")
                    (0 until arr.length()).map { arr.getJSONObject(it).optString("text") }.joinToString("")
                }
            }.getOrElse { "Нет связи: ${it.message}" }
            runOnUiThread { show(ans); ask.isEnabled = true }
        }
    }

    private fun show(t: String) {
        out.text = t
        out.visibility = android.view.View.VISIBLE
    }
}
