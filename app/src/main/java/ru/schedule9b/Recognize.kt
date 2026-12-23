package ru.schedule9b

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.Closeable
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Названия школьных предметов: нечёткое сравнение, сокращения, исправление опечаток распознавания. */
object Subjects {
    private class Def(val name: String, val aliases: List<String>)

    private val defs = listOf(
        Def("Математика", listOf("матем", "мат")),
        Def("Алгебра", listOf("алг")),
        Def("Геометрия", listOf("геом")),
        Def("Вероятность и статистика", listOf("вер и стат", "теория вероятностей")),
        Def("Русский язык", listOf("рус яз", "русск яз", "русский", "рус")),
        Def("Литература", listOf("лит", "лит-ра", "литер", "чтение", "литературное чтение")),
        Def("Английский язык", listOf("англ яз", "англ", "английский", "иностранный язык", "ин яз")),
        Def("Немецкий язык", listOf("нем яз", "немецкий")),
        Def("Французский язык", listOf("франц", "французский")),
        Def("История", listOf("ист", "история россии", "всеобщая история")),
        Def("Обществознание", listOf("общ", "общество", "обществ")),
        Def("География", listOf("геогр", "гео")),
        Def("Биология", listOf("биол", "био")),
        Def("Физика", emptyList()),
        Def("Химия", listOf("хим")),
        Def("Информатика", listOf("информ", "инф", "икт")),
        Def("Физ-ра", listOf("физра", "физкультура", "физическая культура", "физ культура", "физвоспитание")),
        Def("ОБЗР", listOf("обж", "основы безопасности и защиты родины", "основы безопасности жизнедеятельности")),
        Def("Технология", listOf("технол", "труд", "трудовое обучение")),
        Def("Музыка", listOf("муз")),
        Def("ИЗО", listOf("изобразительное искусство", "рисование")),
        Def("МХК", listOf("мировая художественная культура")),
        Def("Окружающий мир", listOf("окр мир")),
        Def("Разговоры о важном", listOf("разговор о важном", "разг о важном")),
        Def("Россия — мои горизонты", listOf("россия мои горизонты", "мои горизонты", "россия мои гор")),
        Def("Классный час", listOf("кл час", "классный")),
        Def("Родной язык", listOf("родн яз", "родной")),
        Def("Проектная деятельность", listOf("проект", "индивидуальный проект", "проектная")),
        Def("Астрономия", listOf("астр")),
        Def("Черчение", listOf("черч")),
        Def("Факультатив", listOf("факульт")),
        Def("Элективный курс", listOf("элективы", "электив"))
    )

    fun norm(s: String): String = s.lowercase().replace('ё', 'е').filter { it.isLetter() }

    private val index: List<Pair<String, String>> by lazy {
        defs.flatMap { d -> (d.aliases + d.name).map { norm(it) to d.name } }
    }

    fun lev(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                cur[j] = min(min(prev[j] + 1, cur[j - 1] + 1), prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            prev = cur
        }
        return prev[b.length]
    }

    fun sim(a: String, b: String): Double {
        val m = max(a.length, b.length)
        return if (m == 0) 1.0 else 1.0 - lev(a, b).toDouble() / m
    }

    class Match(val name: String, val score: Double)

    private fun bestCanon(n: String): Match? {
        var best: Match? = null
        for ((cand, name) in index) {
            var sc = sim(n, cand)
            if (n.length >= 3 && cand.length > n.length && cand.startsWith(n) && n.length * 2 >= cand.length) sc = max(sc, 0.8)
            val b = best
            if (b == null || sc > b.score) best = Match(name, sc)
        }
        return best
    }

    /** known — предметы, которые уже есть у человека в расписании: их написание в приоритете. */
    fun match(raw: String, known: List<String> = emptyList()): Match? {
        val n = norm(raw)
        if (n.length < 2) return null
        var own: Match? = null
        for (k in known) {
            val sc = sim(n, norm(k))
            val o = own
            if (sc >= 0.75 && (o == null || sc > o.score)) own = Match(k, sc)
        }
        if (own == null && n.length >= 4) {
            val hits = (known.map { norm(it) to it } + index)
                .filter { it.first.contains(n) && n.length * 2 >= it.first.length }
                .map { it.second }.distinct()
            if (hits.size == 1) own = Match(hits[0], 0.72)
        }
        val b = bestCanon(n) ?: return own
        val mine = own
        if (mine != null && mine.score >= b.score) return mine
        for (k in known) {
            val kb = bestCanon(norm(k))
            if (kb != null && kb.name == b.name && kb.score >= 0.85) return Match(k, b.score)
        }
        return b
    }

    /** Предмет в начале списка слов: лучше всего совпавшая группа из 1–3 слов. */
    fun bestPrefix(toks: List<String>, known: List<String>, maxK: Int = 3): Pair<Match, Int>? {
        var best: Pair<Match, Int>? = null
        for (k in 1..min(maxK, toks.size)) {
            val m = match(toks.take(k).joinToString(" "), known) ?: continue
            val b = best
            if (b == null || m.score > b.first.score + 1e-9) best = m to k
        }
        val b = best ?: return null
        var k = b.second
        while (k < toks.size && norm(toks[k]) in setOf("яз", "язык")) k++
        return b.first to k
    }

