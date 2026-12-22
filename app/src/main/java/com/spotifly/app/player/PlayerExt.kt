package com.spotifly.app.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.spotifly.app.model.Song

private const val EXTRA_STREAM_URL = "streamUrl"
private const val EXTRA_DURATION_MS = "durationMs"
private const val EXTRA_SOURCE = "source"
private const val EXTRA_QUALITY = "quality"

fun Song.toMediaItem(): MediaItem {
    val extras = Bundle().apply {
        putString(EXTRA_STREAM_URL, streamUrl)
        putLong(EXTRA_DURATION_MS, durationMs)
        putString(EXTRA_SOURCE, source)
        putString(EXTRA_QUALITY, quality)
    }
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(source)
        .setArtworkUri(artwork.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
        .setExtras(extras)
        .build()

    return MediaItem.Builder()
        .setMediaId(id)
        .setUri(streamUrl)
        .setMediaMetadata(metadata)
        .build()
}

fun MediaItem.toSong(): Song? {
    val metadata = mediaMetadata
    val title = metadata.title?.toString().orEmpty()
    if (title.isBlank()) return null
    val extras = metadata.extras
    val source = extras?.getString(EXTRA_SOURCE).orEmpty().ifBlank { metadata.albumTitle?.toString().orEmpty() }
    val quality = extras?.getString(EXTRA_QUALITY).orEmpty()
    val durationMs = extras?.getLong(EXTRA_DURATION_MS, 0L) ?: 0L
    val streamUrl = extras?.getString(EXTRA_STREAM_URL).orEmpty()
        .ifBlank { localConfiguration?.uri?.toString().orEmpty() }

    return Song(
        id = mediaId.orEmpty(),
        title = title,
        artist = metadata.artist?.toString().orEmpty(),
        artwork = metadata.artworkUri?.toString().orEmpty(),
        streamUrl = streamUrl,
        durationMs = durationMs,
        source = source,
        quality = quality
    )
}
