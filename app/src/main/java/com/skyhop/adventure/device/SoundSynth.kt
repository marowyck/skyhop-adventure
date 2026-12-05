package com.skyhop.adventure.device

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sign
import kotlin.math.sin

/** Trecho sonoro que desliza de [from] até [to] Hz. */
data class Note(val from: Float, val to: Float, val seconds: Float, val square: Boolean = false)

enum class Sfx(val notes: List<Note>) {
    JUMP(listOf(Note(320f, 620f, 0.12f, square = true))),
    SUPER(listOf(Note(300f, 1200f, 0.25f, square = true))),
    DASH(listOf(Note(900f, 250f, 0.12f))),
    COIN(listOf(Note(988f, 988f, 0.05f), Note(1319f, 1319f, 0.13f))),
    CHECKPOINT(listOf(Note(523f, 523f, 0.08f), Note(784f, 784f, 0.16f))),
    STOMP(listOf(Note(260f, 90f, 0.12f, square = true))),
    HURT(listOf(Note(420f, 120f, 0.28f, square = true))),
    WIN(listOf(Note(523f, 523f, 0.1f), Note(659f, 659f, 0.1f), Note(784f, 784f, 0.1f), Note(1047f, 1047f, 0.3f))),
    LOSE(listOf(Note(392f, 392f, 0.18f), Note(311f, 311f, 0.18f), Note(262f, 196f, 0.4f))),
}

/** Gera os efeitos em tempo de execução, sem depender de arquivos de áudio de terceiros. */
object SoundSynth {
    private const val RATE = 22_050

    fun wav(notes: List<Note>): ByteArray {
        val samples = ArrayList<Short>()
        for (note in notes) {
            val count = (note.seconds * RATE).toInt()
            var phase = 0.0
            for (i in 0 until count) {
                val t = i.toFloat() / count
                phase += 2 * PI * (note.from + (note.to - note.from) * t) / RATE
                var value = sin(phase)
                if (note.square) value = sign(value) * 0.45
                val envelope = minOf(1f, i / 80f) * (1f - t)
                samples += (value * envelope * Short.MAX_VALUE * 0.6).toInt().toShort()
            }
        }
        val dataSize = samples.size * 2
        val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray()).putInt(36 + dataSize).put("WAVE".toByteArray())
        buffer.put("fmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
        buffer.put("data".toByteArray()).putInt(dataSize)
        samples.forEach { buffer.putShort(it) }
        return buffer.array()
    }
}
