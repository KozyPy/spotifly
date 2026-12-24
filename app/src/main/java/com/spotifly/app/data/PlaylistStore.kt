package com.spotifly.app.data

import android.content.Context
import com.google.gson.Gson
import com.spotifly.app.model.Song
import java.util.UUID

data class UserPlaylist(
    val id: String = "",
    val name: String = "",
    val songs: List<Song> = emptyList()
)

/** Local user playlists persisted in SharedPreferences. */
class PlaylistStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    private fun load(): MutableList<UserPlaylist> {
        val raw = prefs.getString(KEY_PLAYLISTS, null) ?: return mutableListOf()
        return try {
            gson.fromJson(raw, Array<UserPlaylist>::class.java)?.toMutableList() ?: mutableListOf()
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    private fun save(list: List<UserPlaylist>) {
        prefs.edit().putString(KEY_PLAYLISTS, gson.toJson(list)).apply()
    }

    fun getAll(): List<UserPlaylist> = load()

    fun get(id: String): UserPlaylist? = load().firstOrNull { it.id == id }

    fun create(name: String): UserPlaylist {
        val clean = name.trim()
        val playlist = UserPlaylist(
            id = "pl_" + UUID.randomUUID().toString().replace("-", "").take(10),
            name = clean.ifEmpty { "My Playlist" },
            songs = emptyList()
        )
        val list = load()
        list.add(playlist)
        save(list)
        return playlist
    }

    fun rename(id: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        val list = load()
        val index = list.indexOfFirst { it.id == id }
        if (index >= 0) {
            list[index] = list[index].copy(name = clean)
            save(list)
        }
    }

    fun delete(id: String) {
        val list = load()
        if (list.removeAll { it.id == id }) save(list)
    }

    /** Returns true if the song was added, false if it was already present. */
    fun addSong(playlistId: String, song: Song): Boolean {
        val list = load()
        val index = list.indexOfFirst { it.id == playlistId }
        if (index < 0) return false
        val playlist = list[index]
        if (playlist.songs.any { it.key == song.key }) return false
        list[index] = playlist.copy(songs = playlist.songs + song)
        save(list)
        return true
    }

    fun removeSong(playlistId: String, song: Song) {
        val list = load()
        val index = list.indexOfFirst { it.id == playlistId }
        if (index < 0) return
        val playlist = list[index]
        val updated = playlist.songs.filterNot { it.key == song.key }
        list[index] = playlist.copy(songs = updated)
        save(list)
    }

    companion object {
        private const val PREFS_NAME = "spotifly_playlists"
        private const val KEY_PLAYLISTS = "playlists"
    }
}
