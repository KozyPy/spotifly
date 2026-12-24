package com.spotifly.app.data

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import com.spotifly.app.model.Song

/** Reads audio files from the device MediaStore. */
class LocalMusicProvider(private val context: Context) {

    fun querySongs(limit: Int = 400): List<Song> {
        val out = mutableListOf<Song>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DISPLAY_NAME
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                while (cursor.moveToNext() && out.size < limit) {
                    val id = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol)?.trim().orEmpty()
                    if (title.isEmpty()) continue
                    val rawArtist = cursor.getString(artistCol)?.trim().orEmpty()
                    val artist = if (rawArtist.isEmpty() || rawArtist.startsWith("<")) {
                        "Unknown artist"
                    } else {
                        rawArtist
                    }
                    val durationMs = cursor.getLong(durationCol)
                    val displayName = cursor.getString(nameCol).orEmpty()
                    val extension = displayName.substringAfterLast('.', "").uppercase()
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    out.add(
                        Song(
                            id = "local:$id",
                            title = title,
                            artist = artist,
                            streamUrl = uri.toString(),
                            durationMs = durationMs.coerceAtLeast(0L),
                            source = "Local",
                            quality = extension
                        )
                    )
                }
            }
        } catch (_: Exception) {
            // Permission missing or provider unavailable.
        }
        return out
    }
}
