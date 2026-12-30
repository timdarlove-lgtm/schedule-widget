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
    /** Что на виджете: 0 — ничего, 1 — цветок, 2 — глаз. */
    var art: Int
        get() = p.getInt("artMode", 1)
        set(v) = p.edit().putInt("artMode", v).apply()
    var clearPanel: Boolean
        get() = p.getBoolean("clearPanel", false)
        set(v) = p.edit().putBoolean("clearPanel", v).apply()
    var decor: Int
        get() = p.getInt("decor", 0)
        set(v) = p.edit().putInt("decor", v).apply()
    var theme: Int
        get() = p.getInt("theme", 0)
        set(v) = p.edit().putInt("theme", v).apply()
    var color: Int
        get() = p.getInt("color", 0)
        set(v) = p.edit().putInt("color", v).apply()
    var size: Int
        get() = p.getInt("size", 1)
        set(v) = p.edit().putInt("size", v).apply()

    var aiKey: String
        get() = p.getString("aiKey", "") ?: ""
        set(v) = p.edit().putString("aiKey", v.trim()).apply()

    fun hw(subject: String) = p.getString("hw:$subject", "") ?: ""
    fun setHw(subject: String, text: String) = p.edit().putString("hw:$subject", text.trim()).apply()
}
