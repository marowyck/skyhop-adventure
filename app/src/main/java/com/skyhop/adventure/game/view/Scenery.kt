package com.skyhop.adventure.game.view

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import com.skyhop.adventure.game.Atmosphere
import com.skyhop.adventure.game.Sky
import com.skyhop.adventure.game.engine.LevelTheme
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/**
 * Céu, camadas de fundo e partículas do clima. Tudo é função do tempo e da rolagem,
 * então serve tanto para o jogo quanto para o fundo animado dos menus.
 */
class Scenery(private val theme: LevelTheme, atmosphere: Atmosphere) {
    var atmosphere: Atmosphere = atmosphere
        set(value) {
            field = value
            gradientHeight = 0
        }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sky = Paint()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val path = Path()
    private val rect = RectF()
    private var gradientHeight = 0

    /** @param scroll rolagem da câmera em pixels; @param tiltX/@param tiltY giroscópio, de -1 a 1. */
    fun drawBackground(canvas: Canvas, width: Int, height: Int, scroll: Float, time: Float, tiltX: Float, tiltY: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (gradientHeight != height) {
            val (top, bottom) = skyColors()
            sky.shader = LinearGradient(0f, 0f, 0f, h, top, bottom, Shader.TileMode.CLAMP)
            gradientHeight = height
        }
        canvas.drawRect(0f, 0f, w, h, sky)

        val shiftX = tiltX * h * 0.07f
        val shiftY = tiltY * h * 0.04f
        if (atmosphere.night || theme == LevelTheme.CAVE) drawStars(canvas, w, h, time, shiftX * 0.2f)
        if (theme != LevelTheme.CAVE) drawSunOrMoon(canvas, w, h, shiftX * 0.3f, shiftY * 0.3f)

        when (theme) {
            LevelTheme.MEADOW -> {
                drawClouds(canvas, w, h, scroll * 0.08f - shiftX * 0.4f, time, shiftY * 0.4f)
                drawHills(canvas, w, h, scroll * 0.18f - shiftX * 0.6f, h * 0.66f + shiftY * 0.6f, h * 0.12f, tone(0xFF9BE08F.toInt()))
                drawHills(canvas, w, h, scroll * 0.35f - shiftX, h * 0.77f + shiftY, h * 0.09f, tone(0xFF5FC774.toInt()))
                drawTrees(canvas, w, h, scroll * 0.5f - shiftX * 1.3f, h * 0.86f + shiftY)
            }
            LevelTheme.CAVE -> {
                drawCrystals(canvas, w, h, scroll * 0.2f - shiftX * 0.6f, time, 0.34f, tone(0xFF4B3A8F.toInt()), shiftY)
                drawCrystals(canvas, w, h, scroll * 0.45f - shiftX, time + 3f, 0.22f, tone(0xFF37286E.toInt()), shiftY)
            }
            LevelTheme.CASTLE -> {
                drawClouds(canvas, w, h, scroll * 0.06f - shiftX * 0.4f, time, shiftY * 0.4f)
                drawTowers(canvas, w, h, scroll * 0.2f - shiftX * 0.7f, shiftY * 0.6f)
                drawCloudSea(canvas, w, h, scroll * 0.4f - shiftX, h * 0.84f + shiftY, time)
            }
        }
    }

    /** Efeitos desenhados na frente do cenário: chuva, neve, neblina e vaga-lumes. */
    fun drawWeather(canvas: Canvas, width: Int, height: Int, scroll: Float, time: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        when (atmosphere.sky) {
            Sky.RAIN -> drawRain(canvas, w, h, time, scroll, 110)
            Sky.STORM -> {
                drawRain(canvas, w, h, time, scroll, 170)
                // Relâmpago suave e espaçado, sem piscar rápido.
                val phase = time % 7f
                if (phase < 0.35f) {
                    fill.color = Color.argb(((0.35f - phase) * 180).toInt(), 230, 230, 255)
                    canvas.drawRect(0f, 0f, w, h, fill)
                }
            }
            Sky.SNOW -> drawSnow(canvas, w, h, time, scroll)
            Sky.FOG -> {
                fill.color = Color.argb(70, 235, 240, 250)
                canvas.drawRect(0f, 0f, w, h, fill)
                fill.color = Color.argb(45, 255, 255, 255)
                for (i in 0 until 6) {
                    val x = wrap(random(i) * w + time * 25f - scroll * 0.3f, w * 1.4f) - w * 0.2f
                    rect.set(x - w * 0.22f, h * (0.3f + i * 0.11f), x + w * 0.22f, h * (0.44f + i * 0.11f))
                    canvas.drawOval(rect, fill)
                }
            }
            else -> Unit
        }
        if (atmosphere.night) {
            if (atmosphere.sky == Sky.CLEAR || atmosphere.sky == Sky.CLOUDY) drawFireflies(canvas, w, h, time, scroll)
        } else if (atmosphere.hot) {
            fill.color = Color.argb(28, 255, 150, 20)
            canvas.drawRect(0f, 0f, w, h, fill)
        }
    }

