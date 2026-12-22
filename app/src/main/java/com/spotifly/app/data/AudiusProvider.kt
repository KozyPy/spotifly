package com.spotifly.app.data

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.spotifly.app.model.Song
import com.spotifly.app.util.decodeHtmlEntities
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

class AudiusProvider(
    private val client: OkHttpClient,
    private val hosts: List<String> = DEFAULT_HOSTS
) {
    fun search(query: String, limit: Int = 30): List<Song> {
        return fetch(
            path = "/v1/tracks/search",
            params = mapOf("query" to query, "limit" to limit.toString()),
            limit = limit
        )
    }

    fun trending(limit: Int = 30): List<Song> {
        return fetch(
            path = "/v1/tracks/trending",
            params = mapOf("time" to "week", "limit" to limit.toString()),
            limit = limit
        )
    }

    private fun fetch(path: String, params: Map<String, String>, limit: Int): List<Song> {
        for (host in hosts) {
            try {
                val builder = (host.trimEnd('/') + path).toHttpUrl().newBuilder()
                params.forEach { (key, value) -> builder.addQueryParameter(key, value) }
                builder.addQueryParameter("app_name", "Spotifly")
                val request = Request.Builder()
                    .url(builder.build())
                    .header("Accept", "application/json")
                    .header("User-Agent", "Spotifly/1.2 (Android)")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val body = response.body?.string() ?: return@use
                    val songs = parseTracks(body, host)
                    if (songs.isNotEmpty()) return songs.take(limit)
                }
            } catch (_: Exception) {
                // Try the next Audius discovery node.
            }
        }
        return emptyList()
    }

    companion object {
        val DEFAULT_HOSTS = listOf(
            "https://api.audius.co",
            "https://discoveryprovider.audius.co"
        )

        fun parseTracks(body: String, baseUrl: String): List<Song> {
            val root = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull() ?: return emptyList()
            val data = root.get("data")?.asJsonArrayOrNull() ?: return emptyList()
            val seen = LinkedHashMap<String, Song>()
            for (element in data) {
                val obj = element.asJsonObjectOrNull() ?: continue
                val song = parseTrack(obj, baseUrl) ?: continue
                if (!seen.containsKey(song.key)) seen[song.key] = song
            }
            return seen.values.toList()
        }

        private fun parseTrack(obj: JsonObject, baseUrl: String): Song? {
            val streamable = obj.get("is_streamable")
            if (streamable != null && streamable.isJsonPrimitive && !streamable.asBoolean) return null
            val available = obj.get("is_available")
            if (available != null && available.isJsonPrimitive && !available.asBoolean) return null
            val access = obj.get("access")?.asJsonObjectOrNull()
            val canStream = access?.get("stream")
            if (canStream != null && canStream.isJsonPrimitive && !canStream.asBoolean) return null

            val id = (obj.stringOrNull("id") ?: obj.get("id")?.numericOrNull()?.toLong()?.toString())?.trim()
                ?: return null
            val rawTitle = obj.stringOrNull("title") ?: return null
            val title = decodeHtmlEntities(rawTitle)
            if (title.isBlank()) return null

            val user = obj.get("user")?.asJsonObjectOrNull()
            val artist = decodeHtmlEntities(user?.stringOrNull("name").orEmpty()).ifBlank { "Unknown artist" }
            val artwork = pickArtwork(obj.get("artwork"))
            val seconds = obj.get("duration").numericOrNull()?.toLong() ?: 0L
            val streamUrl = "${baseUrl.trimEnd('/')}/v1/tracks/$id/stream?app_name=Spotifly"

            return Song(
                id = id,
                title = title,
                artist = artist,
                artwork = artwork,
                streamUrl = streamUrl,
                durationMs = if (seconds > 0) seconds * 1000L else 0L,
                source = "Audius",
                quality = "MP3"
            )
        }

        private fun pickArtwork(element: JsonElement?): String {
            val obj = element?.asJsonObjectOrNull() ?: return ""
            for (key in listOf("1000x1000", "480x480", "150x150")) {
                val url = obj.stringOrNull(key)
                if (!url.isNullOrBlank()) return url
            }
            return ""
        }
    }
}
