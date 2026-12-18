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
        Theme("Лайм", "#243D0A", "#0A1203", "#182A09", "#132207", "#2B4A10", "#C6F135", "#E4FF9A", 2),
        Theme("Арктика", "#1B3A4B", "#060F14", "#0E2530", "#0B1E28", "#173545", "#7FDBFF", "#E0F7FF", 0),
        Theme("Космос", "#1A1040", "#05030F", "#120A2E", "#0E0826", "#231657", "#9D7BFF", "#E3D9FF", 0),
        Theme("Персик", "#5A2A20", "#1A0A08", "#301510", "#28100C", "#4A2118", "#FFB59A", "#FFD9CC", 0),
        Theme("Бордо", "#4A0F1E", "#14040A", "#2B0A13", "#22070F", "#421420", "#FF6B81", "#FFB3BF", 2),
        Theme("Сталь", "#2B3440", "#0C0F13", "#181E26", "#131820", "#252E3A", "#A8C0D8", "#DCE8F5", 1),
        Theme("Мандарин", "#4A2A06", "#140A02", "#2A1706", "#221204", "#3F2409", "#FF9F1C", "#FFD08A", 2),
        // По-пацански
        Theme("Решала", "#1C1C1C", "#050505", "#111111", "#0C0C0C", "#232323", "#D4AF37", "#F5D76E", 2),
        Theme("Общак", "#0F3D26", "#03120B", "#0A2A1A", "#082213", "#124A30", "#E6C65C", "#F3E3A0", 0),
        Theme("Зона", "#34373C", "#0D0E10", "#1C1E22", "#17191C", "#2C2F34", "#E03A3A", "#FF8080", 1),
        Theme("Район", "#2A2F3A", "#07080B", "#14171E", "#10131A", "#222733", "#FF8A00", "#FFC266", 0),
        Theme("Воровской", "#2A0A0A", "#080202", "#180606", "#130404", "#2E0D0D", "#FF2D2D", "#FF7A7A", 2),
        Theme("Бархат", "#3A0D1A", "#0E0307", "#240812", "#1D060E", "#3A101E", "#E8C170", "#F6DDA0", 0),
        Theme("Цепь", "#0D1B3A", "#030812", "#09142B", "#071023", "#12234A", "#F2C14E", "#FFE9A8", 2),
        Theme("Малиновый пиджак", "#5A0A33", "#17030E", "#33081D", "#290617", "#4D0F2B", "#F5C451", "#FFE08A", 2)
    )

    /** С какой темы начинается раздел «По-пацански». */
    val gangStart: Int get() = list.indexOfFirst { it.name == "Решала" }

    fun current(context: Context) = list[Prefs(context).theme]
}
