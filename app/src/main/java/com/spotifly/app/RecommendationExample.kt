package com.spotifly.app

import com.spotifly.app.backend.RecommendationEngine
import com.spotifly.app.backend.Track

/**
 * Example usage of the recommendation pipeline.
 * This file is NOT part of the APK; it's reference for integration.
 */
object RecommendationExample {

    // Example 1: use backend recommendations + local engine
    fun demo(baseUrl: String) = kotlinx.coroutines.runBlocking {
        val client = com.spotifly.app.BackendApiClient(baseUrl)
        val service = com.spotifly.app.RecommendationService(client, "demo-user")
        val recs = service.recommend(seedIds = listOf("t1", "t3"), limit = 10)
        recs.forEach { r ->
            println("${r.track.title} — ${r.track.artist} | score=${r.score} | ${r.reason}")
        }
    }

    // Example 2: use engine directly with seeds and candidates
    fun demoEngine() {
        val seeds = listOf(
            Track("t1", "Neon Nights", "Aurora Lane", artistId = "a1", genres = setOf("electronic"), mood = setOf("night"), popularity = 0.9, ageDays = 10.0)
        )
        val candidates = listOf(
            Track("t3", "Runaway", "Nova", artistId = "a3", genres = setOf("edm"), mood = setOf("energy"), popularity = 0.95, ageDays = 5.0),
            Track("t4", "Soft Echoes", "Luma", artistId = "a4", genres = setOf("lofi"), mood = setOf("calm"), popularity = 0.6, ageDays = 100.0),
            Track("t6", "Midnight Drive", "Vector", artistId = "a6", genres = setOf("electronic"), mood = setOf("night"), popularity = 0.75, ageDays = 20.0)
        )
        val ranked = RecommendationEngine.recommend(
            userEvents = emptyList(),
            seedTracks = seeds,
            candidates = candidates,
            limit = 3
        )
        ranked.forEach { r ->
            println("${r.track.title} | score=${r.score} | ${r.reason}")
        }
    }
}