    private val reTime = Regex("\\d{1,2}[:.]\\d{2}(\\s*[-–—]\\s*\\d{1,2}[:.]\\d{2})?")
    private val reParen = Regex("\\([^)]*\\)")
    private val reRoom = Regex("каб(инет)?\\.?\\s*\\d+[а-я]?", RegexOption.IGNORE_CASE)
    private val reTeacher = Regex("[А-ЯЁ][а-яё]+\\s+[А-ЯЁ]\\.\\s?[А-ЯЁ]?\\.?")
    private val reJunk = Regex("[|_\\[\\]{}~=<>]")
    private val reLead = Regex("^[\\s\\d.)|:–—-]+")
    private val reTail = Regex("\\s+\\d{1,3}[а-яА-Я]?$")
    private val reSpaces = Regex("\\s+")

    /** Убирает время, кабинеты, фамилии учителей, номера и мусорные знаки. */
    fun cleanLesson(s: String): String {
        var t = reTime.replace(s, " ")
        t = reParen.replace(t, " ")
        t = reRoom.replace(t, " ")
        t = reTeacher.replace(t, " ")
        t = reJunk.replace(t, " ")
        t = reLead.replace(t, "")
        t = reTail.replace(t, "")
        t = reSpaces.replace(t, " ")
        return t.trim { it in " .,;:-–—" }
    }
}

/** Фото в текст: подготовка изображения, Tesseract, фильтр мусора. */
object Ocr {
    class Word(val text: String, val l: Int, val t: Int, val r: Int, val b: Int, val conf: Int) {
        val cx: Float get() = (l + r) / 2f
        val cy: Float get() = (t + b) / 2f
        val h: Int get() = b - t
    }

    class Line(val words: MutableList<Word>, var cy: Float) {
        fun text() = words.joinToString(" ") { it.text }
    }

    class Result(val text: String, val words: List<Word>, val conf: Int)

    // ---------- загрузка фото с учётом поворота камеры ----------

