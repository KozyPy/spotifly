package com.spotifly.app.model

data class Song(
    val id: String = "",
    val title: String = "",
    val artist: String = "",
    val artwork: String = "",
    val streamUrl: String = "",
    val durationMs: Long = 0L,
    val source: String = "",
    val quality: String = ""
) {
    val key: String
        get() = if (source.isBlank()) id else "$source:$id"
}
