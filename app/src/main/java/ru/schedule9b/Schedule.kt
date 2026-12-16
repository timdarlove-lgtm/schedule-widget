package ru.schedule9b

import java.time.LocalDateTime

object Schedule {
    private fun m(h: Int, mi: Int) = h * 60 + mi

    // Время уроков (одинаковое каждый день)
    val slots = listOf(
        m(8, 15) to m(8, 55), m(9, 5) to m(9, 45), m(10, 5) to m(10, 45),
        m(11, 5) to m(11, 45), m(12, 5) to m(12, 45), m(12, 55) to m(13, 35),
        m(13, 55) to m(14, 35), m(14, 45) to m(15, 25), m(15, 35) to m(16, 15),
        m(16, 25) to m(17, 5), m(17, 10) to m(17, 50)
    )

    // 1 = понедельник ... 5 = пятница. Пустая строка = окно.
    private val defaults = mapOf(
        1 to listOf("Разговор о важном / БДК", "Русский язык", "Физика", "ОБЗР", "Математика", "Литература", "Физ-ра", "Вел. дост. Куб", "Ком. мир"),
        2 to listOf("Английский язык", "Химия", "Литература", "Математика", "История", "Математика", "География", "", "ТКК"),
        3 to listOf("Математика", "Биология", "Информатика", "Физика", "Обществознание", "Английский язык", "Проектная", "История и сов."),
        4 to listOf("Русский язык", "Биология", "Литература", "Химия", "История", "Математика", "Физ-ра", "Россия — мои горизонты"),
        5 to listOf("Труды", "География", "Физика", "Русский язык", "Английский язык", "Математика", "Физ-ра", "Практикум по геометрии")
    )

    var days: Map<Int, List<String>> = defaults
        private set

    fun load(context: android.content.Context) {
        val p = context.getSharedPreferences("schedule", android.content.Context.MODE_PRIVATE)
        days = defaults.mapValues { (d, list) -> p.getString("day$d", null)?.split("\n") ?: list }
    }

    fun save(context: android.content.Context, day: Int, lessons: List<String>) {
        context.getSharedPreferences("schedule", android.content.Context.MODE_PRIVATE)
            .edit().putString("day$day", lessons.joinToString("\n")).apply()
        load(context)
    }

    private val short = listOf("", "Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
    fun hm(x: Int) = "%02d:%02d".format(x / 60, x % 60)

    class State(
        val kicker: String,
        val title: String,
        val next: String,
        val countdownTo: LocalDateTime?,
        val changeAt: LocalDateTime,
        val cur: Int = -1,
        val subj: String = ""
    )

    private fun first(d: Int): String {
        val l = days[d]!!
        val i = l.indexOfFirst { it.isNotEmpty() }
        return "${short[d]}, ${i + 1} урок — ${l[i]}, ${hm(slots[i].first)}"
    }

    private fun firstSubj(d: Int) = days[d]!!.first { it.isNotEmpty() }

    private fun nextNonEmpty(l: List<String>, from: Int): Int {
        for (j in from until l.size) if (l[j].isNotEmpty()) return j
        return -1
    }

    fun compute(now: LocalDateTime): State {
        val dow = now.dayOfWeek.value
        val date = now.toLocalDate()
        fun at(min: Int) = date.atTime(min / 60, min % 60)
        val midnight = date.plusDays(1).atTime(0, 1)

        if (dow >= 6) {
            return State(
                if (dow == 6) "Суббота" else "Воскресенье",
                if (dow == 6) "Казарла 😄" else "Выходной",
                "Дальше: " + first(1), null, midnight, subj = firstSubj(1)
            )
        }
        val l = days[dow]!!
        val last = l.indexOfLast { it.isNotEmpty() }
        val sec = now.toLocalTime().toSecondOfDay()

        if (sec < slots[nextNonEmpty(l, 0)].first * 60) {
            // первым уроком может быть окно
            val f = nextNonEmpty(l, 0)
            return State(
                "До начала уроков", "${f + 1} урок — ${l[f]}",
                "Начало в ${hm(slots[f].first)}", at(slots[f].first), at(slots[f].first), subj = l[f]
            )
        }
        if (sec >= slots[last].second * 60) {
            val nd = if (dow >= 5) 1 else dow + 1
            return State("Сегодня всё", "Уроки закончились 🎉", "Дальше: " + first(nd), null, midnight, subj = firstSubj(nd))
        }
        for (i in 0..last) {
            val (s, e) = slots[i]
            if (sec >= s * 60 && sec < e * 60) {
                val nx = nextNonEmpty(l, i + 1)
                val nextText = if (nx >= 0) "Дальше: ${nx + 1} урок — ${l[nx]}, ${hm(slots[nx].first)}" else ""
                return if (l[i].isNotEmpty())
                    State("${i + 1} урок · до звонка", l[i], nextText, at(e), at(e), i, l[i])
                else
                    State("Окно · до звонка", "Окно", nextText, at(e), at(e), i)
            }
            if (sec < s * 60) {
                val title = if (l[i].isNotEmpty()) "Скоро ${i + 1} урок" else "Скоро окно"
                val nx = nextNonEmpty(l, i)
                return State(if (l[i].isNotEmpty()) "Перемена · до ${i + 1} урока" else "Перемена · до окна", title, "${l[nx]}, ${hm(slots[nx].first)}", at(s), at(s), subj = l[nx])
            }
        }
        return State("Сегодня всё", "Уроки закончились 🎉", "", null, midnight)
    }
}
