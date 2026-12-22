package com.spotifly.app.data

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.spotifly.app.model.Song
import com.spotifly.app.util.decodeHtmlEntities
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

class JioSaavnProvider(
    private val client: OkHttpClient,
    private val hosts: List<String> = DEFAULT_HOSTS
) {
    fun search(query: String, limit: Int = 30): List<Song> {
        for (host in hosts) {
            val body = get(host, "/api/search/songs", mapOf("query" to query, "limit" to limit.toString()))
                ?: continue
            val songs = parseSearchResponse(body)
            if (songs.isNotEmpty()) return songs.take(limit)
        }
        return emptyList()
    }

    fun collection(link: String): List<Song> {
        val trimmed = link.trim()
        val endpoint = if (trimmed.contains("/album/", ignoreCase = true)) "/api/albums" else "/api/playlists"
        for (host in hosts) {
            val body = get(host, endpoint, mapOf("link" to trimmed, "limit" to "100"))
                ?: continue
            val songs = parseCollectionResponse(body)
            if (songs.isNotEmpty()) return songs
        }
        return emptyList()
    }

    private fun get(host: String, path: String, params: Map<String, String>): String? {
        return try {
            val urlBuilder = (host.trimEnd('/') + path).toHttpUrl().newBuilder()
            params.forEach { (key, value) -> urlBuilder.addQueryParameter(key, value) }
            val request = Request.Builder()
                .url(urlBuilder.build())
                .header("Accept", "application/json")
                .header("User-Agent", "Spotifly/1.2 (Android)")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.string()
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        val DEFAULT_HOSTS = listOf(
            "https://jiosaavnsearch-up.vercel.app",
            "https://saavn.sumit.co"
        )

        fun parseSearchResponse(body: String): List<Song> {
            val data = extractData(body) ?: return emptyList()
            val results = data.get("results")?.asJsonArrayOrNull() ?: return emptyList()
            return mapSongs(results, 30)
        }

        fun parseCollectionResponse(body: String): List<Song> {
            val data = extractData(body) ?: return emptyList()
            val songs = data.get("songs")?.asJsonArrayOrNull() ?: return emptyList()
            return mapSongs(songs, 100)
        }

        private fun extractData(body: String): JsonObject? {
            val root = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull() ?: return null
            val success = root.get("success")
            if (success != null && success.isJsonPrimitive && !success.asBoolean) return null
            return root.get("data")?.asJsonObjectOrNull()
        }

        private fun mapSongs(array: JsonArray, limit: Int): List<Song> {
            val seen = LinkedHashMap<String, Song>()
            for (element in array) {
                val obj = element.asJsonObjectOrNull() ?: continue
                val song = parseSong(obj) ?: continue
                if (!seen.containsKey(song.key)) seen[song.key] = song
                if (seen.size >= limit) break
            }
            return seen.values.toList()
        }

        fun parseSong(obj: JsonObject): Song? {
            val id = obj.stringOrNull("id")?.trim().orEmpty()
            val rawTitle = obj.stringOrNull("name") ?: obj.stringOrNull("title") ?: return null
            val title = decodeHtmlEntities(rawTitle)
            if (title.isBlank()) return null
            val download = obj.get("downloadUrl")
            val streamUrl = pickStreamUrl(download) ?: return null
            val quality = pickQuality(download)
            val artist = extractArtist(obj)
            val artwork = pickImage(obj.get("image"))
            val seconds = obj.get("duration").numericOrNull()?.toLong() ?: 0L
            val durationMs = if (seconds > 0) seconds * 1000L else 0L

            return Song(
                id = id,
                title = title,
                artist = artist,
                artwork = artwork,
                streamUrl = streamUrl,
                durationMs = durationMs,
                source = SOURCE,
                quality = quality
            )
        }

        private fun extractArtist(obj: JsonObject): String {
            val names = LinkedHashSet<String>()
            val artists = obj.get("artists")
            if (artists != null && artists.isJsonObject) {
                val artistObj = artists.asJsonObject
                val primary = artistObj.get("primary")?.asJsonArrayOrNull()
                if (primary != null) {
                    for (element in primary) {
                        val name = element.asJsonObjectOrNull()?.stringOrNull("name") ?: continue
                        val decoded = decodeHtmlEntities(name)
                        if (decoded.isNotBlank()) names.add(decoded)
                    }
                }
                if (names.isEmpty()) {
                    val all = artistObj.get("all")?.asJsonArrayOrNull()
                    if (all != null) {
                        for (element in all) {
                            val name = element.asJsonObjectOrNull()?.stringOrNull("name") ?: continue
                            val decoded = decodeHtmlEntities(name)
                            if (decoded.isNotBlank()) names.add(decoded)
                        }
                    }
                }
            } else if (artists != null && artists.isJsonPrimitive) {
                val decoded = decodeHtmlEntities(artists.asString)
                if (decoded.isNotBlank()) names.add(decoded)
            }

            if (names.isEmpty()) {
                val primary = obj.get("primaryArtists")
                if (primary != null && primary.isJsonArray) {
                    for (element in primary.asJsonArray) {
                        val name = element.asJsonObjectOrNull()?.stringOrNull("name")
                            ?: element.asJsonPrimitiveOrNull()?.asString
                            ?: continue
                        val decoded = decodeHtmlEntities(name)
                        if (decoded.isNotBlank()) names.add(decoded)
                    }
                } else if (primary != null && primary.isJsonPrimitive) {
                    val decoded = decodeHtmlEntities(primary.asString)
                    if (decoded.isNotBlank()) names.add(decoded)
                }
            }

            return names.take(3).joinToString(", ").ifBlank { "Unknown artist" }
        }

        private fun pickStreamUrl(element: JsonElement?): String? {
            if (element == null || element.isJsonNull) return null
            if (element.isJsonPrimitive) return element.asString.takeIf { it.startsWith("http") }
            val array = element.asJsonArrayOrNull() ?: return null
            var bestUrl: String? = null
            var bestScore = -1
            for (item in array) {
                val obj = item.asJsonObjectOrNull() ?: continue
                val url = obj.stringOrNull("url") ?: continue
                if (!url.startsWith("http")) continue
                val quality = obj.stringOrNull("quality").orEmpty()
                val score = quality.filter { it.isDigit() }.toIntOrNull() ?: 0
                if (score > bestScore) {
                    bestScore = score
                    bestUrl = url
                }
            }
            return bestUrl
        }

        private fun pickQuality(element: JsonElement?): String {
            if (element == null || !element.isJsonArray) return ""
            var bestQuality = ""
            var bestScore = -1
            for (item in element.asJsonArray) {
                val obj = item.asJsonObjectOrNull() ?: continue
                val quality = obj.stringOrNull("quality").orEmpty()
                val score = quality.filter { it.isDigit() }.toIntOrNull() ?: 0
                if (score > bestScore) {
                    bestScore = score
                    bestQuality = quality
                }
            }
            return bestQuality
        }

        private fun pickImage(element: JsonElement?): String {
            if (element == null || element.isJsonNull) return ""
            if (element.isJsonPrimitive) return element.asString
            val array = element.asJsonArrayOrNull()
            if (array != null) {
                var bestUrl = ""
                var bestScore = -1
                for (item in array) {
                    val obj = item.asJsonObjectOrNull() ?: continue
                    val url = obj.stringOrNull("url") ?: continue
                    val quality = obj.stringOrNull("quality").orEmpty()
                    val score = quality.filter { it.isDigit() }.toIntOrNull() ?: 0
                    if (score >= bestScore) {
                        bestScore = score
                        bestUrl = url
                    }
                }
                return bestUrl
            }
            if (element.isJsonObject) {
                return element.asJsonObject.stringOrNull("url").orEmpty()
            }
            return ""
        }

        private const val SOURCE = "JioSaavn"
    }
}

internal fun JsonElement?.asJsonObjectOrNull(): JsonObject? {
    return if (this != null && this.isJsonObject) this.asJsonObject else null
}

internal fun JsonElement?.asJsonArrayOrNull(): JsonArray? {
    return if (this != null && this.isJsonArray) this.asJsonArray else null
}

internal fun JsonElement?.asJsonPrimitiveOrNull(): com.google.gson.JsonPrimitive? {
    return if (this != null && this.isJsonPrimitive) this.asJsonPrimitive else null
}

internal fun JsonObject.stringOrNull(key: String): String? {
    val element = get(key) ?: return null
    if (element.isJsonNull) return null
    return if (element.isJsonPrimitive) element.asString else null
}

internal fun JsonElement?.numericOrNull(): Double? {
    if (this == null || this.isJsonNull || !this.isJsonPrimitive) return null
    val primitive = this.asJsonPrimitive
    return try {
        if (primitive.isNumber) primitive.asDouble else primitive.asString.toDoubleOrNull()
    } catch (_: Exception) {
        null
    }
}
