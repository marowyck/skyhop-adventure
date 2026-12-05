package com.skyhop.adventure.game.engine

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

private const val EPS = 0.001f

/** Simulação completa de uma partida, sem nenhuma dependência do Android. */
class World(
    val level: Level,
    var modifiers: Modifiers = Modifiers(),
) : Cloneable {
    var player = Player()
        private set
    var coinTaken = BooleanArray(level.coins.size)
        private set
    var heartTaken = BooleanArray(level.hearts.size)
        private set
    var walkers: List<Walker> = level.walkers.map {
        Walker(it.col.toFloat(), it.row + 1 - Walker.HEIGHT, direction = -1)
    }
        private set
    var flyers: List<Flyer> = level.flyers.map { Flyer(it.col.toFloat(), it.row.toFloat()) }
        private set

    /** Por bloco: < 0 inteiro; entre 0 e o atraso, tremendo; depois disso, caído. */
    var crumble = FloatArray(level.crumblers.size) { -1f }
        private set

    var checkpoint = -1
        private set
    var time = 0f
        private set
    var timeLeft = level.timeLimit.toFloat()
        private set
    var lives = START_LIVES
        private set
    var livesLost = 0
        private set
    var score = 0
        private set
    var coinsCollected = 0
        private set
    var shield = false
        private set
    var status = Status.PLAYING
        private set

    private var deathsInSegment = 0
    private var shieldOffered = false

    var events = ArrayList<GameEvent>()
        private set

    init {
        placeAtSpawn()
    }

    fun grantShield() {
        shield = true
    }

    fun isCrumblerStanding(index: Int): Boolean = crumble[index] < Physics.CRUMBLE_DELAY

    fun step(input: Input, dt: Float = Physics.STEP) {
        if (status != Status.PLAYING) return
        val previousTime = time
        time += dt
        timeLeft -= dt
        if (timeLeft <= 0f) {
            events += GameEvent.TIME_UP
            timeLeft = level.timeLimit.toFloat()
            loseLife(respawn = true, ignoreShield = true)
            return
        }

        updateTimers(dt)
        carryOnMover(previousTime)
        updateIntent(input, dt)
        movePlayer(previousTime, dt)
        updateWalkers(dt)

        collectItems()
        touchEnemies()
        if (status != Status.PLAYING) return
        touchHazards()
        if (status != Status.PLAYING) return
        reachGoal()
    }

    private fun updateTimers(dt: Float) {
        val p = player
        p.dashTime = max(0f, p.dashTime - dt)
        p.dashCooldown = max(0f, p.dashCooldown - dt)
        p.superCooldown = max(0f, p.superCooldown - dt)
        p.invulnerable = max(0f, p.invulnerable - dt)
        p.coyote = max(0f, p.coyote - dt)
        p.jumpBuffer = max(0f, p.jumpBuffer - dt)

        for (i in crumble.indices) {
            if (crumble[i] >= 0f) {
                crumble[i] += dt
                if (crumble[i] >= Physics.CRUMBLE_DELAY + Physics.CRUMBLE_RESPAWN) crumble[i] = -1f
            }
        }
    }

    private fun carryOnMover(previousTime: Float) {
        val p = player
        val index = p.ridingMover
        if (index < 0) return
        val spec = level.movers[index]
        val dx = Movers.x(spec, time) - Movers.x(spec, previousTime)
        val dy = Movers.y(spec, time) - Movers.y(spec, previousTime)
        moveHorizontally(dx)
        p.y += dy
    }

    private fun updateIntent(input: Input, dt: Float) {
        val p = player
        val axis = input.axis.coerceIn(-1f, 1f)
        if (axis > 0.15f) p.facing = 1 else if (axis < -0.15f) p.facing = -1

        if (input.jump && !p.jumpWasHeld) p.jumpBuffer = Physics.JUMP_BUFFER
        p.jumpWasHeld = input.jump
        if (p.onGround) {
            p.coyote = Physics.COYOTE_TIME
            p.airDash = true
            p.airBoost = true
        }

        if (input.dash && p.dashCooldown <= 0f && p.airDash) {
            p.dashTime = Physics.DASH_TIME
            p.dashCooldown = Physics.DASH_COOLDOWN
            if (!p.onGround) p.airDash = false
            events += GameEvent.DASH
        }

        if (p.dashTime > 0f) {
            p.vx = p.facing * Physics.DASH_SPEED
            p.vy = 0f
        } else {
            val target = axis * Physics.RUN_SPEED
            val accel = when {
                !p.onGround -> Physics.AIR_ACCEL
                modifiers.slippery -> Physics.SLIPPERY_ACCEL
                else -> Physics.GROUND_ACCEL
            }
            p.vx = approach(p.vx, target, accel * dt)
        }

        val grounded = p.onGround || p.coyote > 0f
        if (input.superJump && p.superCooldown <= 0f && (grounded || p.airBoost)) {
            if (!grounded) p.airBoost = false
            launch(Physics.SUPER_JUMP_SPEED, cuttable = false)
            p.superCooldown = Physics.SUPER_COOLDOWN
            events += GameEvent.SUPER_JUMP
        } else if (p.jumpBuffer > 0f && p.coyote > 0f) {
            launch(Physics.JUMP_SPEED, cuttable = true)
            events += GameEvent.JUMP
        }

        if (p.dashTime <= 0f) {
            // Soltar o botão cedo encurta o pulo.
            val cut = p.jumpCuttable && !input.jump && p.vy < 0f
            val gravity = if (cut) Physics.GRAVITY * Physics.JUMP_CUT else Physics.GRAVITY
            p.vy = min(Physics.MAX_FALL, p.vy + gravity * dt)
        }
    }

    private fun launch(speed: Float, cuttable: Boolean) {
        val p = player
        p.vy = -speed
        p.jumpCuttable = cuttable
        p.jumpBuffer = 0f
        p.coyote = 0f
        p.dashTime = 0f
        p.onGround = false
        p.ridingMover = -1
    }

    private fun movePlayer(previousTime: Float, dt: Float) {
        val p = player
        val wind = if (p.onGround) 0f else modifiers.wind
        moveHorizontally((p.vx + wind) * dt)

        val wasOnGround = p.onGround
        val previousBottom = p.bottom
        val fallSpeed = p.vy
        p.y += p.vy * dt
        p.onGround = false
        p.ridingMover = -1

        val firstCol = floor(p.x + EPS).toInt()
        val lastCol = floor(p.right - EPS).toInt()

        if (p.vy < 0f) {
            val row = floor(p.y).toInt()
            if ((firstCol..lastCol).any { level.isSolid(it, row) }) {
                p.y = row + 1f
                p.vy = 0f
            }
            return
        }

        val row = floor(p.bottom - EPS).toInt()
        var surface = Float.MAX_VALUE
        var spring = false
        for (col in firstCol..lastCol) {
            val tile = level.tileAt(col, row)
            val solid = level.isSolid(col, row)
            val oneWay = tile == Tile.ONEWAY && previousBottom <= row + 0.05f
            if (solid || oneWay) {
                surface = min(surface, row.toFloat())
                if (tile == Tile.SPRING) spring = true
            }
        }

        level.crumblers.forEachIndexed { i, cell ->
            if (!isCrumblerStanding(i)) return@forEachIndexed
            val overlapsX = p.right > cell.col + EPS && p.x < cell.col + 1 - EPS
            val top = cell.row.toFloat()
            if (overlapsX && previousBottom <= top + 0.05f && p.bottom >= top) {
                surface = min(surface, top)
                if (crumble[i] < 0f) crumble[i] = 0f
            }
        }

        var mover = -1
        level.movers.forEachIndexed { i, spec ->
            val left = Movers.x(spec, time)
            val top = Movers.y(spec, time)
            val oldTop = Movers.y(spec, previousTime)
            val overlapsX = p.right > left + EPS && p.x < left + Physics.MOVER_WIDTH - EPS
            if (overlapsX && previousBottom <= oldTop + 0.08f && p.bottom >= top - EPS && top < surface) {
                surface = top
                mover = i
                spring = false
            }
        }

        if (surface == Float.MAX_VALUE) return
        p.y = surface - Player.HEIGHT
        if (spring) {
            launch(Physics.SPRING_SPEED, cuttable = false)
            events += GameEvent.SPRING
            return
        }
        p.vy = 0f
        p.onGround = true
        p.ridingMover = mover
        if (!wasOnGround && fallSpeed > 6f) events += GameEvent.LAND
    }

    private fun moveHorizontally(dx: Float) {
        if (dx == 0f) return
        val p = player
        p.x += dx
        val firstRow = floor(p.y + EPS).toInt()
        val lastRow = floor(p.bottom - EPS).toInt()
        val col = if (dx > 0) floor(p.right - EPS).toInt() else floor(p.x).toInt()
        if ((firstRow..lastRow).any { level.isSolid(col, it) }) {
            p.x = if (dx > 0) col - Player.WIDTH else col + 1f
            if (sign(p.vx) == sign(dx)) p.vx = 0f
        }
    }

    private fun updateWalkers(dt: Float) {
        for (walker in walkers) {
            if (!walker.alive) continue
            val next = walker.x + walker.direction * level.enemySpeed * dt
            val front = if (walker.direction > 0) floor(next + Walker.WIDTH).toInt() else floor(next).toInt()
            val bodyRow = floor(walker.y + Walker.HEIGHT / 2).toInt()
            val floorRow = floor(walker.y + Walker.HEIGHT + 0.1f).toInt()
            val floorTile = level.tileAt(front, floorRow)
            val hasFloor = level.isSolid(front, floorRow) || floorTile == Tile.ONEWAY
            if (level.isSolid(front, bodyRow) || !hasFloor) {
                walker.direction = -walker.direction
            } else {
                walker.x = next
            }
        }
    }

    private fun collectItems() {
        val p = player
        level.coins.forEachIndexed { i, cell ->
            if (!coinTaken[i] && overlaps(cell.col + 0.2f, cell.row + 0.2f, 0.6f, 0.6f)) {
                coinTaken[i] = true
                coinsCollected++
                score += Scoring.COIN
                events += GameEvent.COIN
            }
        }
        level.hearts.forEachIndexed { i, cell ->
            if (!heartTaken[i] && lives < MAX_LIVES && overlaps(cell.col + 0.15f, cell.row + 0.15f, 0.7f, 0.7f)) {
                heartTaken[i] = true
                lives++
                events += GameEvent.HEART
            }
        }
        val next = checkpoint + 1
        if (next < level.checkpoints.size && p.centerX >= level.checkpoints[next].col + 0.5f) {
            checkpoint = next
            deathsInSegment = 0
            shieldOffered = false
            score += Scoring.CHECKPOINT
            events += GameEvent.CHECKPOINT
        }
    }

    private fun touchEnemies() {
        for (walker in walkers) {
            if (walker.alive && overlaps(walker.x, walker.y, Walker.WIDTH, Walker.HEIGHT)) {
                if (resolveEnemyHit(walker.y, walker.x + Walker.WIDTH / 2)) walker.alive = false
                if (status != Status.PLAYING) return
            }
        }
        for (flyer in flyers) {
            if (!flyer.alive) continue
            val x = flyer.x(time)
            val y = flyer.y(time)
            if (overlaps(x, y, Flyer.WIDTH, Flyer.HEIGHT)) {
                if (resolveEnemyHit(y, x + Flyer.WIDTH / 2)) flyer.alive = false
                if (status != Status.PLAYING) return
            }
        }
    }

    /** @return true quando o inimigo é derrotado (pisão ou dash). */
    private fun resolveEnemyHit(enemyTop: Float, enemyCenter: Float): Boolean {
        val p = player
        val stomped = p.vy > 0f && p.bottom - enemyTop < 0.45f
        if (stomped || p.dashTime > 0f) {
            if (stomped) {
                p.vy = -Physics.STOMP_BOUNCE
                p.jumpCuttable = false
                p.airDash = true
                p.airBoost = true
            }
            score += Scoring.STOMP
            events += GameEvent.STOMP
            return true
        }
        if (p.invulnerable > 0f) return false
        val away = if (p.centerX < enemyCenter) -1f else 1f
        loseLife(respawn = false)
        if (status == Status.PLAYING) {
            p.vx = away * 7f
            p.vy = -8f
            p.jumpCuttable = false
            p.onGround = false
            p.ridingMover = -1
        }
        return false
    }

    private fun touchHazards() {
        val p = player
        if (p.y > level.height + 1) {
            loseLife(respawn = true)
            return
        }
        // Espinhos valem mesmo durante a invencibilidade: senão daria para atravessá-los após renascer.
        val cols = floor(p.x).toInt()..floor(p.right - EPS).toInt()
        val rows = floor(p.y).toInt()..floor(p.bottom - EPS).toInt()
        for (row in rows) for (col in cols) {
            if (level.tileAt(col, row) == Tile.SPIKE && overlaps(col + 0.12f, row + 0.5f, 0.76f, 0.5f)) {
                loseLife(respawn = true)
                return
            }
        }
    }

    private fun reachGoal() {
        val p = player
        val cols = floor(p.x).toInt()..floor(p.right - EPS).toInt()
        // O mastro ocupa a coluna inteira acima do bloco F, para não passar por cima.
        val reached = cols.any { col ->
            (floor(p.y).toInt() until level.height).any { level.tileAt(col, it) == Tile.GOAL }
        }
        if (!reached) return
        status = Status.WON
        score += Scoring.finishBonus(ceil(timeLeft).toInt(), lives)
        events += GameEvent.WIN
    }

    private fun loseLife(respawn: Boolean, ignoreShield: Boolean = false) {
        if (shield && !ignoreShield) {
            shield = false
            events += GameEvent.SHIELD_BREAK
        } else {
            lives--
            livesLost++
            deathsInSegment++
            events += GameEvent.HURT
            if (lives <= 0) {
                status = Status.LOST
                events += GameEvent.GAME_OVER
                return
            }
            if (deathsInSegment >= DEATHS_FOR_HELP && !shieldOffered) {
                shieldOffered = true
                events += GameEvent.SHIELD_OFFER
            }
        }
        if (respawn) placeAtSpawn()
        player.invulnerable = Physics.INVULNERABLE_TIME
    }

    private fun placeAtSpawn() {
        val cell = if (checkpoint >= 0) level.checkpoints[checkpoint] else level.start
        val fresh = Player()
        fresh.x = cell.col + (1 - Player.WIDTH) / 2
        fresh.y = cell.row + 1 - Player.HEIGHT
        fresh.onGround = true
        player = fresh
        crumble.fill(-1f)
    }

    private fun overlaps(x: Float, y: Float, w: Float, h: Float): Boolean {
        val p = player
        return p.x < x + w && p.right > x && p.y < y + h && p.bottom > y
    }

    private fun approach(value: Float, target: Float, delta: Float): Float =
        if (value < target) min(target, value + delta) else max(target, value - delta)

    /** Cópia independente, usada pelo verificador de fases nos testes. */
    fun copy(): World = (super.clone() as World).also {
        it.player = player.copy()
        it.coinTaken = coinTaken.copyOf()
        it.heartTaken = heartTaken.copyOf()
        it.walkers = walkers.map(Walker::copy)
        it.flyers = flyers.map(Flyer::copy)
        it.crumble = crumble.copyOf()
        it.events = ArrayList(events)
    }

    companion object {
        const val START_LIVES = 3
        const val MAX_LIVES = 5
        /** Com três vidas, a ajuda precisa chegar antes da última. */
        const val DEATHS_FOR_HELP = 2
    }
}
