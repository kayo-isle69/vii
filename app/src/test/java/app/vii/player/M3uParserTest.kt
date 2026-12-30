package app.vii.player

import app.vii.player.data.provider.M3uPlaylistParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class M3uParserTest {

    @Test
    fun parsesValidExtinfChannelsAndSkipsUnsafeUrls() {
        val sample = """
            #EXTM3U
            #EXTINF:-1 tvg-id="ch1" tvg-name="Anime One" tvg-logo="https://example.org/logo1.png" group-title="Anime",Anime Channel HD
            https://cdn.example.org/live/anime.m3u8
            #EXTINF:-1 group-title="Blocked",Local Secret
            http://127.0.0.1:8080/internal.m3u8
            #EXTINF:-1 group-title="Blocked",File Leak
            file:///etc/passwd
            #EXTINF:-1 group-title="Cinema",Classic Movies
            https://cdn.example.org/live/movies.m3u8
        """.trimIndent()

        val entries = M3uPlaylistParser.parse(sample, providerId = "m3u:test")
        assertEquals(2, entries.size)

        assertEquals("Anime Channel HD", entries[0].title)
        assertEquals("Anime", entries[0].group)
        assertEquals("https://example.org/logo1.png", entries[0].logoUrl)
        assertEquals("https://cdn.example.org/live/anime.m3u8", entries[0].streamUrl)

        assertEquals("Classic Movies", entries[1].title)
        assertEquals("Cinema", entries[1].group)
        assertNull(entries[1].logoUrl)
    }

    @Test
    fun buildsXtreamM3uUrlProperly() {
        val url = M3uPlaylistParser.buildXtreamM3uUrl("http://iptv.example:8080/", "alice", "p@ss")
        assertEquals(
            "http://iptv.example:8080/get.php?username=alice&password=p%40ss&type=m3u_plus&output=m3u8",
            url,
        )
    }
}
