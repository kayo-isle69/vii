package app.vii.player

import app.vii.player.data.provider.XtreamCodesProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XtreamCodesProviderTest {

    @Test
    fun parsesMultiSeasonXtreamSeriesEpisodes() {
        val sampleJson = """
            {
              "1": [
                {
                  "id": "9001",
                  "episode_num": 1,
                  "title": "Pilot",
                  "container_extension": "mkv",
                  "season": 1,
                  "info": { "movie_image": "https://cdn.example/ep1.jpg", "plot": "First episode." }
                }
              ],
              "2": [
                {
                  "id": "9012",
                  "episode_num": 1,
                  "title": "Return",
                  "container_extension": "mp4",
                  "season": 2
                }
              ]
            }
        """.trimIndent()

        val provider = XtreamCodesProvider(
            id = "xtream:demo",
            name = "Home IPTV",
            serverUrl = "http://iptv.example:8080",
            username = "u",
            password = "p",
            http = HttpClient(OkHttp),
        )
        val parsed = provider.parseSeriesEpisodes(Json.parseToJsonElement(sampleJson), "55")
        assertEquals(setOf(1, 2), parsed.keys)
        assertEquals("xtream:demo:ep:9001:mkv", parsed[1]?.first()?.id)
        assertEquals("Pilot", parsed[1]?.first()?.title)
        assertEquals("xtream:demo:ep:9012:mp4", parsed[2]?.first()?.id)
    }

    @Test
    fun buildsHlsAndTsFailoverUrlsForLiveChannels() {
        val sources = XtreamCodesProvider.buildLiveFailoverSources(
            base = "http://iptv.example:8080",
            encodedUser = "alice",
            encodedPass = "secret",
            streamId = "442",
            channelTitle = "Cinema HD",
            providerId = "xtream:1",
            providerName = "Home IPTV",
        )
        assertEquals(2, sources.size)
        assertTrue(sources[0].url.endsWith("/live/alice/secret/442.m3u8"))
        assertTrue(sources[1].url.endsWith("/live/alice/secret/442.ts"))
    }

    @Test
    fun normalizesRegionTagsOutOfIptvTitles() {
        assertEquals("naruto shippuden", XtreamCodesProvider.normalizeTitle("[EN] Naruto Shippuden (2007)"))
    }
}
