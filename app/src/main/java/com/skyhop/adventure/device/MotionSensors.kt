package com.skyhop.adventure.device

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.view.Surface
import android.view.WindowManager
import kotlin.math.abs

/**
 * Lê o giroscópio (parallax e giro rápido para o dash) e a gravidade (controle por inclinação).
 * Todos os valores são convertidos para o ponto de vista da tela deitada.
 */
class MotionSensors(context: Context) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val windows = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private val gyroscope: Sensor? = manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val gravity: Sensor? = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
        ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    val hasGyroscope get() = gyroscope != null
    val hasTilt get() = gravity != null

    /** Inclinação lateral de -1 (esquerda) a 1 (direita). */
    @Volatile
    var tilt = 0f
        private set

    /** Deslocamento acumulado do giroscópio, usado para o efeito de profundidade. */
    @Volatile
    var parallaxX = 0f
        private set

    @Volatile
    var parallaxY = 0f
        private set

    var onFlick: (() -> Unit)? = null

    private var lastTimestamp = 0L
    private var lastFlick = 0L

    fun start() {
        lastTimestamp = 0L
        gyroscope?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        gravity?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() {
        manager.unregisterListener(this)
        tilt = 0f
    }

    @Suppress("DEPRECATION")
    private fun rotation(): Int = windows.defaultDisplay.rotation

    override fun onSensorChanged(event: SensorEvent) {
        // Converte dos eixos do aparelho (retrato) para os eixos da tela atual.
        val x = event.values[0]
        val y = event.values[1]
        val (screenX, screenY) = when (rotation()) {
            Surface.ROTATION_90 -> -y to x
            Surface.ROTATION_270 -> y to -x
            Surface.ROTATION_180 -> -x to -y
            else -> x to y
        }
        if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
            readGyroscope(screenX, screenY, event.timestamp)
        } else {
            readGravity(screenX)
        }
    }

    private fun readGyroscope(turnX: Float, turnY: Float, timestamp: Long) {
        if (lastTimestamp != 0L) {
            val dt = ((timestamp - lastTimestamp) / 1e9f).coerceIn(0f, 0.1f)
            // Integra a rotação e volta devagar ao centro.
            parallaxX = ((parallaxX + turnY * dt) * 0.98f).coerceIn(-1f, 1f)
            parallaxY = ((parallaxY + turnX * dt) * 0.98f).coerceIn(-1f, 1f)
        }
        lastTimestamp = timestamp

        val now = SystemClock.elapsedRealtime()
        if (abs(turnY) > FLICK_SPEED && now - lastFlick > FLICK_COOLDOWN_MS) {
            lastFlick = now
            onFlick?.invoke()
        }
    }

    /** `screenX` aponta para a direita da tela; inclinar para a direita o torna negativo. */
    private fun readGravity(screenX: Float) {
        val raw = -screenX / SensorManager.GRAVITY_EARTH
        val magnitude = ((abs(raw) - DEAD_ZONE) / (FULL_TILT - DEAD_ZONE)).coerceIn(0f, 1f)
        tilt = if (raw < 0) -magnitude else magnitude
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object {
        const val FLICK_SPEED = 3.5f
        const val FLICK_COOLDOWN_MS = 700L
        const val DEAD_ZONE = 0.07f
        const val FULL_TILT = 0.35f
    }
}