    private fun skyColors(): Pair<Int, Int> {
        var (top, bottom) = when (theme) {
            LevelTheme.MEADOW -> 0xFF3D9BFF.toInt() to 0xFFCFF3FF.toInt()
            LevelTheme.CAVE -> 0xFF140F33.toInt() to 0xFF4A2F80.toInt()
            LevelTheme.CASTLE -> 0xFF6F5BD6.toInt() to 0xFFFFC2A1.toInt()
        }
        if (theme == LevelTheme.CAVE) return top to bottom
        if (atmosphere.hot) {
            top = 0xFFFF8E53.toInt()
            bottom = 0xFFFFE9A8.toInt()
        }
        if (atmosphere.night) {
            top = 0xFF0B1035.toInt()
            bottom = 0xFF37408A.toInt()
        }
        val (grey, amount) = when (atmosphere.sky) {
            Sky.CLEAR -> 0 to 0f
            Sky.CLOUDY -> 0xFF93A4BD.toInt() to 0.4f
            Sky.FOG -> 0xFFBFC8D6.toInt() to 0.6f
            Sky.RAIN -> 0xFF54678A.toInt() to 0.65f
            Sky.SNOW -> 0xFFB9C9E0.toInt() to 0.6f
            Sky.STORM -> 0xFF2C3150.toInt() to 0.75f
        }
        if (amount == 0f) return top to bottom
        val shade = if (atmosphere.night) ColorUtils.blendARGB(grey, Color.BLACK, 0.55f) else grey
        return ColorUtils.blendARGB(top, shade, amount) to ColorUtils.blendARGB(bottom, shade, amount * 0.7f)
    }

    /** Escurece ou esbranquiça uma cor conforme o clima. */
    private fun tone(color: Int): Int {
        var result = color
        if (atmosphere.sky == Sky.SNOW) result = ColorUtils.blendARGB(result, Color.WHITE, 0.45f)
        if (atmosphere.sky == Sky.RAIN || atmosphere.sky == Sky.STORM) {
            result = ColorUtils.blendARGB(result, 0xFF3C4A6B.toInt(), 0.35f)
        }
        if (atmosphere.night && theme != LevelTheme.CAVE) result = ColorUtils.blendARGB(result, 0xFF121544.toInt(), 0.5f)
        if (atmosphere.hot) result = ColorUtils.blendARGB(result, 0xFFFFB84D.toInt(), 0.3f)
        return result
    }

    private fun drawStars(canvas: Canvas, w: Float, h: Float, time: Float, shift: Float) {
        for (i in 0 until 70) {
            val twinkle = 0.55f + 0.45f * sin(time * 2f + i)
            fill.color = Color.argb((twinkle * 210).toInt(), 255, 255, 235)
            canvas.drawCircle(wrap(random(i) * w + shift, w), random(i + 100) * h * 0.65f, h * (0.0015f + random(i + 200) * 0.003f), fill)
        }
    }

    private fun drawSunOrMoon(canvas: Canvas, w: Float, h: Float, shiftX: Float, shiftY: Float) {
        if (atmosphere.sky != Sky.CLEAR && atmosphere.sky != Sky.CLOUDY) return
        val x = w * 0.59f + shiftX
        val y = h * 0.2f + shiftY
        val r = h * 0.085f
        val core = if (atmosphere.night) 0xFFF4F1D0.toInt() else 0xFFFFE45C.toInt()
        for (ring in 3 downTo 1) {
            fill.color = ColorUtils.setAlphaComponent(core, 22)
            canvas.drawCircle(x, y, r * (1f + ring * 0.45f), fill)
        }
        fill.color = core
        canvas.drawCircle(x, y, r, fill)
        if (atmosphere.night) {
            fill.color = ColorUtils.setAlphaComponent(0xFFB9B58E.toInt(), 150)
            canvas.drawCircle(x - r * 0.35f, y - r * 0.2f, r * 0.2f, fill)
            canvas.drawCircle(x + r * 0.3f, y + r * 0.35f, r * 0.14f, fill)
        }
    }

