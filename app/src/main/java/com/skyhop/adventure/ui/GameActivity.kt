package com.skyhop.adventure.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import com.skyhop.adventure.R
import com.skyhop.adventure.data.LevelRepository
import com.skyhop.adventure.data.db.AppDatabase
import com.skyhop.adventure.data.db.LevelProgress
import com.skyhop.adventure.data.db.ScoreEntry
import com.skyhop.adventure.databinding.ActivityGameBinding
import com.skyhop.adventure.device.Feedback
import com.skyhop.adventure.device.MicMeter
import com.skyhop.adventure.device.MotionSensors
import com.skyhop.adventure.device.ShoutDetector
import com.skyhop.adventure.game.Atmosphere
import com.skyhop.adventure.game.engine.GameEvent
import com.skyhop.adventure.game.engine.Level
import com.skyhop.adventure.game.engine.Scoring
import com.skyhop.adventure.game.engine.World
import com.skyhop.adventure.game.view.GameView
import com.skyhop.adventure.game.view.HeroSkin
import com.skyhop.adventure.game.view.Hud
import kotlinx.coroutines.launch
import kotlin.math.max

/** A partida: liga o motor do jogo ao toque, aos sensores, ao microfone e aos avisos. */
class GameActivity : BaseActivity(), GameView.Listener {
    private lateinit var binding: ActivityGameBinding
    private lateinit var level: Level
    private lateinit var atmosphere: Atmosphere
    private val motion by lazy { MotionSensors(this) }
    private val mic by lazy { MicMeter(this) }
    private val feedback by lazy { Feedback(this, settings) }

    private var finished = false
    private var offeringHelp = false
    private val hideBanner = Runnable { binding.banner.isVisible = false }

    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        startMic()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityGameBinding.inflate(layoutInflater)
        show(binding.root, binding.content)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        level = LevelRepository.load(this, intent.getIntExtra(EXTRA_LEVEL, 1))
        atmosphere = settings.atmosphere
        binding.game.setup(
            World(level, atmosphere.modifiers()),
            atmosphere,
            HeroSkin.at(settings.heroColor),
            avatarStore.load(),
            this,
        )
        binding.game.motion = motion
        binding.game.tiltEnabled = settings.tiltControl && motion.hasTilt
        motion.onFlick = { if (settings.gyroDash) binding.game.controls.dash.set(true) }

