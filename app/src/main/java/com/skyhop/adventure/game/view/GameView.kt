package com.skyhop.adventure.game.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.core.content.res.ResourcesCompat
import com.skyhop.adventure.R
import com.skyhop.adventure.device.MotionSensors
import com.skyhop.adventure.game.Atmosphere
import com.skyhop.adventure.game.engine.GameEvent
import com.skyhop.adventure.game.engine.Input
import com.skyhop.adventure.game.engine.Physics
import com.skyhop.adventure.game.engine.Player
import com.skyhop.adventure.game.engine.World
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Comandos escritos pela interface e pelos sensores, lidos pela thread do jogo. */
class Controls {
    @Volatile var left = false
    @Volatile var right = false
    @Volatile var jumpHeld = false
    val jumpTap = AtomicBoolean()
    val dash = AtomicBoolean()
    val superJump = AtomicBoolean()

    fun pressJump(pressed: Boolean) {
        jumpHeld = pressed
        if (pressed) jumpTap.set(true)
    }

    fun releaseAll() {
        left = false
        right = false
        jumpHeld = false
    }
}

/** Fotografia dos números da partida para o placar na tela. */
data class Hud(
    val lives: Int,
    val coins: Int,
    val totalCoins: Int,
    val score: Int,
    val secondsLeft: Int,
    val elapsed: Int,
    val livesLost: Int,
    val shield: Boolean,
)

/** Superfície do jogo, com laço de passo fixo em uma thread própria. */
class GameView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    SurfaceView(context, attrs), SurfaceHolder.Callback {

    interface Listener {
        fun onHud(hud: Hud)
        fun onEvent(event: GameEvent, hud: Hud)
    }

    private class Particle(
        var x: Float, var y: Float, var vx: Float, var vy: Float,
        var life: Float, val color: Int, val radius: Float, val gravity: Float,
    )

    private class Label(var x: Float, var y: Float, var life: Float, val text: String, val color: Int)

    val controls = Controls()

    @Volatile var paused = false
    @Volatile var tiltEnabled = false
    var motion: MotionSensors? = null

    private val shieldRequest = AtomicBoolean()
    private val main = Handler(Looper.getMainLooper())

    private var world: World? = null
    private var listener: Listener? = null
    private lateinit var scenery: Scenery
    private lateinit var painter: WorldPainter
    private val hero = HeroPainter()

    private var loop: Thread? = null
    @Volatile private var running = false

