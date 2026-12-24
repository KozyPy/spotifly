package com.spotifly.app

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.spotifly.app.model.Song
import com.spotifly.app.ui.EqualizerView
import com.spotifly.app.util.formatMs

class SongAdapter(
    private val onClick: (Song, Int) -> Unit,
    private val onLongClick: ((Song) -> Unit)? = null
) : ListAdapter<Song, SongAdapter.VH>(DIFF) {

    private var activeKey: String? = null
    private var isPlaying: Boolean = false

    fun submit(list: List<Song>) {
        submitList(list.toList())
    }

    fun getItems(): List<Song> = currentList

    fun setNowPlaying(key: String?, playing: Boolean) {
        if (activeKey == key && isPlaying == playing) return
        val oldKey = activeKey
        activeKey = key
        isPlaying = playing
        val list = currentList
        if (oldKey != null) {
            val oldPos = list.indexOfFirst { it.key == oldKey }
            if (oldPos >= 0) notifyItemChanged(oldPos)
        }
        if (key != null && key != oldKey) {
            val newPos = list.indexOfFirst { it.key == key }
            if (newPos >= 0) notifyItemChanged(newPos)
        }
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val art: ImageView = view.findViewById(R.id.songArt)
        val title: TextView = view.findViewById(R.id.songTitle)
        val artist: TextView = view.findViewById(R.id.songArtist)
        val duration: TextView = view.findViewById(R.id.songDuration)
        val source: TextView = view.findViewById(R.id.songSource)
        val playingIcon: EqualizerView = view.findViewById(R.id.songPlayingIcon)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_song, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val song = getItem(position)
        holder.title.text = song.title
        holder.artist.text = song.artist
        holder.duration.text = if (song.durationMs > 0) formatMs(song.durationMs) else "--:--"
        holder.source.text = listOf(song.source, song.quality)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
            .ifBlank { "Stream" }

        val isActive = song.key == activeKey
        holder.title.setTextColor(
            if (isActive) ContextCompat.getColor(holder.itemView.context, R.color.green)
            else Color.WHITE
        )
        if (isActive) {
            holder.playingIcon.visibility = View.VISIBLE
            holder.playingIcon.configure(bars = 4, color = ContextCompat.getColor(holder.itemView.context, R.color.green))
            holder.playingIcon.playing = isPlaying
        } else {
            holder.playingIcon.playing = false
            holder.playingIcon.visibility = View.GONE
        }

        if (song.artwork.isNotBlank()) {
            Glide.with(holder.art)
                .load(song.artwork)
                .placeholder(R.drawable.ic_music)
                .error(R.drawable.ic_music)
                .centerCrop()
                .into(holder.art)
        } else {
            Glide.with(holder.art).clear(holder.art)
            holder.art.setImageResource(R.drawable.ic_music)
        }

        holder.itemView.setOnClickListener {
            animatePress(it)
            val currentPosition = holder.bindingAdapterPosition
            if (currentPosition != RecyclerView.NO_POSITION) onClick(getItem(currentPosition), currentPosition)
        }
        holder.itemView.setOnLongClickListener {
            animatePress(it)
            val currentPosition = holder.bindingAdapterPosition
            if (currentPosition != RecyclerView.NO_POSITION) onLongClick?.invoke(getItem(currentPosition))
            onLongClick != null
        }
    }

    private fun animatePress(view: View) {
        view.animate().cancel()
        view.animate()
            .scaleX(0.97f)
            .scaleY(0.97f)
            .setDuration(70L)
            .withEndAction {
                view.animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
            }
            .start()
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Song>() {
            override fun areItemsTheSame(oldItem: Song, newItem: Song): Boolean = oldItem.key == newItem.key

            override fun areContentsTheSame(oldItem: Song, newItem: Song): Boolean = oldItem == newItem
        }
    }
}
