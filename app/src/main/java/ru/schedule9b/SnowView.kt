package ru.schedule9b

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import kotlin.random.Random

class SnowView(context: Context) : View(context) {
    private class Flake(var x: Float, var y: Float, val r: Float, val speed: Float)

    init { isClickable = false; isFocusable = false }

    private val theme = Themes.current(context)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.fx }
    private val dp = resources.displayMetrics.density
    // x и y хранятся долями экрана
    private val flakes = List(70) {
        val r = Random.nextFloat() * 2.5f + 1f
        Flake(Random.nextFloat(), Random.nextFloat(), r, r * 0.0006f)
    }

    override fun onDraw(canvas: Canvas) {
        for (f in flakes) {
            f.y += when (theme.particles) { 1 -> f.speed * 4; 2 -> -f.speed; else -> f.speed }
            if (f.y < 0f) { f.y = 1f; f.x = Random.nextFloat() }
            f.x += (Random.nextFloat() - 0.5f) * 0.001f
            if (f.y > 1f) { f.y = 0f; f.x = Random.nextFloat() }
            paint.alpha = (60 + f.r * 40).toInt()
            val x = f.x * width
            val y = f.y * height
            when (theme.particles) {
                1 -> { paint.strokeWidth = dp * 1.5f; canvas.drawLine(x, y, x - 6 * dp, y + 18 * dp, paint) }
                3 -> { paint.textSize = (8 + f.r * 3) * dp; canvas.drawText(if (f.r > 2f) "1" else "0", x, y, paint) }
                else -> canvas.drawCircle(x, y, f.r * dp, paint)
            }
        }
        postInvalidateOnAnimation()
    }
}
