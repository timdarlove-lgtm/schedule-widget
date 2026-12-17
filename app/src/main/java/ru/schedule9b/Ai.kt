package ru.schedule9b

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.StyleSpan
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

// Общие вещи для облачного ИИ: запросы, сжатие фото, красивый вывод ответа.
object Ai {
    class Config(val base: String, val model: String, val key: String, val gemini: Boolean)

    private val bases = listOf("", "https://openrouter.ai/api/v1", "https://api.deepseek.com", "https://api.openai.com/v1")
    private val defModels = listOf("gemini-4-hydrogen", "openrouter/free", "deepseek-chat", "gpt-4o-mini")
    private val vision = listOf(true, true, false, true)

    /** Настройки из экрана «ИИ». Null, если ключа нет или модель не видит фото. */
    fun config(c: Context): Config? {
        val sp = c.getSharedPreferences("ask", Context.MODE_PRIVATE)
        val i = sp.getInt("prov", 0).coerceIn(0, bases.size - 1)
        val key = sp.getString("key$i", "")?.trim() ?: ""
        if (key.isEmpty() || !vision[i]) return null
        val model = (sp.getString("model$i", "") ?: "").trim().ifEmpty { defModels[i] }
        return Config(bases[i], model, key, i == 0)
    }

    const val SYS = "Ты решаешь школьные задания для 9 класса. Отвечай по-русски. " +
        "Пиши обычным текстом: без LaTeX, без знака $ и без markdown-разметки. " +
        "Формулы пиши как в тетради: x², 3/4, ≥, ≤, ≠, ·, √. " +
        "Первой строкой «Ответ: …», потом решение по шагам, каждый шаг с новой строки."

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

    /** Запрос с фото (img — base64 JPEG) или без. Бросает исключение при ошибке. */
    fun call(cfg: Config, system: String, text: String, img: String?): String {
        if (cfg.gemini) {
            fun body(think: Boolean): String {
                val parts = JSONArray().put(JSONObject().put("text", text))
                if (img != null) parts.put(JSONObject().put("inline_data",
                    JSONObject().put("mime_type", "image/jpeg").put("data", img)))
                val o = JSONObject()
                    .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                    .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
                if (think) o.put("generationConfig", JSONObject().put("thinkingConfig", JSONObject().put("thinkingLevel", "low")))
                return o.toString()
            }
            val url = "https://generativelanguage.googleapis.com/v1beta/models/${cfg.model}:generateContent"
            val h = mapOf("x-goog-api-key" to cfg.key)
            var r = post(url, h, body(true))
            if (r.first == 400) r = post(url, h, body(false))
            if (r.first !in 200..299) error(err(r))
            val parts = JSONObject(r.second).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts")
            return (0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("text") }.trim()
        }
        val content: Any = if (img == null) text else JSONArray()
            .put(JSONObject().put("type", "text").put("text", text))
            .put(JSONObject().put("type", "image_url").put("image_url",
                JSONObject().put("url", "data:image/jpeg;base64,$img")))
        val body = JSONObject().put("model", cfg.model).put("messages", JSONArray()
            .put(JSONObject().put("role", "system").put("content", system))
            .put(JSONObject().put("role", "user").put("content", content))).toString()
        val r = post("${cfg.base}/chat/completions", mapOf("Authorization" to "Bearer ${cfg.key}"), body)
        if (r.first !in 200..299) error(err(r))
        return JSONObject(r.second).getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").optString("content").trim()
    }

    /** Фото сжимается до 1600 px и уходит как base64. */
    fun encode(c: Context, uri: Uri): String {
        val bmp: Bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val big = maxOf(info.size.width, info.size.height)
                if (big > 1600) d.setTargetSize(info.size.width * 1600 / big, info.size.height * 1600 / big)
            }
        } else {
            val o = BitmapFactory.Options().apply { inSampleSize = 2 }
            c.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, o)!! }
        }
        val bos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 82, bos)
        return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
    }

    fun json(s: String): JSONObject {
        val a = s.indexOf('{'); val b = s.lastIndexOf('}')
        require(a >= 0 && b > a) { "ИИ ответил не по формату" }
        return JSONObject(s.substring(a, b + 1))
    }

    private val sup = mapOf('0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴', '5' to '⁵',
        '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹', 'n' to 'ⁿ', '-' to '⁻', '+' to '⁺')

    /** Превращает LaTeX и markdown из ответа ИИ в нормальный текст с жирным шрифтом. */
    fun pretty(src: String): CharSequence {
        var s = src
        s = s.replace(Regex("\\\\text\\{([^{}]*)\\}"), "$1")
        repeat(3) {
            s = s.replace(Regex("\\\\d?frac\\{([^{}]*)\\}\\{([^{}]*)\\}")) {
                fun w(x: String) = if (Regex("^[\\w.,²³]+$").matches(x.trim())) x.trim() else "(${x.trim()})"
                "${w(it.groupValues[1])}/${w(it.groupValues[2])}"
            }
        }
        s = s.replace(Regex("\\\\sqrt\\{([^{}]*)\\}"), "√($1)")
        val map = listOf("\\left" to "", "\\right" to "", "\\cdot" to "·", "\\times" to "×", "\\div" to "÷", "\\geq" to "≥", "\\ge" to "≥",
            "\\leq" to "≤", "\\le" to "≤", "\\neq" to "≠", "\\ne" to "≠", "\\approx" to "≈", "\\pm" to "±",
            "\\pi" to "π", "\\infty" to "∞", "\\Rightarrow" to "⇒", "\\rightarrow" to "→", "\\to" to "→",
            "\\mid" to "|", "\\," to " ", "\\;" to " ", "\\ " to " ",
            "\\(" to "", "\\)" to "", "\\[" to "", "\\]" to "", "\\{" to "{", "\\}" to "}", "\\%" to "%")
        for ((a, b) in map) s = s.replace(a, b)
        s = s.replace(Regex("\\^\\{?(-?\\d+|n)\\}?")) { m -> m.groupValues[1].map { sup[it] ?: it }.joinToString("") }
        s = s.replace("$$", "").replace("$", "")
        s = s.replace(Regex("(?m)^\\s*#+\\s*"), "").replace(Regex("(?m)^(\\s*)[*-]\\s+"), "$1• ")
        s = s.replace(Regex("(?<!\\*)\\*(?!\\*)"), "")   // одиночные звёздочки (курсив) убираем
        val sb = SpannableStringBuilder()
        var i = 0
        while (i < s.length) {
            val st = s.indexOf("**", i)
            val en = if (st >= 0) s.indexOf("**", st + 2) else -1
            if (st < 0 || en < 0) { sb.append(s.substring(i)); break }
            sb.append(s.substring(i, st))
            val from = sb.length
            sb.append(s.substring(st + 2, en))
            sb.setSpan(StyleSpan(Typeface.BOLD), from, sb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            i = en + 2
        }
        return sb
    }
}
