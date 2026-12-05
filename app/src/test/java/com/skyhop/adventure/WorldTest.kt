package com.skyhop.adventure

import com.skyhop.adventure.game.engine.GameEvent
import com.skyhop.adventure.game.engine.Input
import com.skyhop.adventure.game.engine.Modifiers
import com.skyhop.adventure.game.engine.Physics
import com.skyhop.adventure.game.engine.Player
import com.skyhop.adventure.game.engine.Scoring
import com.skyhop.adventure.game.engine.Status
import com.skyhop.adventure.game.engine.World
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldTest {
    private val flat = arrayOf(
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        "....................",
        ".P................F.",
        "####################",
    )

    private fun peakHeight(world: World, input: Input): Float {
        val ground = world.player.y
        var top = ground
        world.step(input)
        repeat(150) {
            world.step(input.copy(superJump = false))
            top = minOf(top, world.player.y)
        }
        return ground - top
    }

    @Test
    fun heroRestsOnTheGround() {
        val world = World(miniLevel(*flat))
        world.run(1f)
        assertTrue(world.player.onGround)
        assertEquals(7f - Player.HEIGHT, world.player.y, 0.01f)
    }

    @Test
    fun holdingJumpGoesHigherThanTapping() {
        val held = peakHeight(World(miniLevel(*flat)), Input(jump = true))
        val tapped = World(miniLevel(*flat)).let { world ->
            val ground = world.player.y
            var top = ground
            world.step(Input(jump = true))
            repeat(150) {
                world.step(Input())
                top = minOf(top, world.player.y)
            }
            ground - top
        }
        assertTrue("segurado=$held toque=$tapped", held > tapped + 0.8f)
        assertTrue(held in 2.3f..3.0f)
    }

    @Test
    fun superJumpBeatsNormalJump() {
        val normal = peakHeight(World(miniLevel(*flat)), Input(jump = true))
        val shouted = peakHeight(World(miniLevel(*flat)), Input(superJump = true))
        assertTrue("normal=$normal super=$shouted", shouted > normal + 1.5f)
    }

    @Test
    fun slipperyFloorTakesLongerToStop() {
        fun slide(modifiers: Modifiers): Float {
            val world = World(miniLevel(*flat), modifiers)
            world.run(0.8f, Input(axis = 1f))
            val start = world.player.x
            world.run(0.8f)
            return world.player.x - start
        }
        assertTrue(slide(Modifiers(slippery = true)) > slide(Modifiers()) * 2)
    }

    @Test
    fun walkingOverCoinScores() {
        val world = World(miniLevel("........", ".P.o....", "########"))
        world.run(1f, Input(axis = 1f))
        assertEquals(1, world.coinsCollected)
        assertEquals(Scoring.COIN, world.score)
    }

    @Test
    fun spikesCostALifeAndReturnToCheckpoint() {
        val world = World(miniLevel("............", ".PC..^......", "############"))
        world.run(0.9f, Input(axis = 1f))
        assertEquals(2, world.lives)
        assertTrue(world.player.x < 4f)
    }

    @Test
    fun shieldIsOfferedAfterTwoDeathsAndAbsorbsAHit() {
        val world = World(miniLevel("............", ".P..^...H...", "############"))
        while (world.livesLost == 0) world.step(Input(axis = 1f))
        assertFalse(GameEvent.SHIELD_OFFER in world.events)
        while (world.livesLost == 1) world.step(Input(axis = 1f))
        assertTrue(GameEvent.SHIELD_OFFER in world.events)
        world.grantShield()
        val lives = world.lives
        world.events.clear()
        while (GameEvent.SHIELD_BREAK !in world.events) world.step(Input(axis = 1f))
        assertEquals(lives, world.lives)
    }

    @Test
    fun losingEveryLifeEndsTheGame() {
        val world = World(miniLevel("............", ".P..^.......", "############"))
        repeat(2600) { world.step(Input(axis = 1f)) }
        assertEquals(Status.LOST, world.status)
        assertEquals(1, world.events.count { it == GameEvent.SHIELD_OFFER })
        assertTrue(GameEvent.GAME_OVER in world.events)
    }

    @Test
    fun stompingDefeatsTheWalker() {
        val world = World(miniLevel(".....", ".P...", ".....", ".....", ".E...", "#####"))
        world.run(1f)
        assertFalse(world.walkers.single().alive)
        assertEquals(3, world.lives)
    }

    @Test
    fun reachingTheFlagWinsWithBonus() {
        val world = World(miniLevel("........", ".P...F..", "########"))
        world.run(2f, Input(axis = 1f))
        assertEquals(Status.WON, world.status)
        assertTrue(world.score >= Scoring.finishBonus(55, 3))
    }

    @Test
    fun runningOutOfTimeCostsALife() {
        val world = World(miniLevel("....", ".P..", "####"))
        world.run(60.5f)
        assertEquals(2, world.lives)
        assertTrue(world.timeLeft > 58f)
    }

    @Test
    fun movingPlatformCarriesTheHero() {
        val world = World(miniLevel("..........", ".P........", ".M........", ".........."))
        world.run(1f)
        assertTrue(world.player.onGround)
        assertTrue("x=${world.player.x}", world.player.x > 2.5f)
        assertEquals(3, world.lives)
    }

    @Test
    fun copyIsIndependent() {
        val world = World(miniLevel(*flat))
        val clone = world.copy()
        clone.run(1f, Input(axis = 1f))
        assertTrue(clone.player.x > world.player.x + 3f)
        assertEquals(0f, world.time, Physics.STEP)
    }

    @Test
    fun starsRewardCoinsAndCare() {
        assertEquals(1, Scoring.stars(coins = 2, totalCoins = 10, livesLost = 0))
        assertEquals(2, Scoring.stars(coins = 6, totalCoins = 10, livesLost = 0))
        assertEquals(3, Scoring.stars(coins = 9, totalCoins = 10, livesLost = 1))
        assertEquals(2, Scoring.stars(coins = 9, totalCoins = 10, livesLost = 2))
    }
}
