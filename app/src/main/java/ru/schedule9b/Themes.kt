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
        Theme("Хакер", "#06200F", "#020A05", "#0A1A10", "#08150D", "#123020", "#39FF6A", "#39FF6A", 3),
        Theme("Закат", "#4A1942", "#140A1A", "#25112B", "#1E0E24", "#3A1A40", "#FF9A5A", "#FFC9A0", 2),
        Theme("Океан", "#0A3A5C", "#050F1A", "#0B2238", "#091B2D", "#143554", "#4DD0E1", "#A8F0FF", 0),
        Theme("Сакура", "#4A1A33", "#150811", "#2A1020", "#220C19", "#40182F", "#FF8FC0", "#FFC2DD", 0),
        Theme("Мята", "#0C3B33", "#04110F", "#0A2823", "#08201C", "#123D35", "#5CF2C0", "#B6FFE8", 2),
        Theme("Лава", "#4A1A0A", "#140703", "#2A1209", "#220E07", "#3F1C0F", "#FF6A2B", "#FFB27A", 2),
        Theme("Лес", "#10331C", "#050F08", "#0C2415", "#091D11", "#14402A", "#5CD66B", "#CFFFD6", 0),
        Theme("Графит", "#2F323A", "#0E0F12", "#1B1D22", "#16181C", "#2A2D34", "#E6E8EE", "#FFFFFF", 0),
        Theme("Золото", "#3D2E0B", "#120D03", "#22190A", "#1C1408", "#3A2B0F", "#FFC93C", "#FFE29A", 2),
        Theme("Кофе", "#3B2A20", "#120C08", "#241912", "#1D140E", "#3A281C", "#E0B48A", "#F3D9BD", 0),
        Theme("Электро", "#0A1B5C", "#040A1F", "#0B1640", "#0A1236", "#16296B", "#3D7BFF", "#8FB4FF", 1),
        Theme("Лайм", "#243D0A", "#0A1203", "#182A09", "#132207", "#2B4A10", "#C6F135", "#E4FF9A", 2)
    )

    fun current(context: Context) = list[Prefs(context).theme]
}
