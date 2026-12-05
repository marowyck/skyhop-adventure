package com.skyhop.adventure.ui

import android.Manifest
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import com.skyhop.adventure.R
import com.skyhop.adventure.data.db.AppDatabase
import com.skyhop.adventure.databinding.ActivitySettingsBinding
import com.skyhop.adventure.device.MicMeter
import com.skyhop.adventure.device.MotionSensors
import com.skyhop.adventure.device.ShoutDetector
import com.skyhop.adventure.game.WeatherChoice
import kotlinx.coroutines.launch

/** Ajustes de controle, microfone (com teste ao vivo), som, vibração e clima. */
class SettingsActivity : BaseActivity() {
    private lateinit var binding: ActivitySettingsBinding
    private val mic by lazy { MicMeter(this) }
    private val showIdle = Runnable { binding.micStatus.setText(R.string.mic_test_idle) }

    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startMicTest() else binding.micStatus.setText(R.string.mic_denied)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        show(binding.root, binding.content, binding.sky)
        setupHeader(binding.header, R.string.settings)

        val sensors = MotionSensors(this)
        binding.tilt.isChecked = settings.tiltControl
        binding.tilt.isEnabled = sensors.hasTilt
        binding.tilt.setOnCheckedChangeListener { _, checked -> settings.tiltControl = checked }
        binding.gyroDash.isChecked = settings.gyroDash
        binding.gyroDash.isEnabled = sensors.hasGyroscope
        binding.gyroDash.setOnCheckedChangeListener { _, checked -> settings.gyroDash = checked }

        binding.sound.isChecked = settings.sound
        binding.sound.setOnCheckedChangeListener { _, checked -> settings.sound = checked }
        binding.vibration.isChecked = settings.vibration
        binding.vibration.setOnCheckedChangeListener { _, checked -> settings.vibration = checked }

        binding.mic.isChecked = settings.micEnabled
        binding.mic.setOnCheckedChangeListener { _, checked ->
            settings.micEnabled = checked
            if (checked && !mic.hasPermission()) askMic.launch(Manifest.permission.RECORD_AUDIO) else startMicTest()
        }
        binding.sensitivity.value = settings.micSensitivity.toFloat()
        binding.sensitivity.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                settings.micSensitivity = value.toInt()
                startMicTest()
            }
        }

        setupWeather()
        binding.reset.setOnClickListener { confirmReset() }
    }

    override fun onResume() {
        super.onResume()
        startMicTest()
    }

    override fun onPause() {
        mic.stop()
        binding.micStatus.removeCallbacks(showIdle)
        super.onPause()
    }

    private fun startMicTest() {
        mic.stop()
        binding.level.progress = 0
        binding.sensitivity.isEnabled = settings.micEnabled
        if (!settings.micEnabled) {
            binding.micStatus.setText(R.string.mic_test_off)
            return
        }
        if (!mic.hasPermission()) {
            binding.micStatus.setText(R.string.mic_denied)
            return
        }
        val detector = ShoutDetector(settings.micSensitivity)
        binding.micStatus.setText(R.string.mic_test_idle)
        mic.start { volume ->
            val shouted = detector.process(volume)
            binding.level.post {
                binding.level.progress = (volume * 100).toInt()
                if (shouted) {
                    binding.micStatus.setText(R.string.mic_test_hit)
                    binding.micStatus.removeCallbacks(showIdle)
                    binding.micStatus.postDelayed(showIdle, 1200)
                }
            }
        }
    }

    private fun setupWeather() {
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, WeatherChoice.entries.map { it.label })
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        binding.weather.adapter = adapter
        binding.weather.setSelection(settings.weatherChoice.ordinal)
        binding.weather.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                settings.weatherChoice = WeatherChoice.entries[position]
                refreshSky()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun confirmReset() {
        AlertDialog.Builder(this)
            .setMessage(R.string.reset_confirm)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.erase) { _, _ -> reset() }
            .show()
    }

    private fun reset() {
        lifecycleScope.launch {
            val dao = AppDatabase.get(this@SettingsActivity).dao()
            dao.clearScores()
            dao.clearProgress()
            settings.clearProgress()
            avatarStore.clearSnapshots()
            refreshSky()
            Toast.makeText(this@SettingsActivity, R.string.reset_done, Toast.LENGTH_SHORT).show()
        }
    }
}
