package com.skyhop.adventure.device

import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Reconhece um grito ou sopro a partir do volume do microfone.
 * Dispara uma vez e só rearma depois que o som baixa.
 */
class ShoutDetector(sensitivity: Int) {
    /** Sensibilidade maior exige menos volume. */
    val threshold: Float = 0.9f - sensitivity.coerceIn(0, 100) / 100f * 0.5f

    private var loudFrames = 0
    private var armed = true

    fun process(level: Float): Boolean {
        if (level >= threshold) {
            loudFrames++
            if (armed && loudFrames >= FRAMES_TO_TRIGGER) {
                armed = false
                return true
            }
        } else {
            loudFrames = 0
            if (level < threshold * REARM_RATIO) armed = true
        }
        return false
    }

    companion object {
        private const val FRAMES_TO_TRIGGER = 2
        private const val REARM_RATIO = 0.75f
        private const val FLOOR_DB = -50f

        /** Volume de 0 a 1 (RMS em decibéis relativos ao máximo de 16 bits). */
        fun level(samples: ShortArray, count: Int): Float {
            if (count <= 0) return 0f
            var sum = 0.0
            for (i in 0 until count) sum += samples[i].toDouble() * samples[i]
            val rms = sqrt(sum / count) / Short.MAX_VALUE
            if (rms <= 0.0) return 0f
            val db = 20 * log10(rms).toFloat()
            return ((db - FLOOR_DB) / -FLOOR_DB).coerceIn(0f, 1f)
        }
    }
}
