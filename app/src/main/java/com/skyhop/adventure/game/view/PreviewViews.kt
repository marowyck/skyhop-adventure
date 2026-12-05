package com.skyhop.adventure.game.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import com.skyhop.adventure.game.Atmosphere
import com.skyhop.adventure.game.engine.LevelTheme
import kotlin.math.sin

/** Herói em destaque na tela "Meu Herói". */
class HeroPreviewView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val hero = HeroPainter()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()

    fun show(skin: HeroSkin, avatar: Bitmap?) {
        hero.skin = skin
        hero.avatar = avatar
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val time = SystemClock.elapsedRealtime() % 100_000 / 1000f
        val size = height * 0.68f
        val cx = width / 2f
        val floor = height * 0.88f
        for (ring in 3 downTo 1) {
            fill.color = Color.argb(28, 255, 255, 255)
            canvas.drawCircle(cx, floor - size * 0.55f, size * (0.28f + ring * 0.11f + sin(time * 2f) * 0.01f), fill)
        }
        fill.color = Color.argb(90, 10, 5, 35)
        oval.set(cx - size * 0.42f, floor - size * 0.05f, cx + size * 0.42f, floor + size * 0.07f)
        canvas.drawOval(oval, fill)
        hero.draw(canvas, cx, floor, size, HeroPose(time = time))
        postInvalidateOnAnimation()
    }
}

/** Miniatura do tema de uma fase. */
class LevelPreviewView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private var scenery = Scenery(LevelTheme.MEADOW, Atmosphere())
    private var theme = LevelTheme.MEADOW
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clip = Path()
    private val bounds = RectF()

    fun show(theme: LevelTheme, atmosphere: Atmosphere) {
        this.theme = theme
        scenery = Scenery(theme, atmosphere)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (width == 0 || height == 0) return
        val radius = 16 * resources.displayMetrics.density
        bounds.set(0f, 0f, width.toFloat(), height.toFloat())
        clip.reset()
        clip.addRoundRect(bounds, radius, radius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)
        scenery.drawBackground(canvas, width, height, theme.ordinal * height * 0.7f, 2f, 0f, 0f)
        val (ground, top) = when (theme) {
            LevelTheme.MEADOW -> 0xFFA8673D.toInt() to 0xFF62D26F.toInt()
            LevelTheme.CAVE -> 0xFF4D3C7E.toInt() to 0xFF9D7BFF.toInt()
            LevelTheme.CASTLE -> 0xFF8F7CC0.toInt() to 0xFFFFE08A.toInt()
        }
        fill.color = ground
        canvas.drawRect(0f, height * 0.82f, width.toFloat(), height.toFloat(), fill)
        fill.color = top
        canvas.drawRect(0f, height * 0.82f, width.toFloat(), height * 0.88f, fill)
        scenery.drawWeather(canvas, width, height, 0f, 2f)
        canvas.restore()
    }
}
