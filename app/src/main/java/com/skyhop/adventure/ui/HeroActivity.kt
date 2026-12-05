package com.skyhop.adventure.ui

import android.content.ActivityNotFoundException
import android.content.res.ColorStateList
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.AppCompatButton
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.skyhop.adventure.R
import com.skyhop.adventure.databinding.ActivityHeroBinding
import com.skyhop.adventure.game.view.HeroSkin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Personalização do herói: nome, selfie pela câmera e trajes comprados com moedas. */
class HeroActivity : BaseActivity() {
    private lateinit var binding: ActivityHeroBinding

    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (!taken) return@registerForActivityResult
        // Decodificar e girar a foto é pesado: fica fora da thread da interface.
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching { avatarStore.saveFromCapture() }.getOrDefault(false)
            }
            if (!saved) toast(getString(R.string.camera_failed))
            render()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHeroBinding.inflate(layoutInflater)
        show(binding.root, binding.content, binding.sky)
        setupHeader(binding.header, R.string.my_hero)
        binding.header.extra.isVisible = true

        binding.name.setText(settings.playerName)
        binding.name.doAfterTextChanged { settings.playerName = it.toString() }
        binding.selfie.setOnClickListener { openCamera() }
        binding.remove.setOnClickListener {
            avatarStore.delete()
            render()
        }
        render()
    }

    private fun openCamera() {
        try {
            takePicture.launch(avatarStore.newCaptureUri())
        } catch (_: ActivityNotFoundException) {
            toast(getString(R.string.camera_missing))
        }
    }

    private fun render() {
        val avatar = avatarStore.load()
        binding.preview.show(HeroSkin.at(settings.heroColor), avatar)
        binding.remove.isVisible = avatar != null
        binding.header.extra.text = getString(R.string.coins_bank, settings.coinBank)
        renderOutfits()
        refreshSky()
    }

    private fun renderOutfits() {
        binding.outfits.removeAllViews()
        val unlocked = settings.unlockedColors
        val density = resources.displayMetrics.density
        HeroSkin.ALL.forEachIndexed { index, skin ->
            val button = AppCompatButton(this)
            button.setBackgroundResource(R.drawable.bg_chip)
            button.backgroundTintList = ColorStateList.valueOf(skin.body)
            button.setTextAppearance(R.style.Text_Heading)
            button.textSize = 14f
            button.isAllCaps = false
            button.setShadowLayer(3f, 0f, 3f, 0xAA000000.toInt())
            button.text = when {
                index == settings.heroColor -> "✔ ${skin.name}"
                index in unlocked -> skin.name
                else -> "🔒 ${skin.name} · ${skin.price}"
            }
            button.alpha = if (index in unlocked) 1f else 0.7f
            button.setOnClickListener { select(index, skin) }
            val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (48 * density).toInt())
            params.marginEnd = (8 * density).toInt()
            button.setPadding((14 * density).toInt(), 0, (14 * density).toInt(), 0)
            binding.outfits.addView(button, params)
        }
    }

    private fun select(index: Int, skin: HeroSkin) {
        if (index !in settings.unlockedColors) {
            val missing = skin.price - settings.coinBank
            if (missing > 0) {
                toast(getString(R.string.not_enough_coins, missing, skin.name))
                return
            }
            settings.coinBank -= skin.price
            settings.unlockedColors = settings.unlockedColors + index
            toast(getString(R.string.outfit_unlocked, skin.name))
        }
        settings.heroColor = index
        render()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
