package com.skyhop.adventure.game.engine

import kotlin.math.abs
import kotlin.math.sin

/** Todas as medidas do motor são em blocos; o desenho converte para pixels. */
object Physics {
    const val STEP = 1f / 120f
    const val GRAVITY = 40f
    const val MAX_FALL = 18f
    const val RUN_SPEED = 6.5f
    const val GROUND_ACCEL = 60f
    const val AIR_ACCEL = 40f
    const val SLIPPERY_ACCEL = 14f
    const val JUMP_SPEED = 14.8f
    const val SUPER_JUMP_SPEED = 19.5f
    const val SPRING_SPEED = 21f
    const val STOMP_BOUNCE = 11f
    const val JUMP_CUT = 2.4f
    const val COYOTE_TIME = 0.1f
    const val JUMP_BUFFER = 0.12f
    const val DASH_SPEED = 13f
    const val DASH_TIME = 0.18f
    const val DASH_COOLDOWN = 1.0f
    const val SUPER_COOLDOWN = 1.2f
    const val INVULNERABLE_TIME = 1.6f
    const val CRUMBLE_DELAY = 0.55f
    const val CRUMBLE_RESPAWN = 3.0f
    const val MOVER_WIDTH = 3f
    const val MOVER_HEIGHT = 0.5f
    const val MOVER_RANGE_X = 4f
    const val MOVER_RANGE_Y = 3f
    const val MOVER_SPEED = 2f
}

/** Efeitos do clima sobre a jogabilidade. */
data class Modifiers(
    val slippery: Boolean = false,
    val wind: Float = 0f,
)

/** Estado dos controles em um passo da simulação. */
data class Input(
    val axis: Float = 0f,
    val jump: Boolean = false,
    val dash: Boolean = false,
    val superJump: Boolean = false,
)

enum class GameEvent {
    JUMP, SUPER_JUMP, DASH, LAND, SPRING, COIN, HEART, STOMP, CHECKPOINT,
    HURT, SHIELD_BREAK, SHIELD_OFFER, TIME_UP, WIN, GAME_OVER
}

enum class Status { PLAYING, WON, LOST }

class Player {
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var facing = 1
    var onGround = false
    var coyote = 0f
    var jumpBuffer = 0f
    var jumpWasHeld = false
    var jumpCuttable = false
    var dashTime = 0f
    var dashCooldown = 0f
    var airDash = true
    var superCooldown = 0f
    var airBoost = true
    var invulnerable = 0f
    var ridingMover = -1

    val right get() = x + WIDTH
    val bottom get() = y + HEIGHT
    val centerX get() = x + WIDTH / 2
    val centerY get() = y + HEIGHT / 2

    fun copy(): Player = Player().also {
        it.x = x; it.y = y; it.vx = vx; it.vy = vy; it.facing = facing
        it.onGround = onGround; it.coyote = coyote; it.jumpBuffer = jumpBuffer
        it.jumpWasHeld = jumpWasHeld; it.jumpCuttable = jumpCuttable
        it.dashTime = dashTime; it.dashCooldown = dashCooldown; it.airDash = airDash
        it.superCooldown = superCooldown; it.airBoost = airBoost
        it.invulnerable = invulnerable; it.ridingMover = ridingMover
    }

    companion object {
        const val WIDTH = 0.72f
        const val HEIGHT = 0.95f
    }
}

/** Inimigo terrestre: patrulha e vira em paredes e beiradas. */
class Walker(var x: Float, val y: Float, var direction: Int, var alive: Boolean = true) {
    fun copy() = Walker(x, y, direction, alive)

    companion object {
        const val WIDTH = 0.85f
        const val HEIGHT = 0.7f
    }
}

/** Inimigo voador: trajetória calculada a partir do tempo. */
class Flyer(private val originX: Float, private val originY: Float, var alive: Boolean = true) {
    fun x(time: Float) = originX + sin(time * 0.9f + originX) * 2.2f
    fun y(time: Float) = originY + sin(time * 2.2f + originX) * 0.7f
    fun copy() = Flyer(originX, originY, alive)

    companion object {
        const val WIDTH = 0.8f
        const val HEIGHT = 0.6f
    }
}

/** Plataforma móvel em vai e vem, também função do tempo. */
object Movers {
    private fun offset(time: Float, range: Float): Float {
        val period = 2 * range / Physics.MOVER_SPEED
        val phase = (time % period) / period
        return range * (1f - abs(2f * phase - 1f))
    }

    fun x(spec: MoverSpec, time: Float): Float =
        if (spec.vertical) spec.col.toFloat() else spec.col + offset(time, Physics.MOVER_RANGE_X)

    fun y(spec: MoverSpec, time: Float): Float =
        if (spec.vertical) spec.row - offset(time, Physics.MOVER_RANGE_Y) else spec.row.toFloat()
}
