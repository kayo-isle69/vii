package app.vii.player

import app.vii.player.data.proxy.HlsPlaylistRewriter
import org.junit.Assert.assertTrue
import org.junit.Test

class HlsRewriterTest {

    @Test
    fun rewritesRelativeSegmentsAndKeyUris() {
        val manifest = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-KEY:METHOD=AES-128,URI="keys/enc.key"
            #EXTINF:6.0,
            seg_001.ts
            #EXTINF:6.0,
            https://cdn.example.org/video/seg_002.ts
        """.trimIndent()

        val out = HlsPlaylistRewriter.rewrite(
            manifest = manifest,
            baseUrl = "https://cdn.example.org/video/master.m3u8",
            proxyPrefix = "http://127.0.0.1:4444/proxy/tok/id?u=",
        )

        assertTrue(out.contains("""URI="http://127.0.0.1:4444/proxy/tok/id?u=https%3A%2F%2Fcdn.example.org%2Fvideo%2Fkeys%2Fenc.key""""))
        assertTrue(out.contains("http://127.0.0.1:4444/proxy/tok/id?u=https%3A%2F%2Fcdn.example.org%2Fvideo%2Fseg_001.ts"))
        assertTrue(out.contains("http://127.0.0.1:4444/proxy/tok/id?u=https%3A%2F%2Fcdn.example.org%2Fvideo%2Fseg_002.ts"))
    }
}
