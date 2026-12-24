package com.spotifly.app

import com.spotifly.app.data.AudiusProvider
import com.spotifly.app.data.JioSaavnProvider
import com.spotifly.app.data.MusicRepository
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicRepositoryTest {

    private val servers = mutableListOf<MockWebServer>()
    private val client = OkHttpClient()

    @After
    fun tearDown() {
        servers.forEach { runCatching { it.shutdown() } }
        servers.clear()
    }

    private fun newServer(): MockWebServer {
        val server = MockWebServer()
        server.start()
        servers.add(server)
        return server
    }

    private fun baseUrl(server: MockWebServer): String = server.url("/").toString().trimEnd('/')

    private fun mockJson(body: String): MockResponse {
        return MockResponse()
            .setResponseCode(200)
            .setHeader("Content-Type", "application/json")
            .setBody(body)
    }

    @Test
    fun search_fallsBackToSecondJiosaavnHost() {
        val bad = newServer()
        val good = newServer()
        bad.enqueue(MockResponse().setResponseCode(503).setBody("Service unavailable"))
        good.enqueue(
            mockJson(
                """
                {
                  "success": true,
                  "data": {
                    "results": [{
                      "id": "pizXlfUB",
                      "name": "Blinding Lights",
                      "duration": 204,
                      "artists": {"primary": [{"name": "The Weeknd"}]},
                      "downloadUrl": [{"quality": "320kbps", "url": "https://cdn/320.mp4"}]
                    }]
                  }
                }
                """.trimIndent()
            )
        )

        val jio = JioSaavnProvider(client, listOf(baseUrl(bad), baseUrl(good)))
        val audius = AudiusProvider(client, listOf("http://127.0.0.1:1"))
        val repository = MusicRepository(jio, audius)

        val songs = repository.search("blinding lights")
        assertEquals(1, songs.size)
        assertEquals("Blinding Lights", songs[0].title)
        assertEquals("JioSaavn", songs[0].source)
        assertEquals(1, bad.requestCount)
        assertEquals(1, good.requestCount)
        val recorded = good.takeRequest()
        assertTrue(recorded.path!!.startsWith("/api/search/songs?"))
        assertTrue(recorded.path!!.contains("query=blinding"))
    }

    @Test
    fun search_fallsBackToAudiusWhenJiosaavnIsDown() {
        val badJio = newServer()
        val goodAudius = newServer()
        badJio.enqueue(MockResponse().setResponseCode(503))
        goodAudius.enqueue(
            mockJson(
                """
                {
                  "data": [{
                    "id": "track1",
                    "title": "Fly",
                    "duration": 142,
                    "is_streamable": true,
                    "artwork": {"480x480": "https://img/480.jpg"},
                    "user": {"name": "Ljazz"}
                  }]
                }
                """.trimIndent()
            )
        )

        val jio = JioSaavnProvider(client, listOf(baseUrl(badJio)))
        val audius = AudiusProvider(client, listOf(baseUrl(goodAudius)))
        val repository = MusicRepository(jio, audius)

        val songs = repository.search("fly")
        assertEquals(1, songs.size)
        assertEquals("Audius", songs[0].source)
        assertTrue(songs[0].streamUrl.contains("/v1/tracks/track1/stream"))
        assertEquals(1, badJio.requestCount)
        assertEquals(1, goodAudius.requestCount)
    }

    @Test
    fun search_cachesSuccessfulQueries() {
        val jioServer = newServer()
        jioServer.enqueue(
            mockJson(
                """
                {
                  "success": true,
                  "data": {
                    "results": [{
                      "id": "s1",
                      "name": "Song One",
                      "duration": 180,
                      "artists": {"primary": [{"name": "Artist"}]},
                      "downloadUrl": [{"quality": "320kbps", "url": "https://cdn/s1.mp4"}]
                    }]
                  }
                }
                """.trimIndent()
            )
        )
        val jio = JioSaavnProvider(client, listOf(baseUrl(jioServer)))
        val audius = AudiusProvider(client, listOf("http://127.0.0.1:1"))
        val repository = MusicRepository(jio, audius)

        val first = repository.search("song one")
        val second = repository.search("song one")
        assertEquals(1, first.size)
        assertEquals(1, second.size)
        assertEquals(1, jioServer.requestCount)
    }

    @Test
    fun collection_detectsJioSaavnLinks() {
        val jioServer = newServer()
        jioServer.enqueue(
            mockJson(
                """
                {
                  "success": true,
                  "data": {
                    "id": "pl1",
                    "songs": [{
                      "id": "s1",
                      "name": "Playlist Song",
                      "duration": 200,
                      "artists": {"primary": [{"name": "Artist"}]},
                      "downloadUrl": [{"quality": "320kbps", "url": "https://cdn/s1.mp4"}]
                    }]
                  }
                }
                """.trimIndent()
            )
        )
        val jio = JioSaavnProvider(client, listOf(baseUrl(jioServer)))
        val audius = AudiusProvider(client, listOf("http://127.0.0.1:1"))
        val repository = MusicRepository(jio, audius)

        val link = "https://www.jiosaavn.com/featured/test/abc__"
        assertTrue(repository.isCollectionLink(link))
        assertTrue(!repository.isCollectionLink("blinding lights"))

        val songs = repository.collection(link)
        assertEquals(1, songs.size)
        assertEquals("Playlist Song", songs[0].title)
        val recorded = jioServer.takeRequest()
        assertTrue(recorded.path!!.startsWith("/api/playlists?"))
    }
}
