package com.spotifly.app

import android.app.Activity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.spotifly.app.data.PlaylistStore
import com.spotifly.app.data.UserPlaylist
import com.spotifly.app.model.Song

/** Shared dialogs for adding songs to local playlists. */
object PlaylistDialogs {

    fun showAddToPlaylist(activity: Activity, song: Song, onChanged: () -> Unit = {}) {
        val store = PlaylistStore(activity)
        val playlists = store.getAll()
        val labels = playlists.map { it.name }.toMutableList()
        labels.add(activity.getString(R.string.new_playlist))
        AlertDialog.Builder(activity)
            .setTitle(activity.getString(R.string.add_to_playlist_title, song.title.take(28)))
            .setItems(labels.toTypedArray()) { _, which ->
                if (which == playlists.size) {
                    promptCreatePlaylist(activity, store) { created ->
                        addAndToast(activity, store, created.id, song, onChanged)
                    }
                } else {
                    addAndToast(activity, store, playlists[which].id, song, onChanged)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    fun promptCreatePlaylist(
        activity: Activity,
        store: PlaylistStore = PlaylistStore(activity),
        onCreated: (UserPlaylist) -> Unit
    ) {
        val input = EditText(activity).apply {
            hint = activity.getString(R.string.playlist_name_hint)
            isSingleLine = true
        }
        val container = FrameLayout(activity)
        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        params.setMargins(52, 12, 52, 0)
        container.addView(input, params)
        AlertDialog.Builder(activity)
            .setTitle(R.string.new_playlist)
            .setView(container)
            .setPositiveButton(R.string.create) { _, _ ->
                val name = input.text.toString().trim()
                if (name.isEmpty()) {
                    Toast.makeText(activity, R.string.playlist_empty_name, Toast.LENGTH_SHORT).show()
                } else {
                    val created = store.create(name)
                    Toast.makeText(activity, R.string.playlist_created, Toast.LENGTH_SHORT).show()
                    onCreated(created)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun addAndToast(
        activity: Activity,
        store: PlaylistStore,
        playlistId: String,
        song: Song,
        onChanged: () -> Unit
    ) {
        val added = store.addSong(playlistId, song)
        Toast.makeText(
            activity,
            if (added) R.string.added_to_playlist else R.string.already_in_playlist,
            Toast.LENGTH_SHORT
        ).show()
        if (added) onChanged()
    }
}
