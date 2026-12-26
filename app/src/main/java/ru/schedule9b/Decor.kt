package ru.schedule9b

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable

/** Украшения поверх фона виджета и шапки приложения: цепи, глаза, паутина и т. п. */
object Decor {
    val names = listOf(
        "Без украшения", "Золотая цепь", "Стальная цепь", "Красные глаза", "Глаза в темноте", "Паутина и паук",
        "Колючая проволока", "Пламя", "Корона", "Молнии", "Звёзды", "Слизь"
    )

    private val res = listOf(
        0, R.drawable.decor_1, R.drawable.decor_2, R.drawable.decor_3, R.drawable.decor_4, R.drawable.decor_5,
        R.drawable.decor_6, R.drawable.decor_7, R.drawable.decor_8, R.drawable.decor_9, R.drawable.decor_10, R.drawable.decor_11
    )

    private fun load(c: Context): Bitmap? {
        val id = res.getOrElse(Prefs(c).decor) { 0 }
        if (id == 0) return null
        return BitmapFactory.decodeResource(c.resources, id, BitmapFactory.Options().apply { inScaled = false })
    }

    fun draw(c: Context, target: Bitmap, radius: Float) {
        val art = load(c) ?: return
        val canvas = Canvas(target)
        val rect = RectF(0f, 0f, target.width.toFloat(), target.height.toFloat())
        canvas.clipPath(Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) })
        canvas.drawBitmap(art, null, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    fun drawable(c: Context): BitmapDrawable? = load(c)?.let { BitmapDrawable(c.resources, it) }
}
