package com.spotifly.app

import com.spotifly.app.data.AudiusProvider
import com.spotifly.app.data.JioSaavnProvider
import com.spotifly.app.util.decodeHtmlEntities
import com.spotifly.app.util.formatMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicParsingTest {

    @Test
    fun formatMs_formatsDurations() {
        assertEquals("0:00", formatMs(0))
        assertEquals("0:00", formatMs(-500))
        assertEquals("3:25", formatMs(205_000))
        assertEquals("60:00", formatMs(3_600_000))
    }

    @Test
    fun decodeHtmlEntities_decodesNamedAndNumericEntities() {
        assertEquals(
            "Tu Mil Jaaye (From \"KING\")",
            decodeHtmlEntities("Tu Mil Jaaye (From &quot;KING&quot;)")
        )
        assertEquals(
            "A & B 'x' \uD83C\uDFB5",
            decodeHtmlEntities("A &amp; B &#39;x&#39; &#x1F3B5;")
        )
    }

    @Test
    fun jiosaavnParsing_picksBestQualityDedupesAndDecodesArtists() {
        val json = """
            {
              "success": true,
              "data": {
                "total": 4,
                "results": [
                  {
                    "id": "abc",
                    "name": "Blinding Lights",
                    "duration": 204,
                    "image": [
                      {"quality": "50x50", "url": "https://cdn/50.jpg"},
                      {"quality": "500x500", "url": "https://cdn/500.jpg"}
                    ],
                    "artists": {"primary": [{"name": "The Weeknd"}]},
                    "downloadUrl": [
                      {"quality": "96kbps", "url": "https://cdn/96.mp4"},
                      {"quality": "320kbps", "url": "https://cdn/320.mp4"},
                      {"quality": "160kbps", "url": "https://cdn/160.mp4"}
                    ]
                  },
                  {
                    "id": "abc",
                    "name": "Blinding Lights duplicate",
                    "duration": 204,
                    "artists": {"primary": [{"name": "The Weeknd"}]},
                    "downloadUrl": [{"quality": "320kbps", "url": "https://cdn/320.mp4"}]
                  },
                  {
                    "id": "no-stream",
                    "name": "Unavailable",
                    "duration": 100,
                    "artists": {"primary": [{"name": "Nobody"}]},
                    "downloadUrl": []
                  },
                  {
                    "id": "def",
                    "name": "Tu Mil Jaaye (From &quot;KING&quot;)",
                    "duration": 315,
                    "image": [{"quality": "150x150", "url": "https://cdn/150.jpg"}],
                    "artists": {
                      "primary": [
                        {"name": "Sachin-Jigar"},
                        {"name": "Ed Sheeran"}
                      ]
                    },
                    "downloadUrl": [{"quality": "160kbps", "url": "https://cdn/160b.mp4"}]
                  }
                ]
              }
            }
        """.trimIndent()

        val songs = JioSaavnProvider.parseSearchResponse(json)
        assertEquals(2, songs.size)

        val first = songs[0]
        assertEquals("abc", first.id)
        assertEquals("Blinding Lights", first.title)
        assertEquals("The Weeknd", first.artist)
        assertEquals("https://cdn/320.mp4", first.streamUrl)
        assertEquals("320kbps", first.quality)
        assertEquals("https://cdn/500.jpg", first.artwork)
        assertEquals(204_000L, first.durationMs)
        assertEquals("JioSaavn", first.source)

        val second = songs[1]
        assertEquals("Tu Mil Jaaye (From \"KING\")", second.title)
        assertEquals("Sachin-Jigar, Ed Sheeran", second.artist)
        assertEquals("https://cdn/160b.mp4", second.streamUrl)
        assertEquals("160kbps", second.quality)
        assertEquals("https://cdn/150.jpg", second.artwork)
    }

    @Test
    fun jiosaavnCollection_parsesSongsArray() {
        val json = """
            {
              "success": true,
              "data": {
                "id": "pl1",
                "name": "My Playlist",
                "songs": [
                  {
                    "id": "s1",
                    "name": "Song One",
                    "duration": 180,
                    "artists": {"primary": [{"name": "Artist A"}]},
                    "downloadUrl": [{"quality": "320kbps", "url": "https://cdn/s1.mp4"}]
                  }
                ]
              }
            }
        """.trimIndent()
        val songs = JioSaavnProvider.parseCollectionResponse(json)
        assertEquals(1, songs.size)
        assertEquals("Song One", songs[0].title)
        assertTrue(songs[0].streamUrl.endsWith("s1.mp4"))
    }

    @Test
    fun audiusParsing_buildsStreamUrlAndSkipsUnavailableTracks() {
        val json = """
            {
              "data": [
                {
                  "id": "track1",
                  "title": "Fly",
                  "duration": 142,
                  "is_streamable": true,
                  "access": {"stream": true},
                  "artwork": {
                    "150x150": "https://img/150.jpg",
                    "480x480": "https://img/480.jpg"
                  },
                  "user": {"name": "Ljazz"}
                },
                {
                  "id": "locked",
                  "title": "Locked",
                  "duration": 100,
                  "is_streamable": false,
                  "user": {"name": "X"}
                }
              ]
            }
        """.trimIndent()

        val songs = AudiusProvider.parseTracks(json, "https://demo.audius")
        assertEquals(1, songs.size)
        val song = songs[0]
        assertEquals("track1", song.id)
        assertEquals("Fly", song.title)
        assertEquals("Ljazz", song.artist)
        assertEquals("https://img/480.jpg", song.artwork)
        assertEquals("https://demo.audius/v1/tracks/track1/stream?app_name=Spotifly", song.streamUrl)
        assertEquals(142_000L, song.durationMs)
        assertEquals("Audius", song.source)
    }

    @Test
    fun jiosaavnParsing_returnsEmptyOnErrorResponse() {
        assertTrue(JioSaavnProvider.parseSearchResponse("{\"success\":false,\"message\":\"Too many requests\"}").isEmpty())
        assertTrue(JioSaavnProvider.parseSearchResponse("not json").isEmpty())
    }
}
