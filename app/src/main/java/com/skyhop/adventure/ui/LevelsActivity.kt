package com.skyhop.adventure.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.skyhop.adventure.R
import com.skyhop.adventure.data.LevelRepository
import com.skyhop.adventure.data.db.AppDatabase
import com.skyhop.adventure.data.db.LevelProgress
import com.skyhop.adventure.databinding.ActivityLevelsBinding
import com.skyhop.adventure.databinding.ItemLevelBinding
import com.skyhop.adventure.game.engine.Level
import kotlinx.coroutines.launch

/** Escolha da fase, com estrelas, recorde e desbloqueio progressivo. */
class LevelsActivity : BaseActivity() {
    private lateinit var binding: ActivityLevelsBinding
    private val adapter = LevelAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLevelsBinding.inflate(layoutInflater)
        show(binding.root, binding.content, binding.sky)
        setupHeader(binding.header, R.string.choose_level)
        binding.list.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        binding.list.adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            val progress = AppDatabase.get(this@LevelsActivity).dao().allProgress().associateBy { it.levelId }
            adapter.submit((1..LevelRepository.COUNT).map { id ->
                Item(
                    level = LevelRepository.load(this@LevelsActivity, id),
                    progress = progress[id],
                    unlocked = id == 1 || progress.containsKey(id - 1),
                )
            })
        }
    }

    private data class Item(val level: Level, val progress: LevelProgress?, val unlocked: Boolean)

    private inner class LevelAdapter : RecyclerView.Adapter<LevelHolder>() {
        private var items = emptyList<Item>()

        @Suppress("NotifyDataSetChanged")
        fun submit(next: List<Item>) {
            items = next
            notifyDataSetChanged()
        }

        override fun getItemCount() = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            LevelHolder(ItemLevelBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: LevelHolder, position: Int) = holder.bind(items[position])
    }

    private inner class LevelHolder(private val item: ItemLevelBinding) : RecyclerView.ViewHolder(item.root) {
        fun bind(data: Item) {
            val level = data.level
            item.preview.show(level.theme, settings.atmosphere)
            item.number.text = getString(R.string.level_number, level.id)
            item.name.text = level.name
            item.difficulty.setText(
                when (level.id) {
                    1 -> R.string.difficulty_easy
                    2 -> R.string.difficulty_medium
                    else -> R.string.difficulty_hard
                },
            )
            item.stars.text = if (data.unlocked) starsText(data.progress?.stars ?: 0) else "🔒"
            item.best.text = when {
                !data.unlocked -> getString(R.string.level_locked)
                data.progress != null -> getString(R.string.level_best, data.progress.bestScore)
                else -> getString(R.string.level_new)
            }
            item.root.alpha = if (data.unlocked) 1f else 0.6f
            item.root.isEnabled = data.unlocked
            item.root.setOnClickListener {
                startActivity(Intent(this@LevelsActivity, GameActivity::class.java).putExtra(GameActivity.EXTRA_LEVEL, level.id))
            }
        }
    }
}
