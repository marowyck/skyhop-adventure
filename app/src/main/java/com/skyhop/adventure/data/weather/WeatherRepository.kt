package com.skyhop.adventure.data.weather

import com.google.gson.annotations.SerializedName
import com.skyhop.adventure.game.Atmosphere
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.Locale

data class ForecastResponse(@SerializedName("current") val current: CurrentWeather?)

data class CurrentWeather(
    @SerializedName("temperature_2m") val temperature: Float,
    @SerializedName("weather_code") val weatherCode: Int,
    @SerializedName("wind_speed_10m") val windSpeed: Float,
    @SerializedName("is_day") val isDay: Int,
)

interface OpenMeteoApi {
    @GET("v1/forecast")
    suspend fun forecast(
        @Query("latitude") latitude: String,
        @Query("longitude") longitude: String,
        @Query("current") current: String = "temperature_2m,weather_code,wind_speed_10m,is_day",
    ): ForecastResponse
}

/** Clima atual pela Open-Meteo, serviço aberto que não exige chave. */
object WeatherRepository {
    private val api: OpenMeteoApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.open-meteo.com/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(OpenMeteoApi::class.java)
    }

    suspend fun current(latitude: Double, longitude: Double): Atmosphere {
        val response = api.forecast(rounded(latitude), rounded(longitude))
        val now = requireNotNull(response.current) { "Resposta sem clima atual" }
        return Atmosphere.fromWeatherCode(now.weatherCode, now.isDay == 1, now.temperature, now.windSpeed)
    }

    /** Duas casas (cerca de 1 km) bastam para o clima e não expõem a posição exata. */
    private fun rounded(value: Double) = String.format(Locale.US, "%.2f", value)
}
