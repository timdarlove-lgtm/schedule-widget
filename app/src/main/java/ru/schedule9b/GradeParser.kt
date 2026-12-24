package ru.schedule9b

/**
 * Разбор строк дневника, где рядом с оценкой стоят баллы (вес):
 * «5(6)», «5/6», «6б 5», «5 6б», «Оценка: 5 Балл: 6», колонки «балл оценка», просто «5 4 3».
 * Вес 0 значит «на фото не указан».
 */
object GradeParser {
    private const val B = "(?:балл[а-я]*|бал[а-я]*|б\\.|б(?![а-я]))"

    private val noise = listOf(
        Regex("(?<!\\d)\\d{1,2}\\.\\d{1,2}(\\.\\d{2,4})?(?!\\d)"),          // даты
        Regex("(?<!\\d)\\d{1,2}\\s*(янв|фев|мар|апр|мая|июн|июл|авг|сен|окт|ноя|дек)[а-я]*"),
        Regex("\\d{1,2}:\\d{2}"),                                            // время
        Regex("(?<!\\d)\\d[.,]\\d{1,2}(?!\\d)"),                             // средний балл
        Regex("\\d+\\s*из\\s*\\d+"),
        Regex("\\d+\\s*%")
    )
    private val bracket = Regex("(?<!\\d)([2-5])\\s*[(\\[/*×хx]\\s*(\\d{1,3})\\s*(?:$B)?\\s*[)\\]]?")
    private val weightFirst = Regex("(?<!\\d)(\\d{1,3})\\s*$B\\s*[-–—:=,]?\\s*(?:оценк[а-я]*\\s*:?\\s*)?([2-5])(?!\\d)")
    private val gradeFirst = Regex("(?<!\\d)([2-5])(?!\\d)\\s*[-–—:=,]?\\s*(?:балл[а-я]*\\s*:?\\s*)?(\\d{1,3})\\s*$B")
    private val labelsW = Regex("(?:балл[а-я]*|вес)\\s*:?\\s*(\\d{1,3}).{0,12}?оценк[а-я]*\\s*:?\\s*([2-5])")
    private val labelsG = Regex("оценк[а-я]*\\s*:?\\s*([2-5]).{0,12}?(?:балл[а-я]*|вес)\\s*:?\\s*(\\d{1,3})")

    private fun int(m: MatchResult, i: Int) = m.groupValues[i].toInt()

    /** order: 1 — в таблице сначала колонка баллов, 2 — сначала оценка, 0 — неизвестно. */
    fun grades(line: String, order: Int = 0): List<Pair<Int, Int>> {
        var s = line.lowercase()
        for (r in noise) s = r.replace(s, " ")

        val lw = labelsW.findAll(s).map { int(it, 2) to int(it, 1) }.toList()
        if (lw.isNotEmpty()) return lw
        val lg = labelsG.findAll(s).map { int(it, 1) to int(it, 2) }.toList()
        if (lg.isNotEmpty()) return lg

        val br = bracket.findAll(s).map { int(it, 1) to int(it, 2) }.toList()
        if (br.isNotEmpty()) return br + plain(bracket.replace(s, " "))

        val wf = weightFirst.find(s)
        val gf = gradeFirst.find(s)
        if (gf != null && (wf == null || gf.range.first < wf.range.first)) {
            return gradeFirst.findAll(s).map { int(it, 1) to int(it, 2) }.toList() + plain(gradeFirst.replace(s, " "))
        }
        if (wf != null) {
            return weightFirst.findAll(s).map { int(it, 2) to int(it, 1) }.toList() + plain(weightFirst.replace(s, " "))
        }

        val nums = Regex("(?<!\\d)\\d{1,3}(?!\\d)").findAll(s).map { it.value.toInt() }.toList()
        if (nums.size == 2) {
            val a = nums[0]
            val b = nums[1]
            if (order == 1 && b in 2..5) return listOf(b to a)
            if (order == 2 && a in 2..5) return listOf(a to b)
            if (a in 2..5 && b > 5) return listOf(a to b)
            if (b in 2..5 && a > 5) return listOf(b to a)
        }
        return plain(s)
    }

    private fun plain(s: String): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>()
        for (t in s.split(Regex("\\s+"))) {
            val d = t.filter { it.isDigit() }
            if (d.isEmpty() || d.length > 6 || t.any { it.isLetter() }) continue
            if (d.all { it in '2'..'5' }) d.forEach { out.add((it - '0') to 0) }
            else if (d.length in 2..3 && d[0] in '2'..'5') {
                // мелкая цифра веса рядом с оценкой распознаётся слитно: «56» это 5 с весом 6
                val w = d.drop(1).toInt()
                if (w > 0) out.add((d[0] - '0') to w)
            }
        }
        return out
    }

    private val stop = listOf("балл", "бал", "оценк", "контрол", "самост", "провер", "ответ", "диктант", "работ", "урок",
        "вес", "средн", "итог", "четверт", "тема", "дата", "домаш", "тест", "сочинен", "изложен", "практич", "лаборат", "зачет")

    private fun isStop(word: String) = Subjects.norm(word).let { n -> n.length < 3 || stop.any { n.startsWith(it) } }

    private class Row(val subject: String?, val unknown: String?, val grades: List<Pair<Int, Int>>)

    /** Все строки фото → предмет и его оценки. fallback — предмет, если на фото он не назван. */
    fun parse(lines: List<String>, known: List<String>, fallback: String): Map<String, List<Pair<Int, Int>>> {
        var order = 0
        for (l in lines) {
            val t = l.lowercase()
            val b = t.indexOf("балл")
            val g = t.indexOf("оценк")
            if (b >= 0 && g >= 0 && t.none { it.isDigit() }) order = if (b < g) 1 else 2
        }
        val rows = lines.map { line ->
            val words = line.split(Regex("\\s+")).filter { w -> w.any { it.isLetter() } && w.none { it.isDigit() } }
            var best: Subjects.Match? = null
            for (i in words.indices) for (k in 1..3) {
                if (i + k > words.size) break
                val part = words.subList(i, i + k).joinToString(" ")
                if (isStop(words[i])) continue
                val m = Subjects.match(part, known) ?: continue
                val o = best
                if (m.score >= 0.7 && (o == null || m.score > o.score)) best = m
            }
            val first = words.firstOrNull()
            val unknown = if (best == null && first != null && !isStop(first) && first.length > 3 && first[0].isUpperCase()) first else null
            Row(best?.name, unknown, grades(line, order))
        }
        val named = rows.mapNotNull { it.subject }.distinct()
        val result = LinkedHashMap<String, MutableList<Pair<Int, Int>>>()
        if (named.size <= 1) {
            // страница по одному предмету: все оценки его
            val name = named.firstOrNull() ?: fallback
            val all = rows.flatMap { it.grades }
            if (all.isNotEmpty()) result[name] = all.toMutableList()
            return result
        }
        var last: String? = null
        for (r in rows) {
            val name = r.subject ?: r.unknown ?: last
            if (r.subject != null || r.unknown != null) last = name
            if (name != null && r.grades.isNotEmpty()) result.getOrPut(name) { ArrayList() }.addAll(r.grades)
        }
        return result
    }
}
