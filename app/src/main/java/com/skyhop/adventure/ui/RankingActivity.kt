package com.skyhop.adventure.ui

import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatButton
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.skyhop.adventure.R
import com.skyhop.adventure.data.LevelRepository
import com.skyhop.adventure.data.db.AppDatabase
import com.skyhop.adventure.data.db.ScoreEntry
import com.skyhop.adventure.databinding.ActivityRankingBinding
import com.skyhop.adventure.databinding.ItemScoreBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Melhores partidas, com a foto, a cidade (GPS) e o clima de cada uma. */
class RankingActivity : BaseActivity() {
    private lateinit var binding: ActivityRankingBinding
    private val adapter = ScoreAdapter()
    private var filter = 0
    private var loading: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRankingBinding.inflate(layoutInflater)
        show(binding.root, binding.content, binding.sky)
        setupHeader(binding.header, R.string.ranking_title)
        binding.list.layoutManager = LinearLayoutManager(this)
        binding.list.adapter = adapter
        filter = savedInstanceState?.getInt(KEY_FILTER) ?: 0
        renderFilters()
        load()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_FILTER, filter)
    }

    private fun renderFilters() {
        binding.filters.removeAllViews()
        val density = resources.displayMetrics.density
        for (id in 0..LevelRepository.COUNT) {
            val button = AppCompatButton(this)
            button.setBackgroundResource(if (id == filter) R.drawable.btn_yellow else R.drawable.btn_purple)
            button.setTextAppearance(R.style.Text_Heading)
            button.textSize = 14f
            button.isAllCaps = false
            if (id == filter) button.setTextColor(getColor(R.color.ink))
            button.text = if (id == 0) getString(R.string.filter_all) else getString(R.string.filter_level, id)
            button.setPadding((16 * density).toInt(), 0, (16 * density).toInt(), (4 * density).toInt())
            button.setOnClickListener {
                filter = id
                renderFilters()
                load()
            }
            val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (44 * density).toInt())
            params.marginEnd = (8 * density).toInt()
            binding.filters.addView(button, params)
        }
    }

    private fun load() {
        loading?.cancel()
        loading = lifecycleScope.launch {
            val scores = AppDatabase.get(this@RankingActivity).dao().topScores(filter)
            adapter.submit(scores)
            binding.empty.isVisible = scores.isEmpty()
        }
    }

    private inner class ScoreAdapter : RecyclerView.Adapter<ScoreHolder>() {
        private var items = emptyList<ScoreEntry>()

        @Suppress("NotifyDataSetChanged")
        fun submit(next: List<ScoreEntry>) {
            items = next
            notifyDataSetChanged()
        }

        override fun getItemCount() = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            ScoreHolder(ItemScoreBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: ScoreHolder, position: Int) = holder.bind(position + 1, items[position])
    }

    private inner class ScoreHolder(private val item: ItemScoreBinding) : RecyclerView.ViewHolder(item.root) {
        fun bind(position: Int, entry: ScoreEntry) {
            item.position.text = when (position) {
                1 -> "🥇"
                2 -> "🥈"
                3 -> "🥉"
                else -> "${position}º"
            }
            val photo = entry.photoPath?.let(BitmapFactory::decodeFile)
            if (photo != null) item.photo.setImageBitmap(photo) else item.photo.setImageResource(R.drawable.ic_launcher)
            item.name.text = entry.playerName
            item.details.text = getString(
                R.string.score_details,
                entry.levelId,
                "📍 " + (entry.city ?: getString(R.string.location_unknown)),
                entry.weather,
                entry.seconds,
            )
            item.stars.text = starsText(entry.stars)
            item.score.text = entry.score.toString()
        }
    }

    private companion object {
        const val KEY_FILTER = "filter"
    }
}
