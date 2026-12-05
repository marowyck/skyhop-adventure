package com.skyhop.adventure.game.view

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.sin

/** Cores do herói, compradas com as moedas acumuladas. */
data class HeroSkin(val name: String, val body: Int, val accent: Int, val price: Int) {
    companion object {
        val ALL = listOf(
            HeroSkin("Coral", 0xFFFF6B6B.toInt(), 0xFFFFD93D.toInt(), 0),
            HeroSkin("Menta", 0xFF2EC4B6.toInt(), 0xFFFF9F1C.toInt(), 40),
            HeroSkin("Oceano", 0xFF3A86FF.toInt(), 0xFF8AF3FF.toInt(), 90),
            HeroSkin("Uva", 0xFF8E5CFF.toInt(), 0xFFFF77C8.toInt(), 150),
            HeroSkin("Sol", 0xFFFFB627.toInt(), 0xFFE5383B.toInt(), 220),
            HeroSkin("Meia-noite", 0xFF2B2D5C.toInt(), 0xFF7CFFCB.toInt(), 320),
        )

        fun at(index: Int) = ALL.getOrElse(index) { ALL.first() }
    }
}

data class HeroPose(
    val time: Float,
    val running: Boolean = false,
    val airborne: Boolean = false,
    val rising: Boolean = false,
    val facing: Int = 1,
    val dashing: Boolean = false,
)

/** Desenha o herói; a selfie, quando existe, vira o rosto. */
class HeroPainter {
    var skin: HeroSkin = HeroSkin.ALL.first()

    var avatar: Bitmap? = null
        set(value) {
            field = value
            shader = value?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        }

    private var shader: BitmapShader? = null
    private val shaderMatrix = Matrix()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val face = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = INK
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val rect = RectF()
    private val path = Path()

    /** @param cx centro horizontal; @param bottom posição dos pés; @param size um bloco em pixels. */
    fun draw(canvas: Canvas, cx: Float, bottom: Float, size: Float, pose: HeroPose) {
        val wave = sin(pose.time * 16f)
        val stretchY = when {
            pose.dashing -> 0.85f
            pose.rising -> 1.1f
            pose.airborne -> 1.04f
            pose.running -> 1f + wave * 0.03f
            else -> 1f + sin(pose.time * 3f) * 0.025f
        }
        val stretchX = 2f - stretchY

        canvas.save()
        canvas.translate(cx, bottom)
        canvas.scale(stretchX * pose.facing, stretchY)
        outline.strokeWidth = size * 0.045f

        drawScarf(canvas, size, pose)
        drawLegs(canvas, size, pose, wave)

        rect.set(-0.28f * size, -0.55f * size, 0.28f * size, -0.14f * size)
        fill.color = skin.body
        canvas.drawRoundRect(rect, 0.17f * size, 0.17f * size, fill)
        canvas.drawRoundRect(rect, 0.17f * size, 0.17f * size, outline)
        fill.color = skin.accent
        canvas.drawCircle(0.04f * size, -0.31f * size, 0.07f * size, fill)

        drawHead(canvas, 0.02f * size, -0.76f * size, 0.31f * size, pose)
        canvas.restore()
    }

    private fun drawScarf(canvas: Canvas, size: Float, pose: HeroPose) {
        val flap = sin(pose.time * (if (pose.running || pose.airborne) 18f else 5f)) * 0.06f
        val length = if (pose.dashing) 0.85f else if (pose.running || pose.airborne) 0.55f else 0.32f
        path.reset()
        path.moveTo(-0.1f * size, -0.55f * size)
        path.quadTo(-length * 0.6f * size, (-0.6f + flap) * size, -length * size, (-0.46f - flap) * size)
        path.quadTo(-length * 0.6f * size, (-0.42f + flap) * size, -0.12f * size, -0.43f * size)
        path.close()
        fill.color = skin.accent
        canvas.drawPath(path, fill)
        canvas.drawPath(path, outline)
    }

    private fun drawLegs(canvas: Canvas, size: Float, pose: HeroPose, wave: Float) {
        val swing = if (pose.running && !pose.airborne) wave * 0.14f else 0f
        val lift = if (pose.airborne) 0.07f else 0f
        for (side in intArrayOf(-1, 1)) {
            val x = (side * 0.13f + side * swing) * size
            val up = (lift + if (side * swing > 0) swing * 0.4f else 0f) * size
            rect.set(x - 0.1f * size, -0.18f * size - up, x + 0.12f * size, -up)
            fill.color = INK
            canvas.drawRoundRect(rect, 0.07f * size, 0.07f * size, fill)
        }
    }

    private fun drawHead(canvas: Canvas, x: Float, y: Float, radius: Float, pose: HeroPose) {
        val photo = avatar
        val photoShader = shader
        if (photo != null && photoShader != null) {
            val scale = radius * 2 / photo.width
            shaderMatrix.reset()
            shaderMatrix.setScale(scale, scale)
            shaderMatrix.postTranslate(x - radius, y - radius)
            photoShader.setLocalMatrix(shaderMatrix)
            face.shader = photoShader
            // A foto não deve aparecer espelhada quando o herói anda para a esquerda.
            canvas.save()
            canvas.scale(pose.facing.toFloat(), 1f, x, y)
            canvas.drawCircle(x, y, radius, face)
            canvas.restore()
        } else {
            fill.color = SKIN_TONE
            canvas.drawCircle(x, y, radius, fill)
            fill.color = INK
            val blink = pose.time % 3.2f < 0.12f
            for (eye in floatArrayOf(0.1f, 0.62f)) {
                val ex = x + radius * eye
                rect.set(
                    ex - radius * 0.12f, y - radius * (if (blink) 0.04f else 0.24f),
                    ex + radius * 0.12f, y + radius * (if (blink) 0.02f else 0.1f),
                )
                canvas.drawOval(rect, fill)
            }
            rect.set(x + radius * 0.05f, y + radius * 0.1f, x + radius * 0.65f, y + radius * 0.58f)
            canvas.drawArc(rect, 20f, 140f, false, outline)
        }
        canvas.drawCircle(x, y, radius, outline)

        // Boné na cor do traje.
        path.reset()
        rect.set(x - radius * 1.08f, y - radius * 1.16f, x + radius * 1.08f, y + radius * 0.5f)
        path.arcTo(rect, 195f, 150f, true)
        path.close()
        fill.color = skin.body
        canvas.drawPath(path, fill)
        canvas.drawPath(path, outline)
        rect.set(x + radius * 0.45f, y - radius * 0.68f, x + radius * 1.45f, y - radius * 0.46f)
        canvas.drawRoundRect(rect, radius * 0.12f, radius * 0.12f, fill)
        canvas.drawRoundRect(rect, radius * 0.12f, radius * 0.12f, outline)
        fill.color = Color.WHITE
        canvas.drawCircle(x, y - radius * 0.82f, radius * 0.14f, fill)
    }

    private companion object {
        const val INK = 0xFF2A1E4A.toInt()
        const val SKIN_TONE = 0xFFFFD7B0.toInt()
    }
}
