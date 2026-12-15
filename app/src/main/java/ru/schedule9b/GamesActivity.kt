package ru.schedule9b

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class GamesActivity : Activity() {
    private lateinit var box: LinearLayout
    private val handler = Handler(Looper.getMainLooper())
    private var inMenu = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }
        setContentView(android.widget.ScrollView(this).apply {
            isFillViewport = true
            addView(box)
        })
        menu()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (inMenu) finish() else menu()
    }

    private fun clear(title: String): TextView {
        handler.removeCallbacksAndMessages(null)
        box.removeAllViews()
        inMenu = false
        return TextView(this).apply {
            text = title
            textSize = 24f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 48)
            box.addView(this)
        }
    }

    private fun button(label: String, click: () -> Unit) = Button(this).apply {
        text = label
        textSize = 20f
        setOnClickListener { click() }
        box.addView(this)
    }

    private fun menu() {
        clear("Игры на перемену")
        button("Крестики-нолики") { ticTacToe() }
        button("Тренировка математики") { mathMenu() }
        button("Тренировка по русскому") { russian(0) }
        button("Реакция") { reaction() }
        listOf("2048" to "2048", "snake" to "Змейка", "fly" to "Снежный полёт", "blocks" to "Сугробы (блоки)")
            .forEach { (id, name) ->
                button(name) {
                    startActivity(android.content.Intent(this, ArcadeActivity::class.java).putExtra("game", id))
                }
            }
        inMenu = true
    }

    private fun ticTacToe() {
        val info = clear("Ты играешь за X")
        val f = Array(9) { "" }
        val cells = mutableListOf<Button>()
        var over = false
        val lines = listOf("012", "345", "678", "036", "147", "258", "048", "246")
            .map { s -> s.map { it - '0' } }
        fun wins(p: String) = lines.any { l -> l.all { f[it] == p } }
        fun put(i: Int, p: String) {
            f[i] = p
            cells[i].text = p
            over = wins(p) || f.none { it == "" }
            if (over) info.text = if (!wins(p)) "Ничья" else if (p == "X") "Ты выиграл!" else "Победил телефон"
        }
        // бот: сначала выигрывает, потом мешает, иначе ходит случайно
        fun botMove(): Int {
            val free = (0..8).filter { f[it] == "" }
            for (p in listOf("O", "X")) for (i in free) {
                f[i] = p
                val w = wins(p)
                f[i] = ""
                if (w) return i
            }
            return free.random()
        }
        for (r in 0..2) {
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER }
            for (c in 0..2) {
                val i = r * 3 + c
                val b = Button(this).apply { textSize = 32f }
                b.setOnClickListener {
                    if (!over && f[i] == "") {
                        put(i, "X")
                        if (!over) put(botMove(), "O")
                    }
                }
                cells.add(b)
                row.addView(b, LinearLayout.LayoutParams(260, 260))
            }
            box.addView(row)
        }
        button("Заново") { ticTacToe() }
    }

    private val modes = listOf("Сложение и вычитание", "Умножение и деление", "Уравнения", "Квадраты и корни")

    private fun record(mode: Int) = getSharedPreferences("games", MODE_PRIVATE).getInt("math$mode", 0)

    private fun mathMenu() {
        clear("Что тренируем?")
        modes.forEachIndexed { i, name -> button("$name (рекорд: ${record(i)})") { math(i, 0) } }
    }

    private fun task(mode: Int): Pair<String, Int> {
        val a = (3..12).random()
        val b = (3..12).random()
        return when (mode) {
            0 -> {
                val x = (20..199).random()
                val y = (11..99).random()
                if (a % 2 == 0) "$x + $y" to x + y else "$x − $y" to x - y
            }
            1 -> if (a % 2 == 0) "$a × $b" to a * b else "${a * b} : $a" to b
            2 -> "${a}x + $b = ${a * b + b}\nx = ?" to b
            else -> {
                val n = (4..25).random()
                if (a % 2 == 0) "$n²" to n * n else "√${n * n}" to n
            }
        }
    }

    private fun math(mode: Int, score: Int) {
        val (question, right) = task(mode)
        clear("Счёт: $score\n\n$question")
        val answers = mutableSetOf(right)
        while (answers.size < 4) answers.add(right + (-10..10).random())
        answers.shuffled().forEach { n ->
            button("$n") {
                if (n == right) {
                    if (score + 1 > record(mode))
                        getSharedPreferences("games", MODE_PRIVATE).edit().putInt("math$mode", score + 1).apply()
                    math(mode, score + 1)
                } else {
                    clear("Ошибка!\n$question\nОтвет: $right\nТвой счёт: $score")
                    button("Ещё раз") { math(mode, 0) }
                }
            }
        }
    }

    // первым всегда идёт правильный вариант
    private val words = listOf(
        "корзина|карзина", "прекрасный|прикрасный", "приехать|преехать", "интеллигент|интелигент",
        "искусство|исскуство", "участвовать|учавствовать", "будущий|будующий", "вообще|вобще",
        "в течение часа|в течении часа", "расстояние|растояние", "аккуратный|акуратный",
        "бессмысленный|безсмысленный", "чувствовать|чуствовать", "в общем|вобщем",
        "комиссия|комисия", "коллектив|колектив", "привилегия|превилегия", "девчонка|девчёнка",
        "сделать|зделать", "по-моему|по моему"
    )

    private fun russian(score: Int, last: String = "") {
        val pair = words.filter { it != last }.random()
        val (right, wrong) = pair.split("|")
        val prefs = getSharedPreferences("games", MODE_PRIVATE)
        clear("Счёт: $score   Рекорд: ${prefs.getInt("rus", 0)}\n\nКак правильно?")
        listOf(right, wrong).shuffled().forEach { w ->
            button(w) {
                if (w == right) {
                    if (score + 1 > prefs.getInt("rus", 0)) prefs.edit().putInt("rus", score + 1).apply()
                    russian(score + 1, pair)
                } else {
                    clear("Ошибка!\nПравильно: $right\nТвой счёт: $score")
                    button("Ещё раз") { russian(0) }
                }
            }
        }
    }

    private fun reaction() {
        val info = clear("Жди слово ЖМИ!")
        var start = 0L
        button("Кнопка") {
            val t = SystemClock.elapsedRealtime()
            handler.removeCallbacksAndMessages(null)
            info.text = if (start == 0L) "Рано!" else "${t - start} мс"
            box.removeViewAt(1)
            button("Ещё раз") { reaction() }
        }
        handler.postDelayed({
            info.text = "ЖМИ!"
            start = SystemClock.elapsedRealtime()
        }, (1500L..4000L).random())
    }
}
