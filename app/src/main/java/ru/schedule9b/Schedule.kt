package ru.schedule9b

import java.time.LocalDateTime

object Schedule {
    private fun m(h: Int, mi: Int) = h * 60 + mi

    // Время звонков по умолчанию. Меняется в «Настройки → Время звонков».
    val defaultSlots = listOf(
        m(8, 15) to m(8, 55), m(9, 5) to m(9, 45), m(10, 5) to m(10, 45),
        m(11, 5) to m(11, 45), m(12, 5) to m(12, 45), m(12, 55) to m(13, 35),
        m(13, 55) to m(14, 35), m(14, 45) to m(15, 25), m(15, 35) to m(16, 15),
        m(16, 25) to m(17, 5), m(17, 10) to m(17, 50)
    )

    var slots: List<Pair<Int, Int>> = defaultSlots
        private set

    /** Суббота учебная только если включена в настройках. */
    var saturday = false
        private set
    val lastDay: Int get() = if (saturday) 6 else 5

    // 1 = понедельник ... 6 = суббота. Пустая строка = окно.
    private val defaults: Map<Int, List<String>> = mapOf(
        1 to listOf("Разговор о важном / БДК", "Русский язык", "Физика", "ОБЗР", "Математика", "Литература", "Физ-ра", "Вел. дост. Куб", "Ком. мир"),
        2 to listOf("Английский язык", "Химия", "Литература", "Математика", "История", "Математика", "География", "", "ТКК"),
        3 to listOf("Математика", "Биология", "Информатика", "Физика", "Обществознание", "Английский язык", "Проектная", "История и сов."),
        4 to listOf("Русский язык", "Биология", "Литература", "Химия", "История", "Математика", "Физ-ра", "Россия — мои горизонты"),
        5 to listOf("Труды", "География", "Физика", "Русский язык", "Английский язык", "Математика", "Физ-ра", "Практикум по геометрии"),
        6 to emptyList<String>()
    )

    /** Названия из школьного расписания по умолчанию: подсказка для распознавания. */
    val defaultSubjects: List<String> get() = defaults.values.flatten().filter { it.isNotEmpty() }.distinct()

    var days: Map<Int, List<String>> = defaults
        private set

    fun load(context: android.content.Context) {
        val p = context.getSharedPreferences("schedule", android.content.Context.MODE_PRIVATE)
        slots = p.getString("slots", null)?.let { parseSlots(it) } ?: defaultSlots
        saturday = p.getBoolean("sat", false)
        days = defaults.mapValues { (d, list) ->
            // названия дней, случайно попавшие в уроки при распознавании, отрезаем вместе с тем, что после них
            (p.getString("day$d", null)?.split("\n") ?: list).takeWhile { !ScheduleParser.isDayWord(it) }.take(slots.size)
        }
    }

    fun save(context: android.content.Context, day: Int, lessons: List<String>) {
        context.getSharedPreferences("schedule", android.content.Context.MODE_PRIVATE)
            .edit().putString("day$day", lessons.joinToString("\n")).apply()
        load(context)
    }

    fun saveSlots(context: android.content.Context, list: List<Pair<Int, Int>>?) {
        val e = context.getSharedPreferences("schedule", android.content.Context.MODE_PRIVATE).edit()
        if (list == null) e.remove("slots") else e.putString("slots", list.joinToString("\n") { "${hm(it.first)}-${hm(it.second)}" })
        e.apply()
        load(context)
    }

    fun slotsText(): String = slots.joinToString("\n") { "${hm(it.first)}-${hm(it.second)}" }

    /** «08:15-08:55» построчно. Null, если формат неверный или время идёт не по порядку. */
    fun parseSlots(t: String): List<Pair<Int, Int>>? {
        val re = Regex("(\\d{1,2})[:.](\\d{2})\\s*[-–—]\\s*(\\d{1,2})[:.](\\d{2})")
        val out = ArrayList<Pair<Int, Int>>()
        for (line in t.lines().map { it.trim() }.filter { it.isNotEmpty() }) {
            val g = re.find(line)?.groupValues ?: return null
            val a = g[1].toInt() * 60 + g[2].toInt()
            val b = g[3].toInt() * 60 + g[4].toInt()
            if (g[1].toInt() > 23 || g[3].toInt() > 23 || g[2].toInt() > 59 || g[4].toInt() > 59) return null
            if (b <= a || (out.isNotEmpty() && a < out.last().second)) return null
            out.add(a to b)
        }
        return out.ifEmpty { null }
    }

    fun setSaturday(context: android.content.Context, on: Boolean) {
        context.getSharedPreferences("schedule", android.content.Context.MODE_PRIVATE).edit().putBoolean("sat", on).apply()
        load(context)
    }

    fun hasLessons(d: Int) = days[d]?.any { it.isNotEmpty() } == true
    val isEmpty: Boolean get() = (1..lastDay).none { hasLessons(it) }

    /** Следующий учебный день после from (0 — с понедельника). -1, если расписание пустое. */
    fun nextDayWith(from: Int): Int {
        val n = lastDay
        for (k in 1..n) {
            val d = ((from - 1 + k) % n + n) % n + 1
            if (hasLessons(d)) return d
        }
        return -1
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
        val l = days[d] ?: return ""
        val i = l.indexOfFirst { it.isNotEmpty() }
        if (i < 0) return ""
        return "${short[d]}, ${i + 1} урок — ${l[i]}, ${hm(slots[i].first)}"
    }

    private fun firstSubj(d: Int) = days[d]?.firstOrNull { it.isNotEmpty() } ?: ""

    private fun nextNonEmpty(l: List<String>, from: Int): Int {
        for (j in from until l.size) if (l[j].isNotEmpty()) return j
        return -1
    }

    private fun nextText(d: Int) = if (d > 0) "Дальше: " + first(d) else ""

    fun compute(now: LocalDateTime): State {
        val today = now.toLocalDate()
        val holiday = Holidays.at(today)
        if (holiday != null) {
            return State("Каникулы", holiday.name, Holidays.back(holiday), null, today.plusDays(1).atTime(0, 1))
        }
        val st = lessons(now)
        val soon = Holidays.at(today.plusDays(1))
        return if (soon != null && st.countdownTo == null)
            State(st.kicker, st.title, "Завтра начинаются каникулы", null, st.changeAt)
        else st
    }

    private fun lessons(now: LocalDateTime): State {
        val dow = now.dayOfWeek.value
        val date = now.toLocalDate()
        fun at(min: Int) = date.atTime(min / 60, min % 60)
        val midnight = date.plusDays(1).atTime(0, 1)

        if (isEmpty) {
            return State("Расписание пустое", "Добавь уроки", "Сфоткай расписание или введи вручную", null, midnight)
        }
        if (dow > lastDay) {
            val nd = nextDayWith(0)
            return State(
                if (dow == 6) "Суббота" else "Воскресенье",
                if (dow == 6) "Казарла" else "Выходной",
                nextText(nd), null, midnight, subj = firstSubj(nd)
            )
        }
        if (!hasLessons(dow)) {
            val nd = nextDayWith(dow)
            return State("Сегодня", "Уроков нет", nextText(nd), null, midnight, subj = firstSubj(nd))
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
            val nd = nextDayWith(dow)
            return State("Сегодня всё", "Уроки закончились", nextText(nd), null, midnight, subj = firstSubj(nd))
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
        return State("Сегодня всё", "Уроки закончились", "", null, midnight)
    }
}
