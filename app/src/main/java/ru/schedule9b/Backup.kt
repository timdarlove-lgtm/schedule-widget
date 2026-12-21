package ru.schedule9b

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Копия данных одним файлом: расписание, оценки, ДЗ, настройки. Нужна, если приложение придётся переустановить. */
object Backup {
    private val files = listOf("settings", "schedule", "grades", "ask")

    fun export(c: Context): String {
        val data = JSONObject()
        for (name in files) {
            val sp = c.getSharedPreferences(name, Context.MODE_PRIVATE)
            val o = JSONObject()
            for ((k, v) in sp.all) {
                val e = JSONObject()
                when (v) {
                    is Boolean -> e.put("t", "b").put("v", v)
                    is Int -> e.put("t", "i").put("v", v)
                    is Long -> e.put("t", "l").put("v", v)
                    is Float -> e.put("t", "f").put("v", v.toDouble())
                    is String -> e.put("t", "s").put("v", v)
                    is Set<*> -> e.put("t", "S").put("v", JSONArray(v.map { it.toString() }))
                    else -> continue
                }
                o.put(k, e)
            }
            data.put(name, o)
        }
        return JSONObject().put("app", "dnevnik").put("version", 1).put("data", data).toString(2)
    }

    /** true, если файл похож на копию Дневника и данные восстановлены. */
    fun import(c: Context, text: String): Boolean {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return false
        if (root.optString("app") != "dnevnik") return false
        val data = root.optJSONObject("data") ?: return false
        for (name in files) {
            val o = data.optJSONObject(name) ?: continue
            val ed = c.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
            for (k in o.keys()) {
                val e = o.getJSONObject(k)
                when (e.getString("t")) {
                    "b" -> ed.putBoolean(k, e.getBoolean("v"))
                    "i" -> ed.putInt(k, e.getInt("v"))
                    "l" -> ed.putLong(k, e.getLong("v"))
                    "f" -> ed.putFloat(k, e.getDouble("v").toFloat())
                    "s" -> ed.putString(k, e.getString("v"))
                    "S" -> {
                        val a = e.getJSONArray("v")
                        ed.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet())
                    }
                }
            }
            ed.apply()
        }
        return true
    }
}