        setupButtons()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    finished -> finish()
                    offeringHelp -> Unit
                    binding.overlay.isVisible -> resumeGame()
                    else -> pauseGame()
                }
            }
        })

        showIntro()
        if (settings.micEnabled && !mic.hasPermission() && savedInstanceState == null) {
            askMic.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    override fun onResume() {
        super.onResume()
        motion.start()
        startMic()
    }

    override fun onPause() {
        motion.stop()
        mic.stop()
        if (!finished && !offeringHelp) pauseGame()
        super.onPause()
    }

    override fun onDestroy() {
        binding.banner.removeCallbacks(hideBanner)
        feedback.release()
        super.onDestroy()
    }

    // ---- Controles ----

    @SuppressLint("ClickableViewAccessibility")
    private fun setupButtons() {
        val controls = binding.game.controls
        hold(binding.left) { controls.left = it }
        hold(binding.right) { controls.right = it }
        hold(binding.jump) { controls.pressJump(it) }
        hold(binding.dash) { if (it) controls.dash.set(true) }
        hold(binding.superJump) { if (it) controls.superJump.set(true) }
        binding.pause.setOnClickListener { pauseGame() }
        val tilting = binding.game.tiltEnabled
        binding.left.isVisible = !tilting
        binding.right.isVisible = !tilting
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun hold(button: View, onChange: (Boolean) -> Unit) {
        button.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    view.isPressed = true
                    onChange(true)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.isPressed = false
                    onChange(false)
                }
            }
            true
        }
    }

    /** Teclado físico: facilita jogar no emulador. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        val first = down && event.repeatCount == 0
        val controls = binding.game.controls
        if (binding.overlay.isVisible) return super.dispatchKeyEvent(event)
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> controls.left = down
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> controls.right = down
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W ->
                if (first) controls.pressJump(true) else if (!down) controls.pressJump(false)
            KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_SHIFT_LEFT -> if (first) controls.dash.set(true)
            KeyEvent.KEYCODE_C -> if (first) controls.superJump.set(true)
            else -> return super.dispatchKeyEvent(event)
        }
        return true
    }

    // ---- Microfone ----

    private fun startMic() {
        mic.stop()
        val listening = settings.micEnabled && run {
            val detector = ShoutDetector(settings.micSensitivity)
            mic.start { volume ->
                if (detector.process(volume)) binding.game.controls.superJump.set(true)
                binding.micLevel.progress = (volume * 100).toInt()
            }
        }
        binding.micPanel.isVisible = listening
        // Sem microfone, o Super Pulo continua disponível por botão.
        binding.superJump.isVisible = !listening
    }

    // ---- Eventos do jogo ----

    override fun onHud(hud: Hud) {
        binding.lives.text = "♥ ${hud.lives}" + if (hud.shield) "  🛡" else ""
        binding.coins.text = "● ${hud.coins}/${hud.totalCoins}"
        binding.score.text = hud.score.toString()
        binding.time.text = "⏱ ${hud.secondsLeft}"
    }

    override fun onEvent(event: GameEvent, hud: Hud) {
        if (isDestroyed) return
        feedback.on(event)
        when (event) {
            GameEvent.SHIELD_OFFER -> offerHelp()
            GameEvent.WIN -> win(hud)
            GameEvent.GAME_OVER -> lose(hud)
            else -> Unit
        }
    }

    private fun showIntro() {
        val tip = getString(
            when (level.id) {
                1 -> R.string.hint_level1
                2 -> R.string.hint_level2
                else -> R.string.hint_level3
            },
        )
        val weather = getString(R.string.hint_weather, atmosphere.title, atmosphere.effect)
        val tilt = if (binding.game.tiltEnabled) "\n" + getString(R.string.hint_tilt) else ""
        binding.banner.text = "${level.name}\n$tip\n$weather$tilt"
        binding.banner.isVisible = true
        binding.banner.postDelayed(hideBanner, BANNER_MS)
    }

    private fun pauseGame() {
        if (finished || offeringHelp) return
        binding.game.paused = true
        binding.game.controls.releaseAll()
        dialog(
            title = getString(R.string.paused),
            message = getString(R.string.paused_message),
            primary = getString(R.string.resume) to ::resumeGame,
            secondary = getString(R.string.restart) to ::restart,
            tertiary = getString(R.string.exit) to ::finish,
        )
    }

    private fun resumeGame() {
        offeringHelp = false
        binding.overlay.isVisible = false
        binding.game.paused = false
    }

    private fun offerHelp() {
        offeringHelp = true
        binding.game.paused = true
        dialog(
            title = getString(R.string.help_title),
            message = getString(R.string.help_message),
            primary = getString(R.string.help_accept) to {
                binding.game.grantShield()
                resumeGame()
            },
            secondary = getString(R.string.help_decline) to ::resumeGame,
        )
    }

    private fun win(hud: Hud) {
        finished = true
        settings.coinBank += hud.coins
        val stars = Scoring.stars(hud.coins, hud.totalCoins, hud.livesLost)
        save(hud, stars)
        val last = level.id >= LevelRepository.COUNT
        val message = getString(
            if (last) R.string.victory_all else R.string.victory_message,
            hud.score, hud.coins, hud.totalCoins, hud.elapsed,
        )
        val next = getString(R.string.next_level) to { play(level.id + 1) }
        val again = getString(R.string.play_again) to ::restart
        dialog(
            title = getString(R.string.victory),
            message = message,
            stars = starsText(stars),
            primary = if (last) again else next,
            secondary = if (last) null else again,
            tertiary = getString(R.string.exit) to ::finish,
        )
    }

    private fun lose(hud: Hud) {
        finished = true
        settings.coinBank += hud.coins
        dialog(
            title = getString(R.string.game_over),
            message = getString(R.string.game_over_message, hud.score, hud.coins),
            primary = getString(R.string.try_again) to ::restart,
            secondary = getString(R.string.exit) to ::finish,
        )
    }

    private fun save(hud: Hud, stars: Int) {
        val context = applicationContext
        val now = System.currentTimeMillis()
        val entry = ScoreEntry(
            playerName = settings.playerName,
            levelId = level.id,
            score = hud.score,
            coins = hud.coins,
            stars = stars,
            seconds = hud.elapsed,
            city = settings.city,
            weather = atmosphere.title,
            photoPath = avatarStore.snapshot(now),
            createdAt = now,
        )
        // Escopo do banco: a gravação não pode ser cancelada se o jogador sair da tela em seguida.
        AppDatabase.writes.launch {
            val dao = AppDatabase.get(context).dao()
            dao.insertScore(entry)
            val previous = dao.progressOf(entry.levelId)
            dao.saveProgress(
                LevelProgress(
                    levelId = entry.levelId,
                    bestScore = max(entry.score, previous?.bestScore ?: 0),
                    stars = max(stars, previous?.stars ?: 0),
                ),
            )
        }
    }

    private fun play(levelId: Int) {
        startActivity(Intent(this, GameActivity::class.java).putExtra(EXTRA_LEVEL, levelId))
        finish()
    }

    private fun restart() = play(level.id)

    private fun dialog(
        title: String,
        message: String,
        primary: Pair<String, () -> Unit>,
        secondary: Pair<String, () -> Unit>? = null,
        tertiary: Pair<String, () -> Unit>? = null,
        stars: String? = null,
    ) {
        binding.banner.isVisible = false
        binding.overlayTitle.text = title
        binding.overlayMessage.text = message
        binding.overlayStars.text = stars
        binding.overlayStars.isVisible = stars != null
        listOf(binding.primary to primary, binding.secondary to secondary, binding.tertiary to tertiary)
            .forEach { (button, action) ->
                button.isVisible = action != null
                button.text = action?.first
                button.setOnClickListener { action?.second?.invoke() }
            }
        binding.overlay.isVisible = true
        binding.dialog.scaleX = 0.8f
        binding.dialog.scaleY = 0.8f
        binding.dialog.animate().scaleX(1f).scaleY(1f).setDuration(220).start()
    }

    companion object {
        const val EXTRA_LEVEL = "level"
        private const val BANNER_MS = 4500L
    }
}
