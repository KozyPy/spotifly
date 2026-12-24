package com.spotifly.app

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.spotifly.app.model.Song
import com.spotifly.app.util.formatMs

class SongAdapter(
    private val onClick: (Song, Int) -> Unit
) : RecyclerView.Adapter<SongAdapter.VH>() {
    private val items = mutableListOf<Song>()

    fun submit(list: List<Song>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    fun getItems(): List<Song> = items

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val art: ImageView = view.findViewById(R.id.songArt)
        val title: TextView = view.findViewById(R.id.songTitle)
        val artist: TextView = view.findViewById(R.id.songArtist)
        val duration: TextView = view.findViewById(R.id.songDuration)
        val source: TextView = view.findViewById(R.id.songSource)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_song, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val song = items[position]
        holder.title.text = song.title
        holder.artist.text = song.artist
        holder.duration.text = if (song.durationMs > 0) formatMs(song.durationMs) else "--:--"
        holder.source.text = listOf(song.source, song.quality)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
            .ifBlank { "Stream" }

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
            val currentPosition = holder.bindingAdapterPosition
            if (currentPosition != RecyclerView.NO_POSITION) onClick(items[currentPosition], currentPosition)
        }
    }

    override fun getItemCount(): Int = items.size
}