    fun loadBitmap(ctx: Context, uri: Uri, maxSide: Int): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val big = max(info.size.width, info.size.height)
                if (big > maxSide) d.setTargetSize(info.size.width * maxSide / big, info.size.height * maxSide / big)
            }.copy(Bitmap.Config.ARGB_8888, false)
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val o = BitmapFactory.Options().apply { inSampleSize = sample }
        var bmp = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, o)!! }
        val rot = runCatching {
            ctx.contentResolver.openInputStream(uri)!!.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                    6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f
                }
            }
        }.getOrDefault(0f)
        if (rot != 0f) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rot) }, true)
        return bmp
    }

    // ---------- подготовка изображения ----------

    fun rotate(b: Bitmap, deg: Float): Bitmap {
        if (deg % 90f == 0f) {
            return Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(deg) }, true)
        }
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        c.drawBitmap(b, Matrix().apply { postRotate(deg, b.width / 2f, b.height / 2f) }, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /**
     * Серый, выравнивание неровного света (деление на локальное среднее), контраст,
     * поворот тёмных скриншотов в светлые, исправление наклона.
     */
    fun prepare(src: Bitmap): Bitmap {
        val big = max(src.width, src.height)
        val scale = when {
            big > 2000 -> 2000f / big
            big < 1400 -> min(2f, 1600f / big)
            else -> 1f
        }
        val bmp = if (scale != 1f) Bitmap.createScaledBitmap(src, max(1, (src.width * scale).toInt()), max(1, (src.height * scale).toInt()), true) else src
        val w = bmp.width
        val h = bmp.height
        val g = IntArray(w * h)
        bmp.getPixels(g, 0, w, 0, 0, w, h)
        var sum = 0L
        for (i in g.indices) {
            val c = g[i]
            val v = (((c shr 16) and 255) * 299 + ((c shr 8) and 255) * 587 + (c and 255) * 114) / 1000
            g[i] = v
            sum += v
        }
        if (sum / g.size < 110) for (i in g.indices) g[i] = 255 - g[i]

        val iw = w + 1
        val integ = IntArray(iw * (h + 1))
        for (y in 0 until h) {
            var row = 0
            for (x in 0 until w) {
                row += g[y * w + x]
                integ[(y + 1) * iw + x + 1] = integ[y * iw + x + 1] + row
            }
        }
        val half = max(12, w / 24)
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = max(0, y - half)
            val y1 = min(h, y + half + 1)
            for (x in 0 until w) {
                val x0 = max(0, x - half)
                val x1 = min(w, x + half + 1)
                val area = (x1 - x0) * (y1 - y0)
                val s = integ[y1 * iw + x1] - integ[y0 * iw + x1] - integ[y1 * iw + x0] + integ[y0 * iw + x0]
                val mean = max(1, s / area)
                val ratio = g[y * w + x] * 100 / mean
                out[y * w + x] = ((ratio - 55) * 255 / 40).coerceIn(0, 255)
            }
        }
        val angle = estimateSkew(out, w, h)
        for (i in g.indices) {
            val v = out[i]
            g[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val res = Bitmap.createBitmap(g, w, h, Bitmap.Config.ARGB_8888)
        return if (abs(angle) >= 0.4f) rotate(res, angle) else res
    }

    // Наклон текста: угол, при котором тёмные точки лучше всего собираются в строки
    private fun estimateSkew(v: IntArray, w: Int, h: Int): Float {
        val step = max(1, w / 600)
        val px = IntArray((w / step + 1) * (h / step + 1))
        val py = IntArray(px.size)
        var n = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                if (v[y * w + x] < 110) { px[n] = x; py[n] = y; n++ }
                x += step
            }
            y += step
        }
        if (n < 200) return 0f
        val bins = IntArray((h + w) / step + 16)
        val off = (w * 0.11 / step).toInt() + 2
        var bestA = 0f
        var bestS = -1.0
        var a = -6.0f
        while (a <= 6.001f) {
            val rad = Math.toRadians(a.toDouble())
            val c = cos(rad)
            val s = sin(rad)
            java.util.Arrays.fill(bins, 0)
            for (i in 0 until n) {
                val yy = ((py[i] * c + px[i] * s) / step).toInt() + off
                if (yy >= 0 && yy < bins.size) bins[yy]++
            }
            var score = 0.0
            for (i in 1 until bins.size) {
                val d = (bins[i] - bins[i - 1]).toDouble()
                score += d * d
            }
            if (score > bestS) { bestS = score; bestA = a }
            a += 0.5f
        }
        return if (abs(bestA) < 0.4f) 0f else bestA
    }

    // ---------- линии таблицы ----------

    class Grid(val xs: List<Int>, val ys: List<Int>) {
        val cells: Int get() = max(0, xs.size - 1) * max(0, ys.size - 1)
        val isTable: Boolean get() = xs.size >= 3 && ys.size >= 3 && cells <= 90
    }

    /** Стирает рамки и линии (из-за них появляются «| _ ]» и случайные буквы) и запоминает сетку таблицы. */
    fun removeLines(src: Bitmap): Pair<Bitmap, Grid> {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val dark = BooleanArray(w * h) { (px[it] and 255) < 150 }
        val mask = BooleanArray(w * h)
        val minH = max(80, w / 10)
        val minV = max(80, h / 16)
        val longH = ArrayList<Int>()
        val longV = ArrayList<Int>()

        for (y in 1 until h - 1) {
            var x = 0
            var longest = 0
            while (x < w) {
                if (!(dark[y * w + x] || dark[(y - 1) * w + x] || dark[(y + 1) * w + x])) { x++; continue }
                var e = x
                while (e < w && (dark[y * w + e] || dark[(y - 1) * w + e] || dark[(y + 1) * w + e])) e++
                if (e - x >= minH) for (i in x until e) {
                    mask[y * w + i] = true; mask[(y - 1) * w + i] = true; mask[(y + 1) * w + i] = true
                }
                longest = max(longest, e - x)
                x = e
            }
            if (longest >= w * 35 / 100) longH.add(y)
        }
        for (x in 1 until w - 1) {
            var y = 0
            var longest = 0
            while (y < h) {
                if (!(dark[y * w + x] || dark[y * w + x - 1] || dark[y * w + x + 1])) { y++; continue }
                var e = y
                while (e < h && (dark[e * w + x] || dark[e * w + x - 1] || dark[e * w + x + 1])) e++
                if (e - y >= minV) for (i in y until e) {
                    mask[i * w + x] = true; mask[i * w + x - 1] = true; mask[i * w + x + 1] = true
                }
                longest = max(longest, e - y)
                y = e
            }
            if (longest >= max(200, h / 5)) longV.add(x)
        }
        for (i in px.indices) if (mask[i]) px[i] = Color.WHITE
        val out = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        return out to Grid(cluster(longV), cluster(longH))
    }

    // соседние строки пикселей одной толстой линии сводим в одну координату
    private fun cluster(v: List<Int>): List<Int> {
        val res = ArrayList<Int>()
        var start = -100
        var last = -100
        for (p in v) {
            if (p - last > 10) {
                if (last >= 0) res.add((start + last) / 2)
                start = p
            }
            last = p
        }
        if (last >= 0) res.add((start + last) / 2)
        return res
    }

    // ---------- чтение ----------

    /** Читает фото несколькими способами и берёт лучший результат. known — предметы, которые могут встретиться. */
    fun scan(ctx: Context, src: Bitmap, table: Boolean, withEng: Boolean, known: List<String> = emptyList()): Result {
        val raw = prepare(src)
        val (clean, grid) = removeLines(raw)
        OcrEngine(ctx, withEng).use { eng ->
            // таблица расписания: каждую клетку читаем отдельно
            if (table && grid.isTable) {
                val cells = eng.runCells(clean, raw, grid, known)
                if (good(cells) >= 6) return cells
            }
            var image = clean
            var best = eng.run(clean, 3)
            if (table) {
                val r = eng.run(clean, 11)
                if (good(r) > good(best)) best = r
            }
            if (best.conf < 45) {
                for (deg in intArrayOf(90, 270)) {
                    val turned = rotate(clean, deg.toFloat())
                    val r = eng.run(turned, 3)
                    if (good(r) > good(best)) { best = r; image = turned }
                }
            }
            if (!table) return best
            // сомнительные строки вырезаем, увеличиваем и читаем ещё раз
            val words = refine(eng, image, if (image === clean) raw else image, best.words, known)
            return Result(words.joinToString(" ") { it.text }, words, best.conf)
        }
    }

    /** Насколько строка похожа на предмет или день недели (0..1). */
    fun quality(t: String, known: List<String>): Double {
        val c = Subjects.cleanLesson(t)
        if (c.isEmpty()) return 0.0
        if (ScheduleParser.dayOf(c.split(" ")[0]) > 0) return 1.0
        return Subjects.match(c, known)?.score ?: 0.0
    }

    private fun refine(eng: OcrEngine, clean: Bitmap, raw: Bitmap, words: List<Word>, known: List<String>): List<Word> {
        // берём все слова, даже неуверенные: иначе от «Физики» остаётся «зи»
        val all = words.filter { w -> w.text.any { it.isLetterOrDigit() } && w.h > 6 }
        if (all.isEmpty()) return words
        val medH = median(all.map { it.h.toFloat() }).let { if (it > 0f) it else 20f }
        val segments = ArrayList<List<Word>>()
        for (line in groupLines(all, medH)) {
            var cur = ArrayList<Word>()
            for (w in line.words) {
                val prev = cur.lastOrNull()
                if (prev != null && (w.l - prev.r > medH * 1.6f || isNumber(w) || isNumber(prev))) {
                    segments.add(cur)
                    cur = ArrayList()
                }
                cur.add(w)
            }
            if (cur.isNotEmpty()) segments.add(cur)
        }
        val out = ArrayList<Word>()
        var rereads = 0
        for (seg in segments) {
            if (seg.size == 1 && isNumber(seg[0])) { out.add(seg[0]); continue }
            val l = seg.minOf { it.l }
            val t = seg.minOf { it.t }
            val r = seg.maxOf { it.r }
            val b = seg.maxOf { it.b }
            var text = seg.joinToString(" ") { it.text }
            var conf = seg.sumOf { it.conf } / seg.size
            var q = quality(text, known)
            if (q < 0.85 && rereads < 70) {
                rereads++
                val h = max(b - t, medH.toInt())
                for (img in listOf(clean, raw)) {
                    val got = eng.readRegion(img, l - h * 3 / 2, t - h / 3, r + h * 3 / 2, b + h / 3, h, 7)
                    val gq = quality(got.first, known)
                    if (gq > q + 0.02) { q = gq; text = got.first; conf = got.second }
                    if (q >= 0.85) break
                }
            }
            if (q >= 0.7) conf = max(conf, 80)
            out.add(Word(text, l, t, r, b, conf))
        }
        return out
    }

    private fun isNumber(w: Word) = w.text.all { it.isDigit() || it == '.' || it == ':' || it == ')' }

    private fun good(r: Result) = r.words.count { usable(it) && it.conf >= 60 }

    /** Слово без явного мусора: уверенность и доля букв/цифр. */
    fun usable(w: Word): Boolean {
        if (w.conf < 35) return false
        val ok = w.text.count { it.isLetterOrDigit() }
        return ok * 10 >= w.text.length * 6
    }

    // Латинские буквы-двойники внутри русских слов заменяем на кириллические
    private const val LAT = "ABCEHKMOPTXYaceopxy"
    private const val CYR = "АВСЕНКМОРТХУасеорху"

    fun fixLookalikes(t: String): String {
        val cyr = t.count { it in 'А'..'я' || it == 'Ё' || it == 'ё' }
        val lat = t.count { it in LAT }
        if (cyr == 0 || lat == 0) return t
        val sb = StringBuilder()
        for (ch in t) {
            val i = LAT.indexOf(ch)
            sb.append(if (i >= 0) CYR[i] else ch)
        }
        return sb.toString()
    }

    fun groupLines(words: List<Word>, medH: Float): List<Line> {
        val lines = ArrayList<Line>()
        for (w in words.sortedBy { it.cy }) {
            val last = lines.lastOrNull()
            if (last != null && abs(w.cy - last.cy) <= 0.6f * medH) {
                last.words.add(w)
                last.cy = last.words.map { it.cy }.average().toFloat()
            } else lines.add(Line(mutableListOf(w), w.cy))
        }
        lines.forEach { l -> l.words.sortBy { it.l } }
        return lines
    }

    fun median(a: List<Float>): Float {
        if (a.isEmpty()) return 0f
        val s = a.sorted()
        return s[s.size / 2]
    }

    /** Обычный текст: только уверенные слова, по строкам, без пустых и мусорных строк. */
    fun plainText(words: List<Word>): String {
        val ok = words.filter { usable(it) }
        if (ok.isEmpty()) return ""
        val medH = median(ok.map { it.h.toFloat() }).let { if (it > 0f) it else 20f }
        return groupLines(ok, medH)
            .map { it.text().trim() }
            .filter { line -> line.count { it.isLetter() } >= 2 }
            .joinToString("\n")
    }
}

