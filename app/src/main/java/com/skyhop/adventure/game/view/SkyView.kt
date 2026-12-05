package com.skyhop.adventure.game.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import androidx.core.content.withStyledAttributes
import com.skyhop.adventure.R
import com.skyhop.adventure.device.MotionSensors
import com.skyhop.adventure.game.Atmosphere
import com.skyhop.adventure.game.engine.LevelTheme

/**
 * Fundo animado dos menus: o mesmo cenário do jogo, vivo, reagindo ao clima
 * e à inclinação do aparelho.
 */
class SkyView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val scenery = Scenery(LevelTheme.MEADOW, Atmosphere())
    private val hero = HeroPainter()
    private val motion = if (isInEditMode) null else MotionSensors(context)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private var showHero = false
    private var dim = 0
    private var animating = false
    private val startedAt = SystemClock.elapsedRealtime()

    init {
        context.withStyledAttributes(attrs, R.styleable.SkyView) {
            showHero = getBoolean(R.styleable.SkyView_showHero, false)
            dim = getInteger(R.styleable.SkyView_dim, 0)
        }
    }

    fun update(atmosphere: Atmosphere, skin: HeroSkin, avatar: Bitmap?) {
        scenery.atmosphere = atmosphere
        hero.skin = skin
        hero.avatar = avatar
        invalidate()
    }

    fun resume() {
        animating = true
        motion?.start()
        invalidate()
    }

    fun pause() {
        animating = false
        motion?.stop()
    }

    override fun onDraw(canvas: Canvas) {
        if (width == 0 || height == 0) return
        val time = (SystemClock.elapsedRealtime() - startedAt) / 1000f
        val scroll = time * height * 0.12f
        scenery.drawBackground(canvas, width, height, scroll, time, motion?.parallaxX ?: 0f, motion?.parallaxY ?: 0f)
        if (showHero) {
            val size = height / 7f
            hero.draw(canvas, width * 0.5f, height * 0.89f, size, HeroPose(time = time, running = true))
        }
        scenery.drawWeather(canvas, width, height, scroll, time)
        if (dim > 0) {
            fill.color = Color.argb(dim, 20, 12, 52)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
        }
        if (animating) postInvalidateOnAnimation()
    }
}
