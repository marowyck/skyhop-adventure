package com.skyhop.adventure

import com.skyhop.adventure.game.engine.Input
import com.skyhop.adventure.game.engine.Level
import com.skyhop.adventure.game.engine.Modifiers
import com.skyhop.adventure.game.engine.Status
import com.skyhop.adventure.game.engine.Tile
import com.skyhop.adventure.game.engine.World
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.PriorityQueue
import kotlin.math.roundToInt

/**
 * Procura, com a própria física do jogo, uma sequência de comandos que chegue à bandeira
 * sem perder vida e usando só andar e pular. Garante que toda fase é completável,
 * inclusive com chuva e vento.
 */
class LevelSolvableTest {

    @Test fun levelOneIsBeatable() = assertBeatable(1, Modifiers())

    @Test fun levelTwoIsBeatable() = assertBeatable(2, Modifiers())

    @Test fun levelThreeIsBeatable() = assertBeatable(3, Modifiers())

    @Test
    fun levelsAreBeatableInTheRainWithTailwind() =
        (1..3).forEach { assertBeatable(it, Modifiers(slippery = true, wind = 0.8f)) }

    @Test
    fun difficultyGrows() {
        val levels = (1..3).map(::realLevel)
        assertTrue(levels.zipWithNext().all { (a, b) -> b.width > a.width })
        assertTrue(levels.zipWithNext().all { (a, b) -> b.enemySpeed > a.enemySpeed })
    }

    private fun assertBeatable(id: Int, modifiers: Modifiers) {
        val level = realLevel(id)
        val result = solve(level, modifiers)
        assertTrue("Fase $id $modifiers: parou em x=${result.second} de ${goalColumn(level)}", result.first)
    }

    private fun goalColumn(level: Level): Int =
        (0 until level.width).first { col -> (0 until level.height).any { level.tileAt(col, it) == Tile.GOAL } }

    private class Node(val world: World, val cost: Float)

    private fun solve(level: Level, modifiers: Modifiers): Pair<Boolean, Float> {
        val goal = goalColumn(level)
        val actions = listOf(
            Input(axis = 1f), Input(axis = 1f, jump = true),
            Input(), Input(jump = true),
            Input(axis = -1f), Input(axis = -1f, jump = true),
        )
        fun cost(world: World) = (goal - world.player.x) + world.time * 0.35f

        val queue = PriorityQueue<Node>(compareBy { it.cost })
        val visited = HashSet<List<Int>>()
        var furthest = 0f
        World(level, modifiers).let { queue += Node(it, cost(it)) }

        var expansions = 0
        while (queue.isNotEmpty() && expansions < MAX_EXPANSIONS) {
            val node = queue.poll()!!
            expansions++
            for (action in actions) {
                val next = node.world.copy()
                repeat(STEPS_PER_ACTION) { next.step(action) }
                next.events.clear()
                if (next.status == Status.WON && next.livesLost == 0) return true to next.player.x
                if (next.livesLost > 0) continue
                val p = next.player
                // Abaixo do nível do chão não há volta: é queda em buraco.
                if (p.bottom > level.height - 2f) continue
                furthest = maxOf(furthest, p.x)
                val key = listOf(
                    (p.x * 5).roundToInt(), (p.y * 5).roundToInt(),
                    (p.vx / 2).roundToInt(), (p.vy / 3).roundToInt(),
                    if (p.onGround) 1 else 0, if (p.jumpWasHeld) 1 else 0,
                    (next.time * 4).toInt() % 96,
                )
                if (visited.add(key)) queue += Node(next, cost(next))
            }
        }
        return false to furthest
    }

    private companion object {
        const val STEPS_PER_ACTION = 12
        const val MAX_EXPANSIONS = 250_000
    }
}
