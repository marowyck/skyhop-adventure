package com.skyhop.adventure.device

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import com.skyhop.adventure.data.Settings
import com.skyhop.adventure.game.engine.GameEvent
import java.io.File

/** Sons e vibração em resposta aos acontecimentos do jogo. */
class Feedback(context: Context, private val settings: Settings) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    @Suppress("DEPRECATION")
    private val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator

    private val sounds: Map<Sfx, Int> = Sfx.entries.associateWith { sfx ->
        val file = File(context.cacheDir, "sfx-${sfx.name.lowercase()}-v1.wav")
        if (!file.exists()) file.writeBytes(SoundSynth.wav(sfx.notes))
        pool.load(file.path, 1)
    }

    fun play(sfx: Sfx) {
        val id = sounds[sfx] ?: return
        if (settings.sound) pool.play(id, 0.7f, 0.7f, 1, 0, 1f)
    }

    fun vibrate(milliseconds: Long) {
        if (!settings.vibration || !vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(milliseconds, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(milliseconds)
        }
    }

    fun on(event: GameEvent) {
        when (event) {
            GameEvent.JUMP -> play(Sfx.JUMP)
            GameEvent.SUPER_JUMP, GameEvent.SPRING -> {
                play(Sfx.SUPER)
                vibrate(30)
            }
            GameEvent.DASH -> play(Sfx.DASH)
            GameEvent.COIN -> play(Sfx.COIN)
            GameEvent.HEART, GameEvent.CHECKPOINT -> play(Sfx.CHECKPOINT)
            GameEvent.STOMP -> {
                play(Sfx.STOMP)
                vibrate(40)
            }
            GameEvent.HURT, GameEvent.TIME_UP, GameEvent.SHIELD_BREAK -> {
                play(Sfx.HURT)
                vibrate(160)
            }
            GameEvent.WIN -> {
                play(Sfx.WIN)
                vibrate(250)
            }
            GameEvent.GAME_OVER -> {
                play(Sfx.LOSE)
                vibrate(400)
            }
            GameEvent.LAND, GameEvent.SHIELD_OFFER -> Unit
        }
    }

    fun release() = pool.release()
}
