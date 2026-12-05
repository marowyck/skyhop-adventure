package com.skyhop.adventure.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlin.concurrent.thread

/** Mede o volume do microfone em tempo real. Nada é gravado em arquivo. */
class MicMeter(private val context: Context) {
    @Volatile
    private var running = false
    private var worker: Thread? = null

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    /** [onLevel] é chamado fora da thread principal, com valores de 0 a 1. */
    @SuppressLint("MissingPermission")
    fun start(onLevel: (Float) -> Unit): Boolean {
        if (running || !hasPermission()) return false
        val minSize = AudioRecord.getMinBufferSize(RATE, CHANNEL, ENCODING)
        if (minSize <= 0) return false
        val recorder = runCatching {
            AudioRecord(MediaRecorder.AudioSource.MIC, RATE, CHANNEL, ENCODING, minSize * 2)
        }.getOrNull() ?: return false
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return false
        }

        running = true
        worker = thread(name = "mic-meter") {
            val buffer = ShortArray(FRAME)
            try {
                recorder.startRecording()
                while (running) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read <= 0) break
                    onLevel(ShoutDetector.level(buffer, read))
                }
            } catch (_: IllegalStateException) {
                // Outro app pode estar usando o microfone; o jogo segue sem ele.
            } finally {
                runCatching { recorder.stop() }
                recorder.release()
                running = false
            }
        }
        return true
    }

    fun stop() {
        running = false
        worker?.join(500)
        worker = null
    }

    private companion object {
        const val RATE = 16_000
        const val FRAME = 640 // 40 ms
        const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
        const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
    }
}
