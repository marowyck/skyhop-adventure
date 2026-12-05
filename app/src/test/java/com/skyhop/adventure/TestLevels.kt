package com.skyhop.adventure

import com.skyhop.adventure.game.engine.Input
import com.skyhop.adventure.game.engine.Level
import com.skyhop.adventure.game.engine.Physics
import com.skyhop.adventure.game.engine.World
import java.io.File

/** Fases reais do jogo, lidas dos assets. */
fun realLevel(id: Int): Level =
    Level.parse(id, File("src/main/assets/levels/fase$id.txt").readText())

/** Fase mínima para testes: cabeçalho padrão mais o desenho informado. */
fun miniLevel(vararg rows: String): Level =
    Level.parse(99, "nome=Teste\ntempo=60\n---\n" + rows.joinToString("\n"))

fun World.run(seconds: Float, input: Input = Input()) {
    repeat((seconds / Physics.STEP).toInt()) { step(input) }
}
