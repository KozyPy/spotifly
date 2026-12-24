package com.spotifly.app.data

import com.spotifly.app.model.Song
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class MusicRepository(
    private val jiosaavn: JioSaavnProvider,
    private val audius: AudiusProvider
) {
    private val cache = LinkedHashMap<String, List<Song>>()

    @Synchronized
    private fun cached(key: String, loader: () -> List<Song>): List<Song> {
        cache[key]?.let { return it }
        val result = loader()
        if (result.isNotEmpty()) {
            if (cache.size >= 40) cache.clear()
            cache[key] = result
        }
        return result
    }

    fun search(query: String, limit: Int = 30): List<Song> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return cached("search:${q.lowercase()}:$limit") {
            val jio = runCatching { jiosaavn.search(q, limit) }.getOrDefault(emptyList())
            if (jio.isNotEmpty()) {
                jio
            } else {
                runCatching { audius.search(q, limit) }.getOrDefault(emptyList())
            }
        }
    }

    fun trending(limit: Int = 30): List<Song> = cached("trending:$limit") {
        val jio = runCatching { jiosaavn.search(TRENDING_QUERY, limit) }.getOrDefault(emptyList())
        if (jio.isNotEmpty()) {
            jio
        } else {
            runCatching { audius.trending(limit) }.getOrDefault(emptyList())
        }
    }

    fun collection(link: String, limit: Int = 100): List<Song> {
        val trimmed = link.trim()
        if (trimmed.isEmpty()) return emptyList()
        return cached("collection:$trimmed:$limit") {
            runCatching { jiosaavn.collection(trimmed) }.getOrDefault(emptyList()).take(limit)
        }
    }

    fun isCollectionLink(input: String): Boolean {
        val text = input.trim()
        val isUrl = text.startsWith("http://", ignoreCase = true) ||
            text.startsWith("https://", ignoreCase = true)
        val isSaavn = text.contains("jiosaavn.com", ignoreCase = true) ||
            text.contains("saavn.com", ignoreCase = true)
        return isUrl && isSaavn
    }

    companion object {
        private const val TRENDING_QUERY = "top hits 2026"

        fun createDefault(): MusicRepository {
            val client = OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .callTimeout(30, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()
            return MusicRepository(JioSaavnProvider(client), AudiusProvider(client))
        }
    }
}
