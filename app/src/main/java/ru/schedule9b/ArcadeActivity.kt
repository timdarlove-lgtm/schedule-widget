package ru.schedule9b

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.random.Random

class ArcadeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(when (intent.getStringExtra("game")) {
            "snake" -> Snake(this)
            "fly" -> Flight(this)
            "blocks" -> Blocks(this)
            else -> Merge(this)
        })
    }
}

// общее: цикл игры, касания, счёт и рекорд
abstract class Game(context: Context, private val key: String, private val delay: Long) : View(context) {
    protected val p = Paint(Paint.ANTI_ALIAS_FLAG)
    protected var score = 0
    protected var over = false
    protected var started = false
    private var downX = 0f
    private var downY = 0f
    private val prefs = context.getSharedPreferences("games", Context.MODE_PRIVATE)
    private val tick = object : Runnable {
        override fun run() {
            if (started && !over && hasWindowFocus()) { step(); invalidate() }
            postDelayed(this, delay)
        }
    }

    abstract fun reset()
    abstract fun board(c: Canvas)
    open fun step() {}
    open fun tap(x: Float, y: Float) {}
    open fun swipe(dx: Int, dy: Int) {}

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        reset()
        if (delay > 0) post(tick)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(Color.parseColor("#0D1220"))
        board(c)
        if (score > prefs.getInt(key, 0)) prefs.edit().putInt(key, score).apply()
        p.color = Color.WHITE
        p.textSize = width / 20f
        c.drawText("Счёт: $score   Рекорд: ${prefs.getInt(key, 0)}", 30f, width / 10f, p)
        if (over) c.drawText("Конец игры. Нажми, чтобы начать заново", 30f, width / 5f, p)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_DOWN) { downX = e.x; downY = e.y }
        if (e.action == MotionEvent.ACTION_UP) {
            val dx = e.x - downX
            val dy = e.y - downY
            if (over) { over = false; started = false; score = 0; reset() }
            else {
                started = true
                if (abs(dx) < 40 && abs(dy) < 40) tap(e.x, e.y)
                else if (abs(dx) > abs(dy)) swipe(if (dx > 0) 1 else -1, 0)
                else swipe(0, if (dy > 0) 1 else -1)
            }
            invalidate()
        }
        return true
    }

    protected fun cell(c: Canvas, x: Int, y: Int, size: Float, left: Float, top: Float, color: Int) {
        p.color = color
        c.drawRoundRect(left + x * size + 2, top + y * size + 2,
            left + (x + 1) * size - 2, top + (y + 1) * size - 2, 10f, 10f, p)
    }
}

class Snake(context: Context) : Game(context, "snake", 180) {
    private var body = listOf(7 to 10)
    private var dir = 1 to 0
    private var moved = 1 to 0
    private var food = 3 to 3

    override fun reset() {
        body = listOf(7 to 10); dir = 1 to 0; moved = dir; food = 3 to 3
    }

    override fun swipe(dx: Int, dy: Int) {
        if (dx != -moved.first || dy != -moved.second) dir = dx to dy
    }

    override fun step() {
        moved = dir
        val head = body[0].first + dir.first to body[0].second + dir.second
        if (head.first !in 0..14 || head.second !in 0..19 || head in body.dropLast(1)) { over = true; return }
        if (head == food) {
            score++
            body = listOf(head) + body
            do food = Random.nextInt(15) to Random.nextInt(20) while (food in body)
        } else body = listOf(head) + body.dropLast(1)
    }

    override fun board(c: Canvas) {
        val s = minOf(width / 15f, (height - width / 4f) / 20f)
        val left = (width - s * 15) / 2
        val top = width / 4f
        p.color = Color.parseColor("#171E33")
        c.drawRect(left, top, left + s * 15, top + s * 20, p)
        body.forEach { cell(c, it.first, it.second, s, left, top, Color.parseColor("#5DCAA5")) }
        cell(c, food.first, food.second, s, left, top, Color.parseColor("#FFD23F"))
    }
}

// снежинка летит между сосульками
class Flight(context: Context) : Game(context, "fly", 20) {
    private var flakeY = 0.5f
    private var v = 0f
    private var wallX = 1.2f
    private var gap = 0.5f

    override fun reset() { flakeY = 0.5f; v = 0f; wallX = 1.2f; gap = 0.5f }
    override fun tap(x: Float, y: Float) { v = -0.013f }

    override fun step() {
        v += 0.0008f
        flakeY += v
        val before = wallX
        wallX -= 0.008f
        if (before >= 0.25f && wallX < 0.25f) score++
        if (wallX < -0.15f) { wallX = 1.1f; gap = 0.3f + Random.nextFloat() * 0.4f }
        if (flakeY < 0f || flakeY > 1f || (wallX < 0.29f && wallX + 0.15f > 0.21f && abs(flakeY - gap) > 0.13f)) over = true
    }

