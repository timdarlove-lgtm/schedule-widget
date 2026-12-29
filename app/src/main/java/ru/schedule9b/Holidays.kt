package ru.schedule9b

import java.time.LocalDate

/** Школьные каникулы России на 2026/2027 год (рекомендации Минпросвещения, обучение по четвертям). */
object Holidays {
    class Break(val name: String, val from: LocalDate, val to: LocalDate)

    private val list = listOf(
        Break("Осенние каникулы", LocalDate.of(2026, 10, 26), LocalDate.of(2026, 11, 3)),
        Break("Зимние каникулы", LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 10)),
        Break("Весенние каникулы", LocalDate.of(2027, 3, 27), LocalDate.of(2027, 4, 4)),
        Break("Летние каникулы", LocalDate.of(2027, 5, 27), LocalDate.of(2027, 8, 31))
    )

    fun at(d: LocalDate): Break? = list.firstOrNull { d >= it.from && d <= it.to }

    private val months = listOf("января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря")

    fun back(b: Break): String {
        val d = b.to.plusDays(1)
        return "В школу ${d.dayOfMonth} ${months[d.monthValue - 1]}"
    }
}
