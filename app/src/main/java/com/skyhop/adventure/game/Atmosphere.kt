package com.skyhop.adventure.game

import com.skyhop.adventure.game.engine.Modifiers
import kotlin.math.min
import kotlin.math.roundToInt

enum class Sky { CLEAR, CLOUDY, FOG, RAIN, SNOW, STORM }

/** Clima que "veste" o mundo do jogo e altera a física. */
data class Atmosphere(
    val sky: Sky = Sky.CLEAR,
    val night: Boolean = false,
    val temperature: Float = 24f,
    val windKmh: Float = 0f,
) {
    val hot get() = temperature >= 30f && sky == Sky.CLEAR && !night
    val slippery get() = sky == Sky.RAIN || sky == Sky.STORM || sky == Sky.SNOW
    val windPush get() = if (windKmh < 15f) 0f else min(windKmh / 50f, 1f) * MAX_WIND

    fun modifiers() = Modifiers(slippery = slippery, wind = windPush)

    val title: String
        get() = when {
            sky == Sky.STORM -> "Tempestade"
            sky == Sky.SNOW -> "Neve"
            sky == Sky.RAIN -> "Chuva"
            sky == Sky.FOG -> "Neblina"
            sky == Sky.CLOUDY -> if (night) "Noite nublada" else "Nublado"
            night -> "Noite limpa"
            hot -> "Calorão"
            else -> "Céu limpo"
        }

    val effect: String
        get() {
            val parts = mutableListOf<String>()
            if (slippery) parts += "piso escorregadio"
            if (windPush > 0f) parts += "vento empurra no ar"
            if (night) parts += "vaga-lumes e estrelas"
            if (hot) parts += "paisagem dourada"
            return if (parts.isEmpty()) "condições perfeitas para pular" else parts.joinToString(" · ")
        }

    val summary: String get() = "${temperature.roundToInt()}° · $title"

    companion object {
        const val MAX_WIND = 0.8f

        /** Converte o código WMO usado pela Open-Meteo. */
        fun fromWeatherCode(code: Int, isDay: Boolean, temperature: Float, windKmh: Float): Atmosphere {
            val sky = when (code) {
                0, 1 -> Sky.CLEAR
                2, 3 -> Sky.CLOUDY
                45, 48 -> Sky.FOG
                in 51..67, in 80..82 -> Sky.RAIN
                in 71..77, 85, 86 -> Sky.SNOW
                in 95..99 -> Sky.STORM
                else -> Sky.CLOUDY
            }
            return Atmosphere(sky, night = !isDay, temperature = temperature, windKmh = windKmh)
        }
    }
}

/** Opções do seletor "Simular clima", útil para demonstrar sem esperar chover. */
enum class WeatherChoice(val label: String, val preset: Atmosphere?) {
    AUTO("Automático (GPS + internet)", null),
    SUNNY("Sol", Atmosphere(Sky.CLEAR, temperature = 25f)),
    HOT("Calorão", Atmosphere(Sky.CLEAR, temperature = 36f)),
    NIGHT("Noite", Atmosphere(Sky.CLEAR, night = true, temperature = 18f)),
    RAIN("Chuva", Atmosphere(Sky.RAIN, temperature = 19f, windKmh = 18f)),
    STORM("Tempestade", Atmosphere(Sky.STORM, night = true, temperature = 17f, windKmh = 45f)),
    SNOW("Neve", Atmosphere(Sky.SNOW, temperature = -2f, windKmh = 10f)),
}