    private var camX = -1f
    private var camY = 0f
    private var clock = 0f
    private var lastHud: Hud? = null
    private val particles = ArrayList<Particle>()
    private val labels = ArrayList<Label>()

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = if (isInEditMode) Typeface.DEFAULT_BOLD else ResourcesCompat.getFont(context, R.font.lilita_one)
    }

    init {
        holder.addCallback(this)
        isFocusable = true
    }

    fun setup(world: World, atmosphere: Atmosphere, skin: HeroSkin, avatar: Bitmap?, listener: Listener) {
        this.world = world
        this.listener = listener
        scenery = Scenery(world.level.theme, atmosphere)
        painter = WorldPainter(world.level, atmosphere)
        hero.skin = skin
        hero.avatar = avatar
    }

    fun grantShield() = shieldRequest.set(true)

    override fun surfaceCreated(holder: SurfaceHolder) {
        if (world == null || running) return
        running = true
        loop = thread(name = "game-loop") { runLoop() }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        running = false
        loop?.join(1000)
        loop = null
    }

    private fun runLoop() {
        var last = SystemClock.elapsedRealtimeNanos()
        var accumulator = 0f
        while (running) {
            val now = SystemClock.elapsedRealtimeNanos()
            val frame = min((now - last) / 1e9f, MAX_FRAME)
            last = now
            val game = world ?: return

            if (shieldRequest.getAndSet(false)) game.grantShield()
            if (paused) {
                accumulator = 0f
            } else {
                clock += frame
                accumulator += frame
                while (accumulator >= Physics.STEP && !paused) {
                    accumulator -= Physics.STEP
                    game.step(readInput())
                    if (game.events.isNotEmpty()) dispatchEvents(game)
                }
                updateEffects(game, frame)
            }
            publishHud(game)
            render(game, frame)

            val spent = (SystemClock.elapsedRealtimeNanos() - now) / 1_000_000
            if (spent < FRAME_MS) SystemClock.sleep(FRAME_MS - spent)
        }
    }

    private fun readInput(): Input {
        var axis = 0f
        if (controls.left) axis -= 1f
        if (controls.right) axis += 1f
        if (axis == 0f && tiltEnabled) axis = motion?.tilt ?: 0f
        val tapped = controls.jumpTap.getAndSet(false)
        return Input(
            axis = axis,
            jump = controls.jumpHeld || tapped,
            dash = controls.dash.getAndSet(false),
            superJump = controls.superJump.getAndSet(false),
        )
    }

    private fun snapshot(game: World) = Hud(
        lives = game.lives,
        coins = game.coinsCollected,
        totalCoins = game.level.coins.size,
        score = game.score,
        secondsLeft = max(0f, game.timeLeft).toInt(),
        elapsed = game.time.toInt(),
        livesLost = game.livesLost,
        shield = game.shield,
    )

    private fun publishHud(game: World) {
        val hud = snapshot(game)
        if (hud == lastHud) return
        lastHud = hud
        main.post { listener?.onHud(hud) }
    }

    private fun dispatchEvents(game: World) {
        val events = ArrayList(game.events)
        game.events.clear()
        val hud = snapshot(game)
        for (event in events) {
            celebrate(event, game.player)
            // A oferta de ajuda congela o jogo na hora, antes que a interface responda.
            if (event == GameEvent.SHIELD_OFFER) {
                paused = true
                controls.releaseAll()
            }
            main.post { listener?.onEvent(event, hud) }
        }
    }

    private fun celebrate(event: GameEvent, p: Player) {
        val x = p.centerX
        val y = p.centerY
        when (event) {
            GameEvent.JUMP, GameEvent.LAND -> burst(x, p.bottom, 7, 0x99FFFFFF.toInt(), 2.2f, 3f)
            GameEvent.COIN -> {
                burst(x, y, 10, 0xFFFFD93D.toInt(), 3.5f, 6f)
                labels += Label(x, p.y, 0.8f, "+100", 0xFFFFE45C.toInt())
            }
            GameEvent.STOMP -> {
                burst(x, p.bottom, 16, 0xFFD59BFF.toInt(), 5f, 10f)
                labels += Label(x, p.y, 0.9f, "+200", 0xFFE7C6FF.toInt())
            }
            GameEvent.SUPER_JUMP -> {
                ring(x, p.bottom, 0xFF8AF3FF.toInt())
                labels += Label(x, p.y - 0.2f, 1f, "SUPER PULO!", 0xFF8AF3FF.toInt())
            }
            GameEvent.SPRING -> ring(x, p.bottom, 0xFFFF77C8.toInt())
            GameEvent.DASH -> burst(x, y, 12, 0xCCFFFFFF.toInt(), 4f, 0f)
            GameEvent.CHECKPOINT -> {
                ring(x, y, 0xFF4DFFB4.toInt())
                labels += Label(x, p.y - 0.4f, 1.3f, "CHECKPOINT!", 0xFF4DFFB4.toInt())
            }
            GameEvent.HEART -> labels += Label(x, p.y, 1f, "+1 VIDA", 0xFFFF8FA3.toInt())
            GameEvent.HURT -> burst(x, y, 20, 0xFFFF5D73.toInt(), 5f, 8f)
            GameEvent.SHIELD_BREAK -> ring(x, y, 0xFF4CC9F0.toInt())
            GameEvent.TIME_UP -> labels += Label(x, p.y, 1.5f, "TEMPO ESGOTADO", 0xFFFF5D73.toInt())
            GameEvent.WIN -> for (color in CONFETTI) burst(x, y - 1f, 14, color, 7f, 9f)
            GameEvent.GAME_OVER, GameEvent.SHIELD_OFFER -> Unit
        }
    }

    private fun burst(x: Float, y: Float, count: Int, color: Int, speed: Float, gravity: Float) {
        repeat(count) {
            val angle = Random.nextFloat() * Scenery.TAU
            val force = speed * (0.3f + Random.nextFloat() * 0.7f)
            particles += Particle(
                x, y, cos(angle) * force, sin(angle) * force,
                0.35f + Random.nextFloat() * 0.45f, color, 0.05f + Random.nextFloat() * 0.07f, gravity,
            )
        }
    }

    private fun ring(x: Float, y: Float, color: Int) {
        for (i in 0 until 20) {
            val angle = i / 20f * Scenery.TAU
            particles += Particle(x, y, cos(angle) * 5f, sin(angle) * 2.4f, 0.45f, color, 0.09f, 0f)
        }
    }

    private fun updateEffects(game: World, dt: Float) {
        val p = game.player
        if (p.dashTime > 0f) {
            particles += Particle(p.centerX, p.y + Random.nextFloat() * p.bottom.minus(p.y), 0f, 0f, 0.25f, hero.skin.accent, 0.12f, 0f)
        }
        val iterator = particles.iterator()
        while (iterator.hasNext()) {
            val particle = iterator.next()
            particle.life -= dt
            if (particle.life <= 0f) {
                iterator.remove()
                continue
            }
            particle.vy += particle.gravity * dt
            particle.x += particle.vx * dt
            particle.y += particle.vy * dt
        }
        labels.removeAll { label ->
            label.life -= dt
            label.y -= dt * 0.9f
            label.life <= 0f
        }
    }

    private fun render(game: World, dt: Float) {
        val surface = holder.surface
        if (!surface.isValid) return
        val canvas: Canvas = (
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) holder.lockHardwareCanvas() else holder.lockCanvas()
            ) ?: return
        try {
            drawFrame(canvas, game, dt)
        } finally {
            holder.unlockCanvasAndPost(canvas)
        }
    }

    private fun drawFrame(canvas: Canvas, game: World, dt: Float) {
        val width = canvas.width
        val height = canvas.height
        val size = height / VIEW_ROWS
        val viewCols = width / size
        val p = game.player

        val targetX = (p.centerX - viewCols * 0.42f + p.facing * 1.2f)
            .coerceIn(0f, max(0f, game.level.width - viewCols))
        val targetY = (p.y - 6.5f).coerceIn(0f, max(0f, game.level.height - VIEW_ROWS))
        if (camX < 0f || abs(targetX - camX) > viewCols) {
            camX = targetX
            camY = targetY
        } else {
            val follow = min(1f, dt * 6f)
            camX += (targetX - camX) * follow
            camY += (targetY - camY) * follow
        }

        val sensors = motion
        val scroll = camX * size
        scenery.drawBackground(canvas, width, height, scroll, clock, sensors?.parallaxX ?: 0f, sensors?.parallaxY ?: 0f)
        painter.draw(canvas, game, camX, camY, size, width)
        drawHero(canvas, game, size)

        for (particle in particles) {
            fill.color = particle.color
            fill.alpha = (Color.alpha(particle.color) * min(1f, particle.life * 3f)).toInt()
            canvas.drawCircle((particle.x - camX) * size, (particle.y - camY) * size, particle.radius * size, fill)
        }
        scenery.drawWeather(canvas, width, height, scroll, clock)

        text.textSize = size * 0.46f
        for (label in labels) {
            val x = (label.x - camX) * size
            val y = (label.y - camY) * size
            val alpha = (min(1f, label.life * 2f) * 255).toInt()
            text.style = Paint.Style.STROKE
            text.strokeWidth = size * 0.1f
            text.color = Color.argb(alpha, 42, 30, 74)
            canvas.drawText(label.text, x, y, text)
            text.style = Paint.Style.FILL
            text.color = label.color
            text.alpha = alpha
            canvas.drawText(label.text, x, y, text)
        }
    }

    private fun drawHero(canvas: Canvas, game: World, size: Float) {
        val p = game.player
        val cx = (p.centerX - camX) * size
        val bottom = (p.bottom - camY) * size
        val blinkOff = p.invulnerable > 0f && (clock * 12f).toInt() % 2 == 0
        if (!blinkOff) {
            hero.draw(
                canvas, cx, bottom, size,
                HeroPose(
                    time = clock,
                    running = abs(p.vx) > 0.5f,
                    airborne = !p.onGround,
                    rising = p.vy < -3f,
                    facing = p.facing,
                    dashing = p.dashTime > 0f,
                ),
            )
        }
        if (game.shield) {
            val centerY = bottom - size * 0.55f
            val radius = size * (0.78f + sin(clock * 6f) * 0.04f)
            fill.color = Color.argb(55, 90, 220, 255)
            canvas.drawCircle(cx, centerY, radius, fill)
            fill.style = Paint.Style.STROKE
            fill.strokeWidth = size * 0.06f
            fill.color = Color.argb(200, 150, 240, 255)
            canvas.drawCircle(cx, centerY, radius, fill)
            fill.style = Paint.Style.FILL
        }
    }

    private companion object {
        const val VIEW_ROWS = 12f
        const val MAX_FRAME = 0.05f
        const val FRAME_MS = 15L
        val CONFETTI = intArrayOf(0xFFFF5D73.toInt(), 0xFFFFD93D.toInt(), 0xFF4DFFB4.toInt(), 0xFF4CC9F0.toInt())
    }
}