/** Движок Tesseract: русская модель (при возможности точная), без лишнего английского. */
class OcrEngine(private val ctx: Context, withEng: Boolean) : Closeable {
    private val tess = TessBaseAPI()

    init {
        ensureRus(ctx)
        val eng = withEng && ensureEng(ctx)
        check(tess.init(ctx.filesDir.absolutePath, if (eng) "rus+eng" else "rus")) { "не удалось запустить распознавание" }
        tess.setVariable("user_defined_dpi", "300")
    }

    /** Увеличивает участок фото и читает его. Возвращает текст и уверенность. */
    fun readRegion(img: Bitmap, left: Int, top: Int, right: Int, bottom: Int, textH: Int, psm: Int): Pair<String, Int> {
        val x0 = left.coerceIn(0, img.width - 1)
        val y0 = top.coerceIn(0, img.height - 1)
        val w = right.coerceIn(x0 + 1, img.width) - x0
        val h = bottom.coerceIn(y0 + 1, img.height) - y0
        if (w < 8 || h < 8) return "" to 0
        val k = (56f / max(1, textH)).coerceIn(1f, 4f)
        val part = Bitmap.createBitmap(img, x0, y0, w, h)
        val scaled = if (k > 1.05f) Bitmap.createScaledBitmap(part, (w * k).toInt(), (h * k).toInt(), true) else part
        val pad = 24
        val framed = Bitmap.createBitmap(scaled.width + pad * 2, scaled.height + pad * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(framed)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(scaled, pad.toFloat(), pad.toFloat(), null)
        val r = run(framed, psm)
        val words = r.words.filter { wd -> wd.text.any { it.isLetterOrDigit() } }
        return words.joinToString(" ") { it.text } to r.conf
    }

    /** Читает клетки таблицы по одной; если клетка читается плохо, пробует фото с линиями. */
    fun runCells(clean: Bitmap, raw: Bitmap, grid: Ocr.Grid, known: List<String>): Ocr.Result {
        val words = ArrayList<Ocr.Word>()
        var confSum = 0
        var read = 0
        for (row in 0 until grid.ys.size - 1) for (col in 0 until grid.xs.size - 1) {
            val x0 = grid.xs[col] + 5
            val y0 = grid.ys[row] + 5
            val x1 = grid.xs[col + 1] - 5
            val y1 = grid.ys[row + 1] - 5
            val cw = x1 - x0
            val ch = y1 - y0
            if (cw < 30 || ch < 18 || x1 > clean.width || y1 > clean.height) continue
            val px = IntArray(cw * ch)
            clean.getPixels(px, 0, cw, x0, y0, cw, ch)
            if (px.count { (it and 255) < 128 } < max(20, cw * ch / 300)) continue  // пустая клетка
            val textH = min(ch * 2 / 3, 44)
            var text = ""
            var conf = 0
            var q = -1.0
            for ((img, psm) in listOf(clean to 6, raw to 6, clean to 7)) {
                val got = readRegion(img, x0, y0, x1, y1, textH, psm)
                val gq = Ocr.quality(got.first, known)
                if (got.first.isNotEmpty() && (gq > q + 0.02 || (gq >= q && got.second > conf))) { q = gq; text = got.first; conf = got.second }
                if (q >= 0.85) break
            }
            if (text.isEmpty()) continue
            if (q >= 0.7) conf = max(conf, 80)
            if (conf < 35) continue
            words.add(Ocr.Word(text, x0, y0, x1, y1, conf))
            confSum += conf
            read++
        }
        return Ocr.Result(words.joinToString(" ") { it.text }, words, if (read > 0) confSum / read else 0)
    }

    fun run(bmp: Bitmap, psm: Int): Ocr.Result {
        tess.setPageSegMode(psm)
        tess.setImage(bmp)
        tess.getUTF8Text()
        val conf = tess.meanConfidence()
        val words = ArrayList<Ocr.Word>()
        val iter = tess.getResultIterator()
        if (iter != null) {
            iter.begin()
            do {
                val t = iter.getUTF8Text(3)?.trim() ?: ""
                val bb = iter.getBoundingBox(3)
                if (t.isNotEmpty() && bb != null && bb.size >= 4) {
                    words.add(Ocr.Word(Ocr.fixLookalikes(t), bb[0], bb[1], bb[2], bb[3], iter.confidence(3).toInt()))
                }
            } while (iter.next(3))
        }
        return Ocr.Result(words.joinToString(" ") { it.text }, words, conf)
    }

    override fun close() {
        tess.recycle()
    }

    companion object {
        private const val BEST = "https://github.com/tesseract-ocr/tessdata_best/raw/main/rus.traineddata"
        private const val FAST_ENG = "https://github.com/tesseract-ocr/tessdata_fast/raw/main/eng.traineddata"

        private fun dir(ctx: Context) = File(ctx.filesDir, "tessdata").apply { mkdirs() }

        private fun fromAssets(ctx: Context, name: String, target: File): Boolean {
            val tmp = File(target.parentFile, "$name.tmp")
            val ok = runCatching {
                ctx.assets.open("tessdata/$name").use { i -> tmp.outputStream().use { i.copyTo(it) } }
            }.isSuccess
            if (ok) { target.delete(); tmp.renameTo(target) } else tmp.delete()
            return ok
        }

        private fun download(url: String, target: File, minBytes: Long): Boolean = runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 25000
            if (c.responseCode != 200) return@runCatching false
            val tmp = File(target.parentFile, target.name + ".dl")
            val expected = c.contentLengthLong
            c.inputStream.use { i -> tmp.outputStream().use { i.copyTo(it) } }
            val whole = expected <= 0 || tmp.length() == expected
            if (whole && tmp.length() > minBytes) { target.delete(); tmp.renameTo(target); true } else { tmp.delete(); false }
        }.getOrDefault(false)

        /** Русская модель. Один раз пробуем скачать точную (best), иначе остаётся встроенная. */
        fun ensureRus(ctx: Context) {
            val d = dir(ctx)
            val model = File(d, "rus.traineddata")
            if (!model.exists() || model.length() < 100_000) fromAssets(ctx, "rus.traineddata", model)
            val best = File(d, "rus.best")
            val tried = File(d, "rus.try")
            if (!best.exists() && System.currentTimeMillis() - tried.lastModified() > 3_600_000L) {
                tried.writeText("x")
                if (download(BEST, model, max(model.length() * 6 / 5, 3_000_000L))) best.writeText("ok")
            }
        }

        private fun ensureEng(ctx: Context): Boolean {
            val f = File(dir(ctx), "eng.traineddata")
            if (f.exists() && f.length() > 100_000) return true
            if (fromAssets(ctx, "eng.traineddata", f)) return true
            return download(FAST_ENG, f, 100_000L)
        }
    }
}

