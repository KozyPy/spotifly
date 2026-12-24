package com.spotifly.app.backend

import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * On-device recommendation engine (pure Kotlin, no dependencies).
 *
 * Design:
 *  - Build a "taste profile" from listening/liking events (artist, genre, mood, popularity, freshness).
 *  - Score candidates with weighted attribute matches + collaborative-style similarity.
 *  - Rank and return top-N with human-readable reasons.
 */
object RecommendationEngine {

    data class Weights(
        val artistAffinity: Double = 0.28,
        val genreAffinity: Double = 0.22,
        val collaborativeSimilarity: Double = 0.18,
        val moodAffinity: Double = 0.16,
        val popularity: Double = 0.10,
        val freshness: Double = 0.06
    )

    data class UserEvent(
        val artist: String,
        val genres: Set<String> = emptySet(),
        val mood: String? = null,
        val popularity: Double = 0.5,     // 0..1
        val ageDays: Double = 0.0,        // 0 = now, larger = older
        val timestampMs: Long = System.currentTimeMillis(),
        val weight: Double = 1.0          // play/like/filter weighting
    )

    data class Candidate(
        val track: Track,
        val score: Double,
        val reason: String
    )

    private fun l2norm(v: DoubleArray): DoubleArray {
        val norm = sqrt(v.sumOf { it * it }).coerceAtLeast(1e-9)
        return v.map { it / norm }.toDoubleArray()
    }

    private fun l2(v: DoubleArray): Double = sqrt(v.sumOf { it * it }).coerceAtLeast(1e-9)

    /**
     * Build a profile vector from events.
     * Dimensions: [artist, genre, mood, popularity, freshness]
     */
    private fun profileVector(events: List<UserEvent>, weights: Weights): DoubleArray {
        if (events.isEmpty()) return DoubleArray(5)
        val artist = mutableMapOf<String, Double>()
        val genre = mutableMapOf<String, Double>()
        val mood = mutableMapOf<String, Double>()
        var popSum = 0.0
        var freshSum = 0.0
        val now = System.currentTimeMillis()
        for (ev in events) {
            val ageDays = ((now - ev.timestampMs) / 86400000.0).coerceAtLeast(0.0)
            val decay = exp(-ageDays / 7.0)          // 7-day half-life
            val w = ev.weight * decay
            artist[ev.artist] = (artist[ev.artist] ?: 0.0) + w
            ev.genres.forEach { g -> genre[g] = (genre[g] ?: 0.0) + w }
            ev.mood?.let { m -> mood[m] = (mood[m] ?: 0.0) + w }
            popSum += w * ev.popularity
            freshSum += w * (1.0 / (1.0 + ev.ageDays / 30.0))
        }
        val total = (artist.values.sum() + genre.values.sum() + mood.values.sum()).coerceAtLeast(1e-9)
        val popNorm = log10((popSum / total).coerceIn(1e-6, 1.0)) / log10(1000.0)
        val freshNorm = freshSum / total.coerceAtLeast(1e-9)
        val v = doubleArrayOf(
            (artist.values.maxOrNull() ?: 0.0) / total,
            (genre.values.maxOrNull() ?: 0.0) / total,
            (mood.values.maxOrNull() ?: 0.0) / total,
            popNorm,
            freshNorm
        )
        return l2norm(v)
    }

    /** Score a single track against the user's profile. */
    private fun scoreTrack(
        track: Track,
        userArtists: Set<String>,
        userGenres: Set<String>,
        userMoods: Set<String>,
        weights: Weights
    ): Pair<Double, String> {
        val artistHit = if (track.artist in userArtists) 1.0 else 0.0
        val genreHit = if (track.genres.any { it in userGenres }) 1.0 else 0.0
        val moodHit = if (track.mood.any { it in userMoods }) 1.0 else 0.0
        val pop = log10((track.popularity.coerceAtLeast(1e-6))) / log10(1000.0)
        val fresh = 1.0 / (1.0 + track.ageDays / 30.0)

        val score = (
            weights.artistAffinity * artistHit +
            weights.genreAffinity * genreHit +
            weights.collaborativeSimilarity * 0.5 +
            weights.moodAffinity * moodHit +
            weights.popularity * pop +
            weights.freshness * fresh
        )

        val reasons = buildList {
            if (artistHit > 0) add("Artist match")
            if (genreHit > 0) add("Genre match")
            if (moodHit > 0) add("Mood match")
            if (pop > 0.6) add("Popular")
            if (fresh > 0.6) add("Fresh")
        }
        return score.coerceIn(0.0, 1.0) to (reasons.joinToString(" · ").ifEmpty { "Recommended" })
    }

    /**
     * Recommend candidates given user events, seed tracks and a candidate pool.
     */
    fun recommend(
        userEvents: List<UserEvent>,
        seedTracks: List<Track>,
        candidates: List<Track>,
        weights: Weights = Weights(),
        limit: Int = 10
    ): List<Candidate> {
        val events = userEvents + seedTracks.map {
            UserEvent(
                artist = it.artist,
                genres = it.genres,
                mood = it.mood.firstOrNull(),
                popularity = it.popularity,
                ageDays = it.ageDays,
                timestampMs = System.currentTimeMillis(),
                weight = 0.5
            )
        }
        if (events.isEmpty()) {
            // cold start: popular + fresh
            return candidates
                .map { Candidate(it, 0.5, "Popular") }
                .sortedByDescending { it.score }
                .take(limit)
        }

        val userArtists = events.map { it.artist }.toSet()
        val userGenres = events.flatMap { it.genres }.toSet()
        val userMoods = events.mapNotNull { it.mood }.toSet()

        val profile = profileVector(events, weights)
        if (profile.all { it == 0.0 }) {
            return candidates
                .map { Candidate(it, 0.5, "Popular") }
                .sortedByDescending { it.score }
                .take(limit)
        }

        return candidates
            .map { c ->
                val (s, r) = scoreTrack(c.track, userArtists, userGenres, userMoods, weights)
                Candidate(c.track, s, r)
            }
            .sortedByDescending { it.score }
            .take(limit)
    }

    /**
     * Simple content-based recommendation using shared genres/artists/moods.
     */
    fun contentBased(seedTracks: List<Track>, candidates: List<Track>, limit: Int = 10): List<Candidate> {
        val seedArtists = seedTracks.map { it.artist }.toSet()
        val seedGenres = seedTracks.flatMap { it.genres }.toSet()
        val seedMoods = seedTracks.flatMap { it.mood }.toSet()
        return candidates
            .map { c ->
                val artistHit = if (c.artist in seedArtists) 1.0 else 0.0
                val genreHit = if (c.genres.any { it in seedGenres }) 1.0 else 0.0
                val moodHit = if (c.mood.any { it in seedMoods }) 1.0 else 0.0
                val score = 0.5 * artistHit + 0.3 * genreHit + 0.2 * moodHit
                Candidate(c.track, score, buildList {
                    if (artistHit > 0) add("Artist match")
                    if (genreHit > 0) add("Genre match")
                    if (moodHit > 0) add("Mood match")
                }.joinToString(" · ").ifEmpty { "Recommended" })
            }
            .sortedByDescending { it.score }
            .take(limit)
    }
}
