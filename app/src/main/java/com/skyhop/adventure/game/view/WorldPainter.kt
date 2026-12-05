package com.skyhop.adventure.game.view

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import com.skyhop.adventure.game.Atmosphere
import com.skyhop.adventure.game.Sky
import com.skyhop.adventure.game.engine.Flyer
import com.skyhop.adventure.game.engine.Level
import com.skyhop.adventure.game.engine.LevelTheme
import com.skyhop.adventure.game.engine.Movers
import com.skyhop.adventure.game.engine.Physics
import com.skyhop.adventure.game.engine.Tile
import com.skyhop.adventure.game.engine.Walker
import com.skyhop.adventure.game.engine.World
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Desenha blocos, itens e inimigos. A câmera é aplicada em blocos antes de converter para pixels. */
class WorldPainter(private val level: Level, private val atmosphere: Atmosphere) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = INK
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val rect = RectF()
    private val path = Path()

    private val body: Int
    private val top: Int
    private val brick: Int

    init {
        val (ground, grass, wall) = when (level.theme) {
            LevelTheme.MEADOW -> Triple(0xFFA8673D.toInt(), 0xFF62D26F.toInt(), 0xFFD98B52.toInt())
            LevelTheme.CAVE -> Triple(0xFF4D3C7E.toInt(), 0xFF9D7BFF.toInt(), 0xFF5E4B99.toInt())
            LevelTheme.CASTLE -> Triple(0xFF8F7CC0.toInt(), 0xFFFFE08A.toInt(), 0xFFB4A0DE.toInt())
        }
        body = shade(ground)
        top = if (atmosphere.sky == Sky.SNOW) 0xFFF4FAFF.toInt() else shade(grass)
        brick = shade(wall)
    }

    private fun shade(color: Int): Int =
        if (atmosphere.night && level.theme != LevelTheme.CAVE) {
            ColorUtils.blendARGB(color, 0xFF161A4A.toInt(), 0.28f)
        } else {
            color
        }

    private var size = 1f
    private var camX = 0f
    private var camY = 0f

    private fun px(x: Float) = (x - camX) * size
    private fun py(y: Float) = (y - camY) * size

    fun draw(canvas: Canvas, world: World, camX: Float, camY: Float, size: Float, viewWidth: Int) {
        this.camX = camX
        this.camY = camY
        this.size = size
        outline.strokeWidth = size * 0.05f

        val first = max(0, floor(camX).toInt() - 1)
        val last = min(level.width - 1, first + (viewWidth / size).toInt() + 3)
        for (row in 0 until level.height) {
            for (col in first..last) drawTile(canvas, col, row, world.time)
        }
        drawCheckpoints(canvas, world)
        drawCrumblers(canvas, world)
        drawMovers(canvas, world)
        drawItems(canvas, world)
        drawEnemies(canvas, world)
    }

    private fun drawTile(canvas: Canvas, col: Int, row: Int, time: Float) {
        val x = px(col.toFloat())
        val y = py(row.toFloat())
        when (level.tileAt(col, row)) {
            Tile.GROUND -> {
                val exposed = level.tileAt(col, row - 1) != Tile.GROUND && row > 0
                fill.color = body
                canvas.drawRect(x, y, x + size + 1, y + size + 1, fill)
                fill.color = ColorUtils.blendARGB(body, Color.BLACK, 0.16f)
                canvas.drawCircle(x + size * (0.2f + Scenery.random(col * 31 + row) * 0.6f), y + size * 0.62f, size * 0.09f, fill)
                canvas.drawCircle(x + size * Scenery.random(col * 17 + row * 5), y + size * 0.3f, size * 0.05f, fill)
                if (exposed) {
                    fill.color = top
                    canvas.drawRect(x, y, x + size + 1, y + size * 0.24f, fill)
                    for (i in 0..2) canvas.drawCircle(x + size * (0.17f + i * 0.33f), y + size * 0.22f, size * 0.13f, fill)
                    fill.color = ColorUtils.blendARGB(top, Color.WHITE, 0.45f)
                    canvas.drawRect(x, y, x + size + 1, y + size * 0.06f, fill)
                }
            }
            Tile.BRICK -> {
                fill.color = brick
                canvas.drawRect(x, y, x + size + 1, y + size + 1, fill)
                rect.set(x + size * 0.04f, y + size * 0.04f, x + size * 0.96f, y + size * 0.46f)
                fill.color = ColorUtils.blendARGB(brick, Color.WHITE, 0.14f)
                canvas.drawRoundRect(rect, size * 0.08f, size * 0.08f, fill)
                rect.set(x + size * 0.04f, y + size * 0.54f, x + size * 0.46f, y + size * 0.96f)
                canvas.drawRoundRect(rect, size * 0.08f, size * 0.08f, fill)
                rect.set(x + size * 0.54f, y + size * 0.54f, x + size * 0.96f, y + size * 0.96f)
                canvas.drawRoundRect(rect, size * 0.08f, size * 0.08f, fill)
            }
            Tile.ONEWAY -> drawPlank(canvas, x, y, size, 0xFFE0A458.toInt())
            Tile.SPIKE -> {
                for (i in 0..2) {
                    val left = x + size * i / 3f
                    path.reset()
                    path.moveTo(left, y + size)
                    path.lineTo(left + size / 6f, y + size * 0.42f)
                    path.lineTo(left + size / 3f, y + size)
                    path.close()
                    fill.color = if (level.theme == LevelTheme.CAVE) 0xFF8FF3FF.toInt() else 0xFFD9DEEA.toInt()
                    canvas.drawPath(path, fill)
                    canvas.drawPath(path, outline)
                }
            }
            Tile.SPRING -> {
                fill.color = body
                canvas.drawRect(x, y + size * 0.4f, x + size + 1, y + size + 1, fill)
                val bounce = abs(sin(time * 4f)) * size * 0.05f
                for (i in 0..2) {
                    canvas.drawLine(x + size * 0.2f, y + size * (0.2f + i * 0.14f), x + size * 0.8f, y + size * (0.28f + i * 0.14f), outline)
                }
                rect.set(x + size * 0.06f, y - bounce, x + size * 0.94f, y + size * 0.2f - bounce)
                fill.color = 0xFFFF4D8D.toInt()
                canvas.drawRoundRect(rect, size * 0.1f, size * 0.1f, fill)
                canvas.drawRoundRect(rect, size * 0.1f, size * 0.1f, outline)
            }
            Tile.GOAL -> drawFlag(canvas, x, y, time)
            Tile.EMPTY -> Unit
        }
    }

    private fun drawPlank(canvas: Canvas, x: Float, y: Float, width: Float, color: Int) {
        rect.set(x, y, x + width + 1, y + size * 0.3f)
        fill.color = shade(color)
        canvas.drawRoundRect(rect, size * 0.1f, size * 0.1f, fill)
        fill.color = ColorUtils.blendARGB(fill.color, Color.WHITE, 0.35f)
        canvas.drawRect(x + size * 0.06f, y + size * 0.03f, x + width - size * 0.06f, y + size * 0.1f, fill)
        canvas.drawRoundRect(rect, size * 0.1f, size * 0.1f, outline)
    }

    private fun drawFlag(canvas: Canvas, x: Float, y: Float, time: Float) {
        val poleTop = y - size * 2.6f
        fill.color = Color.argb(45, 255, 235, 120)
        canvas.drawCircle(x + size / 2, poleTop + size * 0.6f, size * (1.1f + sin(time * 3f) * 0.1f), fill)
        fill.color = 0xFFEDEFF7.toInt()
        canvas.drawRect(x + size * 0.45f, poleTop, x + size * 0.55f, y + size, fill)
        val wave = sin(time * 5f) * size * 0.1f
        path.reset()
        path.moveTo(x + size * 0.55f, poleTop + size * 0.1f)
        path.quadTo(x + size * 1.1f, poleTop + size * 0.1f + wave, x + size * 1.6f, poleTop + size * 0.45f)
        path.quadTo(x + size * 1.1f, poleTop + size * 0.7f - wave, x + size * 0.55f, poleTop + size * 0.9f)
        path.close()
        fill.color = 0xFFFF5D73.toInt()
        canvas.drawPath(path, fill)
        canvas.drawPath(path, outline)
        fill.color = 0xFFFFD93D.toInt()
        canvas.drawCircle(x + size * 0.5f, poleTop, size * 0.16f, fill)
        canvas.drawCircle(x + size * 0.5f, poleTop, size * 0.16f, outline)
    }

    private fun drawCheckpoints(canvas: Canvas, world: World) {
        level.checkpoints.forEachIndexed { i, cell ->
            val x = px(cell.col.toFloat())
            val y = py(cell.row.toFloat())
            val active = i <= world.checkpoint
            fill.color = 0xFFEDEFF7.toInt()
            canvas.drawRect(x + size * 0.46f, y - size * 0.5f, x + size * 0.54f, y + size, fill)
            fill.color = if (active) 0xFF4DFFB4.toInt() else 0xFF9AA0B8.toInt()
            if (active) {
                val pulse = size * (0.32f + sin(world.time * 5f) * 0.05f)
                fill.alpha = 80
                canvas.drawCircle(x + size / 2, y - size * 0.5f, pulse, fill)
                fill.alpha = 255
            }
            canvas.drawCircle(x + size / 2, y - size * 0.5f, size * 0.2f, fill)
            canvas.drawCircle(x + size / 2, y - size * 0.5f, size * 0.2f, outline)
        }
    }

    private fun drawCrumblers(canvas: Canvas, world: World) {
        level.crumblers.forEachIndexed { i, cell ->
            if (!world.isCrumblerStanding(i)) return@forEachIndexed
            val shaking = world.crumble[i] >= 0f
            val shake = if (shaking) sin(world.time * 60f) * size * 0.05f else 0f
            val x = px(cell.col.toFloat()) + shake
            val y = py(cell.row.toFloat())
            drawPlank(canvas, x, y, size, if (shaking) 0xFFFF8A65.toInt() else 0xFFF2D0A4.toInt())
            canvas.drawLine(x + size * 0.35f, y, x + size * 0.5f, y + size * 0.16f, outline)
            canvas.drawLine(x + size * 0.5f, y + size * 0.16f, x + size * 0.44f, y + size * 0.3f, outline)
        }
    }

    private fun drawMovers(canvas: Canvas, world: World) {
        for (spec in level.movers) {
            val x = px(Movers.x(spec, world.time))
            val y = py(Movers.y(spec, world.time))
            val width = Physics.MOVER_WIDTH * size
            rect.set(x, y, x + width, y + Physics.MOVER_HEIGHT * size)
            fill.color = 0xFF4CC9F0.toInt()
            canvas.drawRoundRect(rect, size * 0.2f, size * 0.2f, fill)
            canvas.drawRoundRect(rect, size * 0.2f, size * 0.2f, outline)
            fill.color = Color.WHITE
            for (i in 0..2) canvas.drawCircle(x + width * (0.25f + i * 0.25f), y + size * 0.25f, size * 0.08f, fill)
        }
    }

    private fun drawItems(canvas: Canvas, world: World) {
        level.coins.forEachIndexed { i, cell ->
            if (world.coinTaken[i]) return@forEachIndexed
            val cx = px(cell.col + 0.5f)
            val cy = py(cell.row + 0.5f) + sin(world.time * 4f + cell.col) * size * 0.06f
            val half = size * 0.28f * max(0.2f, abs(cos(world.time * 3.2f + cell.col * 0.5f)))
            fill.color = Color.argb(50, 255, 220, 70)
            canvas.drawCircle(cx, cy, size * 0.42f, fill)
            rect.set(cx - half, cy - size * 0.28f, cx + half, cy + size * 0.28f)
            fill.color = 0xFFFFCB2B.toInt()
            canvas.drawOval(rect, fill)
            canvas.drawOval(rect, outline)
            rect.inset(half * 0.45f, size * 0.1f)
            fill.color = 0xFFFFF0A8.toInt()
            canvas.drawOval(rect, fill)
        }
        level.hearts.forEachIndexed { i, cell ->
            if (world.heartTaken[i]) return@forEachIndexed
            val pulse = 1f + sin(world.time * 6f) * 0.08f
            drawHeart(canvas, px(cell.col + 0.5f), py(cell.row + 0.5f), size * 0.34f * pulse)
        }
    }

    private fun drawHeart(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        path.reset()
        path.moveTo(cx, cy + r)
        path.cubicTo(cx - r * 1.7f, cy - r * 0.1f, cx - r * 0.8f, cy - r * 1.35f, cx, cy - r * 0.45f)
        path.cubicTo(cx + r * 0.8f, cy - r * 1.35f, cx + r * 1.7f, cy - r * 0.1f, cx, cy + r)
        path.close()
        fill.color = 0xFFFF4D6D.toInt()
        canvas.drawPath(path, fill)
        canvas.drawPath(path, outline)
    }

    private fun drawEnemies(canvas: Canvas, world: World) {
        for (walker in world.walkers) {
            if (!walker.alive) continue
            drawSlime(canvas, px(walker.x + Walker.WIDTH / 2), py(walker.y + Walker.HEIGHT), walker.direction, world.time + walker.x)
        }
        for (flyer in world.flyers) {
            if (!flyer.alive) continue
            drawBat(canvas, px(flyer.x(world.time) + Flyer.WIDTH / 2), py(flyer.y(world.time) + Flyer.HEIGHT / 2), world.time)
        }
    }

    private fun drawSlime(canvas: Canvas, cx: Float, bottom: Float, direction: Int, time: Float) {
        val squash = sin(time * 8f) * 0.07f
        val half = size * 0.45f * (1f + squash)
        val tall = size * 0.72f * (1f - squash)
        path.reset()
        path.moveTo(cx - half, bottom)
        path.cubicTo(cx - half, bottom - tall * 1.35f, cx + half, bottom - tall * 1.35f, cx + half, bottom)
        path.close()
        fill.color = when (level.theme) {
            LevelTheme.MEADOW -> 0xFFB15CFF.toInt()
            LevelTheme.CAVE -> 0xFF3DDC97.toInt()
            LevelTheme.CASTLE -> 0xFFFF7A59.toInt()
        }
        canvas.drawPath(path, fill)
        canvas.drawPath(path, outline)
        for (side in intArrayOf(-1, 1)) {
            val ex = cx + side * size * 0.15f + direction * size * 0.07f
            val ey = bottom - tall * 0.55f
            fill.color = Color.WHITE
            canvas.drawCircle(ex, ey, size * 0.11f, fill)
            fill.color = INK
            canvas.drawCircle(ex + direction * size * 0.04f, ey, size * 0.055f, fill)
            canvas.drawLine(ex - side * size * 0.1f, ey - size * 0.1f, ex + side * size * 0.12f, ey - size * 0.19f, outline)
        }
    }

    private fun drawBat(canvas: Canvas, cx: Float, cy: Float, time: Float) {
        val flap = sin(time * 14f) * size * 0.22f
        fill.color = 0xFF3A2A66.toInt()
        for (side in intArrayOf(-1, 1)) {
            path.reset()
            path.moveTo(cx + side * size * 0.18f, cy)
            path.quadTo(cx + side * size * 0.55f, cy - size * 0.35f - flap, cx + side * size * 0.8f, cy - flap)
            path.quadTo(cx + side * size * 0.55f, cy - flap * 0.2f, cx + side * size * 0.45f, cy + size * 0.2f - flap * 0.3f)
            path.quadTo(cx + side * size * 0.3f, cy + size * 0.05f, cx + side * size * 0.18f, cy + size * 0.15f)
            path.close()
            canvas.drawPath(path, fill)
            canvas.drawPath(path, outline)
        }
        fill.color = 0xFF6A4BC4.toInt()
        canvas.drawCircle(cx, cy, size * 0.27f, fill)
        canvas.drawCircle(cx, cy, size * 0.27f, outline)
        fill.color = 0xFFFFE45C.toInt()
        canvas.drawCircle(cx - size * 0.1f, cy - size * 0.04f, size * 0.065f, fill)
        canvas.drawCircle(cx + size * 0.1f, cy - size * 0.04f, size * 0.065f, fill)
    }

    private companion object {
        const val INK = 0xFF2A1E4A.toInt()
    }
}
