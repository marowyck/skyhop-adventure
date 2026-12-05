package com.skyhop.adventure.data

import android.content.Context
import com.skyhop.adventure.game.engine.Level

object LevelRepository {
    const val COUNT = 3

    fun load(context: Context, id: Int): Level =
        context.assets.open("levels/fase$id.txt").bufferedReader().use { Level.parse(id, it.readText()) }
}