    private fun drawClouds(canvas: Canvas, w: Float, h: Float, scroll: Float, time: Float, shiftY: Float) {
        val count = if (atmosphere.sky == Sky.CLEAR) 5 else 10
        val base = if (atmosphere.sky == Sky.STORM) 0xFF6B7090.toInt() else Color.WHITE
        fill.color = ColorUtils.setAlphaComponent(tone(base), 215)
        val span = w * 1.5f
        for (i in 0 until count) {
            val x = wrap(random(i + 7) * span - scroll + time * (8f + random(i) * 12f), span) - w * 0.25f
            val y = h * (0.08f + random(i + 31) * 0.3f) + shiftY
            puff(canvas, x, y, h * (0.04f + random(i + 53) * 0.035f))
        }
    }

    private fun puff(canvas: Canvas, x: Float, y: Float, r: Float) {
        path.reset()
        path.addCircle(x, y, r, Path.Direction.CW)
        path.addCircle(x + r * 1.1f, y - r * 0.45f, r * 1.25f, Path.Direction.CW)
        path.addCircle(x + r * 2.35f, y, r, Path.Direction.CW)
        rect.set(x, y - r * 0.2f, x + r * 2.35f, y + r)
        path.addRect(rect, Path.Direction.CW)
        canvas.drawPath(path, fill)
    }

    private fun drawHills(canvas: Canvas, w: Float, h: Float, scroll: Float, baseline: Float, amplitude: Float, color: Int) {
        path.reset()
        path.moveTo(0f, h)
        var x = 0f
        val step = w / 48f
        while (x <= w + step) {
            val u = (x + scroll) / h
            val y = baseline - sin(u * 2.3f) * amplitude - sin(u * 5.1f + 1f) * amplitude * 0.35f
            path.lineTo(x, y)
            x += step
        }
        path.lineTo(w, h)
        path.close()
        fill.color = color
        canvas.drawPath(path, fill)
    }

    private fun drawTrees(canvas: Canvas, w: Float, h: Float, scroll: Float, ground: Float) {
        val spacing = h * 0.42f
        var index = floor(scroll / spacing).toInt() - 1
        while (index * spacing - scroll < w + spacing) {
            val x = index * spacing - scroll + random(index) * spacing * 0.5f
            val size = h * (0.05f + random(index + 9) * 0.035f)
            fill.color = tone(0xFF7A5234.toInt())
            canvas.drawRect(x - size * 0.14f, ground - size, x + size * 0.14f, h, fill)
            fill.color = tone(0xFF2E9E5B.toInt())
            canvas.drawCircle(x, ground - size * 1.5f, size, fill)
            canvas.drawCircle(x - size * 0.7f, ground - size * 0.9f, size * 0.7f, fill)
            canvas.drawCircle(x + size * 0.7f, ground - size * 0.9f, size * 0.7f, fill)
            index++
        }
        fill.color = tone(0xFF3FAE62.toInt())
        canvas.drawRect(0f, ground + h * 0.02f, w, h, fill)
    }

    private fun drawCrystals(
        canvas: Canvas, w: Float, h: Float, scroll: Float, time: Float, scale: Float, color: Int, shiftY: Float,
    ) {
        val spacing = h * scale
        var index = floor(scroll / spacing).toInt() - 1
        while (index * spacing - scroll < w + spacing) {
            val x = index * spacing - scroll
            val tall = h * scale * (0.6f + random(index + 3) * 0.9f)
            val half = spacing * 0.22f
            for (fromTop in booleanArrayOf(false, true)) {
                val base = if (fromTop) shiftY - h * 0.05f else h + shiftY + h * 0.05f
                val tip = if (fromTop) base + tall * 0.8f else base - tall
                val cx = if (fromTop) x + spacing * 0.5f else x
                path.reset()
                path.moveTo(cx - half, base)
                path.lineTo(cx - half * 0.55f, (base + tip) / 2)
                path.lineTo(cx, tip)
                path.lineTo(cx + half * 0.7f, (base + tip) / 2)
                path.lineTo(cx + half, base)
                path.close()
                fill.color = color
                canvas.drawPath(path, fill)
            }
            val glow = 0.5f + 0.5f * sin(time * 1.8f + index)
            fill.color = Color.argb((40 + glow * 90).toInt(), 140, 240, 255)
            canvas.drawCircle(x, h - tall * 0.75f + shiftY, h * 0.012f, fill)
            index++
        }
    }

