package com.skyhop.adventure.ui

import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding
import com.skyhop.adventure.R
import com.skyhop.adventure.data.Settings
import com.skyhop.adventure.databinding.ViewHeaderBinding
import com.skyhop.adventure.device.AvatarStore
import com.skyhop.adventure.game.view.HeroSkin
import com.skyhop.adventure.game.view.SkyView

/** Tela cheia de jogo, respeitando recortes de câmera, e o fundo animado compartilhado. */
abstract class BaseActivity : AppCompatActivity() {
    protected val settings by lazy { Settings(this) }
    protected val avatarStore by lazy { AvatarStore(this) }

    private var sky: SkyView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
    }

    /** O fundo ocupa a tela toda; só o [content] recua das barras e do recorte. */
    protected fun show(root: View, content: View, sky: SkyView? = null) {
        setContentView(root)
        this.sky = sky
        val left = content.paddingLeft
        val top = content.paddingTop
        val right = content.paddingRight
        val bottom = content.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(content) { view, insets ->
            val safe = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime(),
            )
            view.updatePadding(left + safe.left, top + safe.top, right + safe.right, bottom + safe.bottom)
            insets
        }
        hideSystemBars()
    }

    protected fun setupHeader(header: ViewHeaderBinding, title: Int) {
        header.title.setText(title)
        header.back.setOnClickListener { finish() }
    }

    protected fun refreshSky() {
        sky?.update(settings.atmosphere, HeroSkin.at(settings.heroColor), avatarStore.load())
    }

    override fun onResume() {
        super.onResume()
        refreshSky()
        sky?.resume()
    }

    override fun onPause() {
        sky?.pause()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        window.setBackgroundDrawableResource(R.color.night)
    }

    protected fun starsText(stars: Int) = "★".repeat(stars) + "☆".repeat(3 - stars)
}
