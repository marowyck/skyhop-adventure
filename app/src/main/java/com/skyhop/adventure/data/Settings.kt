package com.skyhop.adventure.data

import android.content.Context
import androidx.core.content.edit
import com.skyhop.adventure.game.Atmosphere
import com.skyhop.adventure.game.Sky
import com.skyhop.adventure.game.WeatherChoice

/** Ajustes e dados simples do jogador, em SharedPreferences. */
class Settings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("skyhop", Context.MODE_PRIVATE)

    var playerName: String
        get() = prefs.getString("name", null) ?: "Herói"
        set(value) = prefs.edit { putString("name", value.trim().ifEmpty { "Herói" }) }

    var tiltControl: Boolean
        get() = prefs.getBoolean("tilt", false)
        set(value) = prefs.edit { putBoolean("tilt", value) }

    var gyroDash: Boolean
        get() = prefs.getBoolean("gyroDash", true)
        set(value) = prefs.edit { putBoolean("gyroDash", value) }

    var micEnabled: Boolean
        get() = prefs.getBoolean("mic", true)
        set(value) = prefs.edit { putBoolean("mic", value) }

    var micSensitivity: Int
        get() = prefs.getInt("micSensitivity", 50)
        set(value) = prefs.edit { putInt("micSensitivity", value) }

    var sound: Boolean
        get() = prefs.getBoolean("sound", true)
        set(value) = prefs.edit { putBoolean("sound", value) }

    var vibration: Boolean
        get() = prefs.getBoolean("vibration", true)
        set(value) = prefs.edit { putBoolean("vibration", value) }

    var weatherChoice: WeatherChoice
        get() = WeatherChoice.entries.getOrElse(prefs.getInt("weatherChoice", 0)) { WeatherChoice.AUTO }
        set(value) = prefs.edit { putInt("weatherChoice", value.ordinal) }

    var coinBank: Int
        get() = prefs.getInt("coins", 0)
        set(value) = prefs.edit { putInt("coins", value) }

    var heroColor: Int
        get() = prefs.getInt("heroColor", 0)
        set(value) = prefs.edit { putInt("heroColor", value) }

    var unlockedColors: Set<Int>
        get() = prefs.getStringSet("unlocked", null)?.map(String::toInt)?.toSet() ?: setOf(0)
        set(value) = prefs.edit { putStringSet("unlocked", value.map(Int::toString).toSet()) }

    var city: String?
        get() = prefs.getString("city", null)
        set(value) = prefs.edit { putString("city", value) }

    /** Último clima real recebido, usado quando não há rede. */
    var lastWeather: Atmosphere?
        get() {
            if (!prefs.contains("wSky")) return null
            return Atmosphere(
                sky = Sky.entries.getOrElse(prefs.getInt("wSky", 0)) { Sky.CLEAR },
                night = prefs.getBoolean("wNight", false),
                temperature = prefs.getFloat("wTemp", 24f),
                windKmh = prefs.getFloat("wWind", 0f),
            )
        }
        set(value) = prefs.edit {
            if (value == null) {
                remove("wSky")
            } else {
                putInt("wSky", value.sky.ordinal)
                putBoolean("wNight", value.night)
                putFloat("wTemp", value.temperature)
                putFloat("wWind", value.windKmh)
            }
        }

    /** O clima que o jogo deve usar agora: simulado, real ou o padrão. */
    val atmosphere: Atmosphere
        get() = weatherChoice.preset ?: lastWeather ?: Atmosphere()

    fun clearProgress() = prefs.edit {
        remove("coins")
        remove("heroColor")
        remove("unlocked")
    }
}
