package com.spotifly.app.data

import android.content.Context
import com.google.gson.Gson
import com.spotifly.app.model.Song

/** Locally persisted recently played list (most recent first). */
class RecentStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    fun getAll(): List<Song> {
        val raw = prefs.getString(KEY_RECENT, null) ?: return emptyList()
        return try {
            gson.fromJson(raw, Array<Song>::class.java)?.filter { it.title.isNotBlank() } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun add(song: Song) {
        if (song.title.isBlank()) return
        val songs = getAll().toMutableList()
        songs.removeAll { it.key == song.key }
        songs.add(0, song)
        while (songs.size > MAX_ITEMS) songs.removeAt(songs.lastIndex)
        prefs.edit().putString(KEY_RECENT, gson.toJson(songs)).apply()
    }

    fun clear() {
        prefs.edit().remove(KEY_RECENT).apply()
    }

    companion object {
        private const val PREFS_NAME = "spotifly_recent"
        private const val KEY_RECENT = "songs"
        private const val MAX_ITEMS = 60
    }
}
