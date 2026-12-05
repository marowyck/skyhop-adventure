package com.skyhop.adventure.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.skyhop.adventure.R
import com.skyhop.adventure.data.weather.WeatherRepository
import com.skyhop.adventure.databinding.ActivityMainBinding
import com.skyhop.adventure.device.LocationProvider
import com.skyhop.adventure.game.WeatherChoice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Menu principal: localiza o jogador, busca o clima e o aplica ao mundo. */
class MainActivity : BaseActivity() {
    private lateinit var binding: ActivityMainBinding
    private val location by lazy { LocationProvider(this) }
    private var weatherJob: Job? = null
    private var lastRefresh = 0L

    private val askLocation =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            refreshWeather()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        show(binding.root, binding.content, binding.sky)

        binding.play.setOnClickListener { open(LevelsActivity::class.java) }
        binding.hero.setOnClickListener { open(HeroActivity::class.java) }
        binding.ranking.setOnClickListener { open(RankingActivity::class.java) }
        binding.settings.setOnClickListener { open(SettingsActivity::class.java) }
        binding.refresh.setOnClickListener {
            if (location.hasPermission()) refreshWeather() else askLocation.launch(LocationProvider.PERMISSIONS)
        }

        if (savedInstanceState == null && !location.hasPermission()) {
            askLocation.launch(LocationProvider.PERMISSIONS)
        }
    }

    override fun onResume() {
        super.onResume()
        binding.coins.text = getString(R.string.coins_bank, settings.coinBank)
        showWeather(null)
        if (System.currentTimeMillis() - lastRefresh > REFRESH_INTERVAL_MS) refreshWeather()
    }

    private fun open(screen: Class<*>) = startActivity(Intent(this, screen))

    private fun refreshWeather() {
        weatherJob?.cancel()
        if (!location.hasPermission()) {
            showWeather(R.string.status_no_permission)
            return
        }
        binding.weatherStatus.setText(R.string.weather_loading)
        binding.refresh.isEnabled = false
        weatherJob = lifecycleScope.launch {
            try {
                val position = location.current()
                if (position == null) {
                    showWeather(R.string.status_no_location)
                    return@launch
                }
                settings.city = location.cityName(position) ?: location.coordinates(position)
                try {
                    settings.lastWeather = WeatherRepository.current(position.latitude, position.longitude)
                    lastRefresh = System.currentTimeMillis()
                    showWeather(R.string.status_live)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    showWeather(R.string.status_no_network)
                }
            } finally {
                binding.refresh.isEnabled = true
            }
        }
    }

    private fun showWeather(status: Int?) {
        val atmosphere = settings.atmosphere
        binding.city.text = settings.city ?: getString(R.string.location_unknown)
        binding.weatherSummary.text = atmosphere.summary
        binding.weatherEffect.text = atmosphere.effect
        val simulated = settings.weatherChoice != WeatherChoice.AUTO
        when {
            simulated -> binding.weatherStatus.setText(R.string.status_simulated)
            status != null -> binding.weatherStatus.setText(status)
            settings.lastWeather != null -> binding.weatherStatus.setText(R.string.status_live)
            else -> binding.weatherStatus.text = ""
        }
        binding.refresh.setText(if (location.hasPermission()) R.string.weather_refresh else R.string.weather_allow)
        refreshSky()
    }

    private companion object {
        const val REFRESH_INTERVAL_MS = 10 * 60 * 1000L
    }
}
