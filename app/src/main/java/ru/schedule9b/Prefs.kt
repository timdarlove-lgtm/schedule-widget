package ru.schedule9b

import android.content.Context

class Prefs(context: Context) {
    private val p = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var showHw: Boolean
        get() = p.getBoolean("showHw", false)
        set(v) = p.edit().putBoolean("showHw", v).apply()
    var writeHw: Boolean
        get() = p.getBoolean("writeHw", false)
        set(v) = p.edit().putBoolean("writeHw", v).apply()
    var snow: Boolean
        get() = p.getBoolean("snow", true)
        set(v) = p.edit().putBoolean("snow", v).apply()
    var theme: Int
        get() = p.getInt("theme", 0)
        set(v) = p.edit().putInt("theme", v).apply()
    var color: Int
        get() = p.getInt("color", 0)
        set(v) = p.edit().putInt("color", v).apply()
    var size: Int
        get() = p.getInt("size", 1)
        set(v) = p.edit().putInt("size", v).apply()

    var diaryUrl: String
        get() = p.getString("diaryUrl", "https://myschool.gosuslugi.ru") ?: "https://myschool.gosuslugi.ru"
        set(v) = p.edit().putString("diaryUrl", v.trim()).apply()

    var aiKey: String
        get() = p.getString("aiKey", "") ?: ""
        set(v) = p.edit().putString("aiKey", v.trim()).apply()

    fun hw(subject: String) = p.getString("hw:$subject", "") ?: ""
    fun setHw(subject: String, text: String) = p.edit().putString("hw:$subject", text.trim()).apply()
}