    private fun drawTowers(canvas: Canvas, w: Float, h: Float, scroll: Float, shiftY: Float) {
        val spacing = h * 0.55f
        var index = floor(scroll / spacing).toInt() - 1
        while (index * spacing - scroll < w + spacing) {
            val x = index * spacing - scroll
            val tall = h * (0.3f + random(index + 17) * 0.22f)
            val width = h * 0.13f
            val top = h * 0.88f - tall + shiftY
            fill.color = tone(0xFFB59BE0.toInt())
            canvas.drawRect(x, top, x + width, h, fill)
            path.reset()
            path.moveTo(x - width * 0.18f, top)
            path.lineTo(x + width / 2, top - width * 1.1f)
            path.lineTo(x + width * 1.18f, top)
            path.close()
            fill.color = tone(0xFFE86A92.toInt())
            canvas.drawPath(path, fill)
            fill.color = if (atmosphere.night) 0xFFFFE27A.toInt() else tone(0xFF7E64B8.toInt())
            rect.set(x + width * 0.34f, top + width * 0.4f, x + width * 0.66f, top + width * 1f)
            canvas.drawRoundRect(rect, width * 0.16f, width * 0.16f, fill)
            index++
        }
    }

    private fun drawCloudSea(canvas: Canvas, w: Float, h: Float, scroll: Float, baseline: Float, time: Float) {
        fill.color = ColorUtils.setAlphaComponent(tone(Color.WHITE), 230)
        val spacing = h * 0.14f
        var index = floor(scroll / spacing).toInt() - 1
        while (index * spacing - scroll < w + spacing) {
            val x = index * spacing - scroll
            val bob = sin(time + index) * h * 0.008f
            canvas.drawCircle(x, baseline + bob + random(index) * h * 0.04f, spacing * 0.75f, fill)
            index++
        }
        canvas.drawRect(0f, baseline + h * 0.05f, w, h, fill)
    }

    private fun drawRain(canvas: Canvas, w: Float, h: Float, time: Float, scroll: Float, drops: Int) {
        line.color = Color.argb(150, 200, 225, 255)
        line.strokeWidth = h * 0.0028f
        for (i in 0 until drops) {
            val speed = 1.4f + random(i + 11) * 0.8f
            val y = wrap(random(i) + time * speed, 1.1f) * h - h * 0.05f
            val x = wrap(random(i + 57) * w * 1.2f - y * 0.18f - scroll * 0.6f, w * 1.2f) - w * 0.1f
            canvas.drawLine(x, y, x - h * 0.008f, y + h * 0.04f, line)
        }
    }

    private fun drawSnow(canvas: Canvas, w: Float, h: Float, time: Float, scroll: Float) {
        fill.color = Color.argb(230, 255, 255, 255)
        for (i in 0 until 110) {
            val speed = 0.07f + random(i + 11) * 0.12f
            val y = wrap(random(i) + time * speed, 1.05f) * h
            val sway = sin(time * 1.3f + i) * h * 0.02f
            val x = wrap(random(i + 57) * w - scroll * 0.4f + sway, w)
            canvas.drawCircle(x, y, h * (0.003f + random(i + 83) * 0.005f), fill)
        }
    }

    private fun drawFireflies(canvas: Canvas, w: Float, h: Float, time: Float, scroll: Float) {
        for (i in 0 until 22) {
            val x = wrap(random(i + 5) * w + sin(time * 0.6f + i) * h * 0.08f - scroll * 0.7f, w)
            val y = h * (0.45f + random(i + 41) * 0.42f) + sin(time * 1.1f + i * 2) * h * 0.04f
            val glow = 0.5f + 0.5f * sin(time * 3f + i * 1.7f)
            fill.color = Color.argb((glow * 70).toInt(), 210, 255, 120)
            canvas.drawCircle(x, y, h * 0.016f, fill)
            fill.color = Color.argb((90 + glow * 165).toInt(), 235, 255, 150)
            canvas.drawCircle(x, y, h * 0.0045f, fill)
        }
    }

    companion object {
        /** Número pseudoaleatório estável entre 0 e 1 para um índice. */
        fun random(i: Int): Float {
            val value = sin(i * 12.9898 + 4.1414) * 43758.5453
            return (value - floor(value)).toFloat()
        }

        fun wrap(value: Float, size: Float): Float {
            val rest = value % size
            return if (rest < 0) rest + size else rest
        }

        const val TAU = (2 * PI).toFloat()
    }
}