    override fun board(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        p.color = Color.parseColor("#85B7EB")
        c.drawRect(wallX * w, 0f, (wallX + 0.15f) * w, (gap - 0.15f) * h, p)
        c.drawRect(wallX * w, (gap + 0.15f) * h, (wallX + 0.15f) * w, h, p)
        p.color = Color.WHITE
        c.drawCircle(0.25f * w, flakeY * h, w * 0.035f, p)
    }
}

// падающие фигуры из трёх клеток: заполняй ряды
class Blocks(context: Context) : Game(context, "blocks", 450) {
    private val field = Array(14) { IntArray(8) }
    private var piece = listOf(0 to 0)
    private var px = 3
    private var py = 0
    private var color = 0
    private val shapes = listOf(
        listOf(-1 to 0, 0 to 0, 1 to 0), listOf(0 to 0, 1 to 0, 0 to 1), listOf(0 to 0, 1 to 1, 0 to 1))

    override fun reset() { field.forEach { it.fill(0) }; spawn() }

    private fun fits(s: List<Pair<Int, Int>>, x: Int, y: Int) = s.all { (a, b) ->
        x + a in 0..7 && y + b < 14 && (y + b < 0 || field[y + b][x + a] == 0)
    }

    private fun spawn() {
        piece = shapes.random(); px = 3; py = 0
        color = listOf("#5DCAA5", "#FFD23F", "#ED93B1", "#85B7EB").map { Color.parseColor(it) }.random()
        if (!fits(piece, px, py)) over = true
    }

    override fun step() {
        if (fits(piece, px, py + 1)) { py++; return }
        piece.forEach { (a, b) -> if (py + b >= 0) field[py + b][px + a] = color }
        val left = field.filter { row -> row.any { it == 0 } }.map { it.copyOf() }
        val cleared = 14 - left.size
        score += cleared * 10
        for (r in 0 until 14) {
            if (r < cleared) field[r].fill(0) else left[r - cleared].copyInto(field[r])
        }
        spawn()
    }

    override fun tap(x: Float, y: Float) {
        if (x < width / 3f) { if (fits(piece, px - 1, py)) px-- }
        else if (x > width * 2 / 3f) { if (fits(piece, px + 1, py)) px++ }
        else {
            val turned = piece.map { (a, b) -> -b to a }
            if (fits(turned, px, py)) piece = turned
        }
    }

    override fun swipe(dx: Int, dy: Int) {
        if (dy == 1) while (fits(piece, px, py + 1)) py++
    }

    override fun board(c: Canvas) {
        val s = minOf(width / 8f, (height - width / 4f) / 14f)
        val left = (width - s * 8) / 2
        val top = width / 4f
        for (r in 0 until 14) for (i in 0..7)
            cell(c, i, r, s, left, top, if (field[r][i] == 0) Color.parseColor("#171E33") else field[r][i])
        piece.forEach { (a, b) -> if (py + b >= 0) cell(c, px + a, py + b, s, left, top, color) }
    }
}

// 2048
class Merge(context: Context) : Game(context, "2048", 0) {
    private val f = IntArray(16)

    override fun reset() { f.fill(0); add(); add() }

    private fun add() {
        val free = f.indices.filter { f[it] == 0 }
        if (free.isNotEmpty()) f[free.random()] = 2
    }

    private fun canMove() = (0..15).any {
        f[it] == 0 || (it % 4 < 3 && f[it] == f[it + 1]) || (it < 12 && f[it] == f[it + 4])
    }

    override fun swipe(dx: Int, dy: Int) {
        val old = f.copyOf()
        for (n in 0..3) {
            // клетки линии, начиная с той стороны, куда свайп
            val ids = (0..3).map { k ->
                val i = if (dx + dy > 0) 3 - k else k
                if (dx != 0) n * 4 + i else i * 4 + n
            }
            val vals = ids.map { f[it] }.filter { it != 0 }.toMutableList()
            var i = 0
            while (i < vals.size - 1) {
                if (vals[i] == vals[i + 1]) { vals[i] *= 2; score += vals[i]; vals.removeAt(i + 1) }
                i++
            }
            ids.forEachIndexed { k, id -> f[id] = vals.getOrElse(k) { 0 } }
        }
        if (!old.contentEquals(f)) add()
        if (!canMove()) over = true
    }

    override fun board(c: Canvas) {
        val s = width / 4f
        for (i in 0..15) {
            val top = width / 4f
            cell(c, i % 4, i / 4, s, 0f, top, Color.parseColor(if (f[i] == 0) "#171E33" else "#2B4278"))
            if (f[i] == 0) continue
            p.color = Color.WHITE
            p.textSize = s / 4
            c.drawText("${f[i]}", i % 4 * s + (s - p.measureText("${f[i]}")) / 2, top + i / 4 * s + s * 0.6f, p)
        }
    }
}