/** Разбор расписания из слов с координатами (таблица по дням) или из текста по строкам. */
object ScheduleParser {
    class Parsed(val week: Map<Int, List<String>>, val uncertain: List<String>)

    private const val WIN = "\u0001окно"

    private val days = listOf(
        1 to listOf("понедельник", "пн", "пон"), 2 to listOf("вторник", "вт", "втор"),
        3 to listOf("среда", "ср", "сре"), 4 to listOf("четверг", "чт", "четв"),
        5 to listOf("пятница", "пт", "пят"), 6 to listOf("суббота", "сб", "суб"),
        7 to listOf("воскресенье", "вс", "воскр")
    )

    fun dayOf(tok: String): Int {
        val n = Subjects.norm(tok)
        if (n.length < 2) return 0
        // пометки выходного дня: не урок и не часть соседнего дня
        if (Subjects.sim(n, "казарла") >= 0.75 || Subjects.sim(n, "выходной") >= 0.75) return 7
        for ((d, al) in days) {
            val full = al[0]
            if (n.length <= 3) {
                if (n in al.drop(1)) return d
            } else if (Subjects.sim(n, full) >= 0.7 || (n.length >= 4 && full.startsWith(n))) return d
        }
        return 0
    }

    private fun isWindow(raw: String) = Regex("\\s*[-–—_]+\\s*").matches(raw) || Subjects.norm(raw) == "окно"

