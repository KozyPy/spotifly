package com.spotifly.app.data

import android.content.Context
import com.google.gson.Gson
import com.spotifly.app.model.Song

class FavoritesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    fun getAll(): List<Song> {
        val raw = prefs.getString(KEY_FAVORITES, null) ?: return emptyList()
        return try {
            val songs = gson.fromJson(raw, Array<Song>::class.java)
            songs?.filter { it.title.isNotBlank() } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun isFavorite(song: Song): Boolean {
        return getAll().any { it.key == song.key }
    }

    fun toggle(song: Song): Boolean {
        val songs = getAll().toMutableList()
        val existing = songs.indexOfFirst { it.key == song.key }
        val added: Boolean
        if (existing >= 0) {
            songs.removeAt(existing)
            added = false
        } else {
            songs.add(0, song)
            added = true
        }
        prefs.edit().putString(KEY_FAVORITES, gson.toJson(songs)).apply()
        return added
    }

    companion object {
        private const val PREFS_NAME = "spotifly_favorites"
        private const val KEY_FAVORITES = "songs"
    }
}
