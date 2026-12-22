package com.cardock

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.cardock.databinding.ItemQueueBinding

class QueueAdapter(private val onPick: (Long) -> Unit) :
    RecyclerView.Adapter<QueueAdapter.Row>() {

    private val tracks = mutableListOf<MediaHub.Track>()
    private var activeId = -1L

    fun submit(items: List<MediaHub.Track>, active: Long) {
        tracks.clear()
        tracks.addAll(items)
        activeId = active
        notifyDataSetChanged()
    }

    fun positionOf(id: Long): Int = tracks.indexOfFirst { it.id == id }

    override fun getItemCount(): Int = tracks.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Row {
        val binding = ItemQueueBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return Row(binding)
    }

    override fun onBindViewHolder(holder: Row, position: Int) = holder.bind(tracks[position])

    inner class Row(private val binding: ItemQueueBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(track: MediaHub.Track) {
            binding.queueItemTitle.text = track.title
            binding.queueItemArtist.text = track.artist.orEmpty()
            binding.queueItemArtist.visibility =
                if (track.artist.isNullOrBlank()) View.GONE else View.VISIBLE

            val playing = track.id == activeId
            val colour = if (playing) R.color.accent else R.color.text_primary
            binding.queueItemTitle.setTextColor(
                ContextCompat.getColor(binding.root.context, colour)
            )

            binding.root.setOnClickListener { onPick(track.id) }
        }
    }
}