    /** Урок из сырой строки: Pair(название, уверен ли). Пустое название — окно. */
    fun lessonFrom(text: String, known: List<String>): Pair<String, Boolean> {
        val c = Subjects.cleanLesson(text)
        val n = Subjects.norm(c)
        if (n in setOf("", "окно", "нет", "пусто")) return "" to true
        if (Regex("[-–—_.\\s]+").matches(c)) return "" to true
        val toks = c.split(" ").filter { it.isNotEmpty() }
        var best: Subjects.Match? = Subjects.bestPrefix(toks, known)?.first
        val m = Subjects.match(c, known)
        if (m != null && (best == null || m.score > best.score + 1e-9)) best = m
        if (best != null && best.score >= 0.62) return best.name to true
        return c.replaceFirstChar { it.uppercase() } to false
    }

    /** Склейка слов, перенесённых на вторую строку: «Окружающий» + «мир». */
    private fun mergeWrapped(cleaned: List<String>, known: List<String>): List<String> {
        val out = ArrayList<String>()
        var i = 0
        while (i < cleaned.size) {
            val c = cleaned[i]
            if (c == WIN) { out.add(c); i++; continue }
            val n = Subjects.norm(c)
            if ((n == "язык" || n == "яз") && out.isNotEmpty() && out.last() != WIN) { i++; continue }
            if (i + 1 < cleaned.size && cleaned[i + 1] != WIN) {
                val m1 = Subjects.match(c, known)
                val mc = Subjects.match(c + " " + cleaned[i + 1], known)
                if (mc != null && mc.score >= 0.85 && (m1 == null || mc.score > m1.score + 1e-9)) {
                    out.add(c + " " + cleaned[i + 1]); i += 2; continue
                }
            }
            out.add(c); i++
        }
        return out
    }

