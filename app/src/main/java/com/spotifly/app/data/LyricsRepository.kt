package com.spotifly.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class LyricsResult(
    val plain: String?,
    val synced: String?
) {
    /** Lyrics ready for display: prefers plain text, falls back to synced without timestamps. */
    fun displayText(): String? {
        plain?.takeIf { it.isNotBlank() }?.let { return it }
        val syncedText = synced?.takeIf { it.isNotBlank() } ?: return null
        return syncedText
            .replace(Regex("\\[[^\\]]+\\]"), "")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
            .takeIf { it.isNotBlank() }
    }
}

/** Fetches lyrics from the open LRCLIB API. */
class LyricsRepository(
    private val client: OkHttpClient = defaultClient()
) {
    suspend fun fetch(title: String, artist: String, durationMs: Long): LyricsResult? =
        withContext(Dispatchers.IO) {
            val cleanTitle = title.trim()
            if (cleanTitle.isEmpty()) return@withContext null
            val primaryArtist = artist.split(",").firstOrNull()?.trim().orEmpty()
            val seconds = (durationMs / 1000L).toInt()

            getByExact(cleanTitle, primaryArtist, seconds) ?: searchByQuery(cleanTitle, primaryArtist)
        }

    private fun getByExact(title: String, artist: String, seconds: Int): LyricsResult? {
        val url = runCatching {
            "https://lrclib.net/api/get".toHttpUrl().newBuilder()
                .addQueryParameter("track_name", title)
                .addQueryParameter("artist_name", artist)
                .apply {
                    if (seconds > 0) addQueryParameter("duration", seconds.toString())
                }
                .build()
        }.getOrNull() ?: return null
        val body = get(url.toString()) ?: return null
        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return null
        return parseLyr(obj)
    }

    private fun searchByQuery(title: String, artist: String): LyricsResult? {
        val url = runCatching {
            "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                .addQueryParameter("track_name", title)
                .addQueryParameter("artist_name", artist)
                .build()
        }.getOrNull() ?: return null
        val body = get(url.toString()) ?: return null
        val arr = runCatching { JSONArray(body) }.getOrNull() ?: return null
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val parsed = parseLyr(obj)
            if (parsed != null) return parsed
        }
        return null
    }

    private fun parseLyr(obj: JSONObject): LyricsResult? {
        val plain = obj.optString("plainLyrics", "").takeIf { it.isNotBlank() }
        val synced = obj.optString("syncedLyrics", "").takeIf { it.isNotBlank() }
        if (plain == null && synced == null) return null
        return LyricsResult(plain, synced)
    }

    private fun get(url: String): String? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "Spotifly/2.0 (Android)")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.string()
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
