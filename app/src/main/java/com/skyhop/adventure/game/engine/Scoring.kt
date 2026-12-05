package com.skyhop.adventure.game.engine

object Scoring {
    const val COIN = 100
    const val STOMP = 200
    const val CHECKPOINT = 150
    private const val PER_SECOND = 10
    private const val PER_LIFE = 500

    fun finishBonus(secondsLeft: Int, lives: Int): Int =
        secondsLeft.coerceAtLeast(0) * PER_SECOND + lives.coerceAtLeast(0) * PER_LIFE

    /** 1 estrela por concluir, 2 com metade das moedas, 3 com 80% e no máximo uma vida perdida. */
    fun stars(coins: Int, totalCoins: Int, livesLost: Int): Int {
        val ratio = if (totalCoins == 0) 1f else coins.toFloat() / totalCoins
        return when {
            ratio >= 0.8f && livesLost <= 1 -> 3
            ratio >= 0.5f -> 2
            else -> 1
        }
    }
}