    private fun lessonsFromLines(raw: List<String>, known: List<String>, unc: MutableList<String>): List<String> {
        val cleaned = raw.filterNot { isDayWord(it) }.map { if (isWindow(it)) WIN else Subjects.cleanLesson(it) }.filter { it.isNotEmpty() }
        val res = ArrayList<String>()
        for (c in mergeWrapped(cleaned, known)) {
            if (c == WIN) { res.add(""); continue }
            val (name, ok) = lessonFrom(c, known)
            if (!ok && name.isNotEmpty()) unc.add(name)
            res.add(name)
        }
        while (res.isNotEmpty() && res.last().isEmpty()) res.removeAt(res.size - 1)
        return res
    }

    /** Слова с координатами: ищем шапку с днями недели и строим колонки. */
    fun parse(words: List<Ocr.Word>, known: List<String>): Parsed {
        val unc = ArrayList<String>()
        if (words.isEmpty()) return Parsed(emptyMap(), unc)
        val medH = Ocr.median(words.map { it.h.toFloat() }).let { if (it > 0f) it else 20f }
        val best = HashMap<Int, Ocr.Word>()
        for (w in words) {
            val d = dayOf(w.text)
            if (d in 1..7) {
                val o = best[d]
                if (o == null || w.conf > o.conf) best[d] = w
            }
        }
        // Дни могут стоять в несколько рядов (например, Пн Вт Ср сверху, Чт Пт Сб снизу)
        val heads = best.entries.map { it.key to it.value }.sortedBy { it.second.cy }
        val rows = ArrayList<MutableList<Pair<Int, Ocr.Word>>>()
        for (h in heads) {
            val last = rows.lastOrNull()
            if (last != null && abs(h.second.cy - last[0].second.cy) <= 2f * medH) last.add(h) else rows.add(mutableListOf(h))
        }
        if (rows.any { it.size >= 2 }) return Parsed(parseBlocks(words, rows, medH, known, unc), unc)
        val lines = Ocr.groupLines(words, medH).map { it.text() }
        return Parsed(sectionsFromLines(lines, known, unc), unc)
    }

    private fun numOf(w: Ocr.Word): Int = w.text.filter { it.isDigit() }.toIntOrNull() ?: 0

    // Каждый заголовок дня забирает только свою колонку и только до следующего ряда заголовков
    private fun parseBlocks(
        words: List<Ocr.Word>, rows: List<List<Pair<Int, Ocr.Word>>>, medH: Float,
        known: List<String>, unc: MutableList<String>
    ): Map<Int, List<String>> {
        val centers = ArrayList<Float>()
        for (x in rows.flatten().map { it.second.cx }.sorted()) {
            if (centers.isEmpty() || x - centers.last() > medH * 3) centers.add(x)
            else centers[centers.size - 1] = (centers.last() + x) / 2f
        }
        if (centers.size < 2) return emptyMap()
        val los = ArrayList<Float>()
        val his = ArrayList<Float>()
        for (i in centers.indices) {
            los.add(if (i > 0) (centers[i - 1] + centers[i]) / 2f else centers[0] - (centers[1] - centers[0]) / 2f)
            his.add(
                if (i + 1 < centers.size) (centers[i] + centers[i + 1]) / 2f
                else centers[i] + (centers[i] - centers[i - 1]) / 2f
            )
        }
        val reNum = Regex("\\d{1,2}[.)]?")
        val week = HashMap<Int, List<String>>()
        for (r in rows.indices) {
            val top = rows[r].maxOf { it.second.b }
            val bottom = if (r + 1 < rows.size) rows[r + 1].minOf { it.second.t }.toFloat() else Float.MAX_VALUE
            val body = words.filter { it.cy > top + 0.3f * medH && it.cy < bottom - 0.2f * medH }
            val nums = body.filter { it.cx < los[0] && reNum.matches(it.text.trim()) && numOf(it) in 1..11 }.sortedBy { it.cy }
            val rowMode = nums.size >= 3 && (0 until nums.size - 1).all { numOf(nums[it]) < numOf(nums[it + 1]) }
            for ((d, head) in rows[r]) {
                if (d > 6) continue
                var col = 0
                for (k in centers.indices) if (abs(centers[k] - head.cx) < abs(centers[col] - head.cx)) col = k
                val cw = body.filter { it.cx >= los[col] && it.cx < his[col] && it !in nums }
                val lines = Ocr.groupLines(cw, medH)
                val lessons: MutableList<String>
                if (rowMode) {
                    val sp = Ocr.median((0 until nums.size - 1).map { nums[it + 1].cy - nums[it].cy }).let { if (it > 0f) it else medH * 3 }
                    val cells = HashMap<Int, MutableList<String>>()
                    for (l in lines) {
                        var j = 0
                        for (k in nums.indices) if (abs(nums[k].cy - l.cy) < abs(nums[j].cy - l.cy)) j = k
                        if (abs(nums[j].cy - l.cy) <= 0.6f * sp) cells.getOrPut(numOf(nums[j])) { ArrayList() }.add(l.text())
                    }
                    lessons = ArrayList()
                    for (n in 1..numOf(nums.last())) {
                        val c = cells[n]
                        if (c == null) lessons.add("") else {
                            val (name, ok) = lessonFrom(c.joinToString(" "), known)
                            if (!ok && name.isNotEmpty()) unc.add(name)
                            lessons.add(if (isDayWord(name)) "" else name)
                        }
                    }
                    while (lessons.isNotEmpty() && lessons.last().isEmpty()) lessons.removeAt(lessons.size - 1)
                } else {
                    lessons = lessonsFromLines(lines.map { it.text() }, known, unc).toMutableList()
                }
                week[d] = lessons
            }
        }
        return week
    }

