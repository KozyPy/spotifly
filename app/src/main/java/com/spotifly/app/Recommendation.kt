package com.spotifly.app

import com.spotifly.app.backend.Candidate
import com.spotifly.app.backend.Playlist
import com.spotifly.app.backend.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Lightweight HTTP client for the Spotifly backend (no extra dependencies).
 */
class BackendApiClient(private val baseUrl: String) {

    private fun get(path: String): String? = try {
        val conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
        }
        if (conn.responseCode !in 200..299) null else conn.inputStream.bufferedReader().use { it.readText() }
    } catch (_: Exception) { null }

    private fun parseTrack(o: JSONObject): Track = Track(
        id = o.optString("id"),
        title = o.optString("title"),
        artist = o.optString("artist"),
        artistId = o.optString("artistId").ifEmpty { null },
        album = o.optString("album"),
        artwork = o.optString("artwork"),
        duration = o.optInt("duration"),
        genres = o.optJSONArray("genres")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet(),
        mood = o.optJSONArray("mood")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet(),
        popularity = o.optDouble("popularity", 0.5),
        ageDays = o.optDouble("ageDays", 0.0)
    )

    private fun parseCandidate(o: JSONObject): Candidate {
        val t = o.optJSONObject("track")?.let(::parseTrack) ?: return Candidate(Track("", "", ""), 0.0, "")
        return Candidate(t, o.optDouble("score", 0.0), o.optString("reason", "Recommended"))
    }

    suspend fun recommendations(userId: String, seedIds: List<String>, limit: Int = 10): List<Candidate> =
        withContext(Dispatchers.IO) {
            val seedsParam = seedIds.joinToString(",")
            val body = get("/api/recommendations?userId=$userId&seedIds=$seedsParam&limit=$limit")
                ?: return@withContext emptyList<Candidate>()
            val arr = JSONObject(body).optJSONArray("recommendations") ?: return@withContext emptyList<Candidate>()
            val out = mutableListOf<Candidate>()
            for (i in 0 until arr.length()) out.add(parseCandidate(arr.getJSONObject(i)))
            out
        }

    suspend fun search(query: String, limit: Int = 20): List<Track> =
        withContext(Dispatchers.IO) {
            val q = query.replace(" ", "%20")
            val body = get("/api/tracks/search?q=$q&limit=$limit") ?: return@withContext emptyList()
            val arr = runCatching { org.json.JSONArray(body) }.getOrNull()
                ?: JSONObject(body).optJSONArray("tracks")
                ?: return@withContext emptyList()
            val out = mutableListOf<Track>()
            for (i in 0 until arr.length()) out.add(parseTrack(arr.getJSONObject(i)))
            out
        }

    suspend fun importPlaylist(userId: String, playlistId: String): Playlist? =
        withContext(Dispatchers.IO) {
            val body = get("/api/playlists/$playlistId/import?userId=$userId") ?: return@withContext null
            val o = JSONObject(body)
            val tracksArr = o.optJSONArray("tracks") ?: return@withContext null
            val tracks = mutableListOf<Track>()
            for (i in 0 until tracksArr.length()) tracks.add(parseTrack(tracksArr.getJSONObject(i)))
            Playlist(o.optString("id"), o.optString("title"), o.optString("description"), tracks)
        }
}

/**
 * Orchestration: fetch from backend, then re-rank with the local on-device engine.
 */
class RecommendationService(
    private val api: BackendApiClient,
    private val userId: String
) {
    data class Item(val track: Track, val score: Double, val reason: String)

    suspend fun recommend(seedIds: List<String>, limit: Int = 10): List<Item> {
        val backend = api.recommendations(userId, seedIds, limit)
        if (backend.isEmpty()) return emptyList()
        val ranked = com.spotifly.app.backend.RecommendationEngine.recommend(
            userEvents = emptyList(),
            seedTracks = seedIds.mapNotNull { id -> backend.firstOrNull { it.track.id == id }?.track },
            candidates = backend.map { it.track },
            limit = limit
        )
        return ranked.map { Item(it.track, it.score, it.reason) }
    }

    suspend fun search(query: String, limit: Int = 20): List<Item> =
        api.search(query, limit).map { Item(it, 0.0, "Search") }

    suspend fun importPlaylist(playlistId: String): List<Item>? =
        api.importPlaylist(userId, playlistId)?.tracks?.map { Item(it, 0.0, "Imported") }
}
