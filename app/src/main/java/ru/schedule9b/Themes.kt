package ru.schedule9b

import android.content.Context
import android.graphics.Color

// particles: 0 снег, 1 неоновые полосы, 2 искры вверх, 3 цифры
class Theme(
    val name: String, top: String, bg: String, card: String, row: String,
    chip: String, accent: String, fx: String, val particles: Int
) {
    val top = Color.parseColor(top)
    val bg = Color.parseColor(bg)
    val card = Color.parseColor(card)
    val row = Color.parseColor(row)
    val chip = Color.parseColor(chip)
    val accent = Color.parseColor(accent)
    val fx = Color.parseColor(fx)
}

object Themes {
    val list = listOf(
        Theme("Классика", "#1B2A55", "#0D1220", "#14213D", "#171E33", "#222B47", "#FFD23F", "#FFFFFF", 0),
        Theme("Киберпанк", "#2A0A4A", "#0B0614", "#1A0F2E", "#160D26", "#2D1B4E", "#FCEE0A", "#00F0FF", 1),
        Theme("Красный неон", "#3A0A14", "#0E0A0D", "#1C1216", "#181014", "#2E1A20", "#FA1E4E", "#FA1E4E", 2),
        Theme("Ультрафиолет", "#2B1066", "#0F0824", "#1D1240", "#180F36", "#33216B", "#B78CFF", "#D6BBFF", 2),
        Theme("Хакер", "#06200F", "#020A05", "#0A1A10", "#08150D", "#123020", "#39FF6A", "#39FF6A", 3)
    )

    fun current(context: Context) = list[Prefs(context).theme]
}