    /** Одинокое название дня (или «Казарла»), которое не должно попадать в уроки. */
    fun isDayWord(s: String): Boolean {
        val t = s.trim()
        return t.isNotEmpty() && !t.contains(' ') && dayOf(t) > 0
    }

    private fun splitInline(s: String) = s.split(Regex("[,;]")).map { it.trim() }.filter { it.isNotEmpty() }

    /** Дни одним столбцом: «Понедельник», дальше уроки строками, или «Пн: мат, рус, лит». */
    fun sectionsFromLines(lines: List<String>, known: List<String>, unc: MutableList<String>): Map<Int, List<String>> {
        val buf = LinkedHashMap<Int, MutableList<String>>()
        var cur = 0
        for (line in lines) {
            val toks = line.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (toks.isEmpty()) continue
            val d = dayOf(toks[0])
            if (d in 1..7) {
                cur = d
                val rest = toks.drop(1).joinToString(" ").trimStart(':', '-', '–', '—', ' ')
                val list = buf.getOrPut(cur) { ArrayList() }
                if (rest.isNotEmpty()) list.addAll(splitInline(rest))
            } else {
                val list = buf.getOrPut(cur) { ArrayList() }
                if (Regex("[,;]").containsMatchIn(line)) list.addAll(splitInline(line)) else list.add(line)
            }
        }
        val week = HashMap<Int, List<String>>()
        for ((d, ls) in buf) {
            if (d == 7) continue
            week[d] = lessonsFromLines(ls, known, unc)
        }
        // строки до первого дня нужны только когда дней нет совсем
        if (week.keys.any { it in 1..6 }) week.remove(0)
        return week
    }

    /** Строки текста (например, из .txt). */
    fun parseText(text: String, known: List<String>): Parsed {
        val unc = ArrayList<String>()
        return Parsed(sectionsFromLines(text.lines().map { it.trim() }.filter { it.isNotEmpty() }, known, unc), unc)
    }

    /** Приводит название урока от ИИ к привычному написанию. */
    fun normalize(name: String, known: List<String>): String {
        if (name.isEmpty()) return name
        val (n, ok) = lessonFrom(name, known)
        return if (ok && n.isNotEmpty()) n else name
    }
}

/** Разбор записи домашнего задания по предметам. */
object HwParser {
    private val re = Regex("^\\s*([А-Яа-яЁё][А-Яа-яЁё.\\- ]{1,31}?)(?:\\s*:\\s*|\\s+[–—-]\\s+)(.*)$")

    fun parse(text: String, known: List<String>): List<Pair<String, String>> {
        val items = ArrayList<Array<String>>()
        var cur: Array<String>? = null
        for (line in text.lines().map { it.trim() }.filter { it.isNotEmpty() }) {
            var subj: String? = null
            var rest = ""
            val m = re.matchEntire(line)
            if (m != null) {
                val mm = Subjects.match(m.groupValues[1], known)
                if (mm != null && mm.score >= 0.7) { subj = mm.name; rest = m.groupValues[2] }
            }
            if (subj == null) {
                val toks = line.split(" ").filter { it.isNotEmpty() }
                val bp = Subjects.bestPrefix(toks, known)
                if (bp != null && bp.first.score >= 0.85 && bp.second < toks.size &&
                    Subjects.norm(toks.take(bp.second).joinToString(" ")).length >= 3
                ) {
                    subj = bp.first.name
                    rest = toks.drop(bp.second).joinToString(" ")
                }
            }
            val c = cur
            if (subj != null) {
                val item = arrayOf(subj, rest)
                items.add(item); cur = item
            } else if (c != null) {
                c[1] = (c[1] + " " + line).trim()
            } else {
                val item = arrayOf("", line)
                items.add(item); cur = item
            }
        }
        return items.map { it[0] to it[1] }.filter { it.second.isNotEmpty() }
    }
}
