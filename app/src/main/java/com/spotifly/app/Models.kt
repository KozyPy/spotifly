package com.spotifly.app.backend

// ---------------------------------------------------------------------------
// Models shared by the app and the backend
// ---------------------------------------------------------------------------

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String? = null,
    val album: String = "",
    val artwork: String = "",
    val duration: Int = 0,
    val genres: Set<String> = emptySet(),
    val mood: Set<String> = emptySet(),
    val popularity: Double = 0.5,
    val ageDays: Double = 0.0
)

data class Candidate(
    val track: Track,
    val score: Double,
    val reason: String
)

data class RecommendationPayload(
    val user: String,
    val seeds: List<String>,
    val recommendations: List<Candidate>
)

data class Playlist(
    val id: String,
    val title: String,
    val description: String,
    val tracks: List<Track>
)
