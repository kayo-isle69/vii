package app.vii.player.data.proxy

import app.vii.player.data.local.SecurityUtils
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.header
import io.ktor.server.response.respondBytesWriter
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.copyAndClose
import io.ktor.utils.io.readAvailable
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Embedded loopback-only (127.0.0.1) Ktor HTTP adapter inside the APK.
 * Rewrites HLS (.m3u8) segment playlists and propagates sanitized stream headers
 * without requiring any external server app.
 */
class LocalStreamProxy(
    private val httpClient: HttpClient,
    private val allowedPrivateHostsProvider: () -> Set<String> = { emptySet() },
) {
    private val sessionToken: String = SecurityUtils.generateSessionToken()
    private val routeTable = ConcurrentHashMap<String, ProxyTarget>()
    private var server: EmbeddedServer<*, *>? = null
    private var boundPort: Int = 0

    data class ProxyTarget(
        val url: String,
        val headers: Map<String, String>,
    )

    suspend fun start() {
        if (server != null) return
        val instance = embeddedServer(CIO, host = "127.0.0.1", port = 0) {
            routing {
                get("/proxy/{token}/{targetId}/{fileName?}") {
                    val token = call.parameters["token"]
                    val targetId = call.parameters["targetId"]
                    if (!SecurityUtils.constantTimeEquals(token, sessionToken) || targetId == null) {
                        call.respondText("Unauthorized", status = HttpStatusCode.Unauthorized)
                        return@get
                    }
                    val target = routeTable[targetId]
                    if (target == null) {
                        call.respondText("Stream not registered", status = HttpStatusCode.NotFound)
                        return@get
                    }
                    val overrideUrl = call.request.queryParameters["u"] ?: target.url
                    if (!SecurityUtils.isSafeOutboundUrl(overrideUrl, allowedPrivateHostsProvider())) {
                        call.respondText("Blocked target URL", status = HttpStatusCode.Forbidden)
                        return@get
                    }

                    val rangeHeader = call.request.headers[HttpHeaders.Range]
                    val safeHeaders = SecurityUtils.sanitizeProxyHeaders(target.headers)

                    runCatching {
                        httpClient.prepareGet(overrideUrl) {
                            safeHeaders.forEach { (k, v) -> header(k, v) }
                            if (rangeHeader != null) header(HttpHeaders.Range, rangeHeader)
                        }.execute { upstream ->
                            val contentType = upstream.headers[HttpHeaders.ContentType].orEmpty()
                            val isPlaylist = overrideUrl.contains(".m3u8", ignoreCase = true) ||
                                contentType.contains("mpegurl", ignoreCase = true)

                            if (isPlaylist) {
                                val rawManifest = readBoundedUtf8(upstream.bodyAsChannel(), MAX_MANIFEST_BYTES)
                                if (rawManifest == null) {
                                    call.respondText("Manifest too large", status = HttpStatusCode.PayloadTooLarge)
                                    return@execute
                                }
                                val rewritten = HlsPlaylistRewriter.rewrite(
                                    manifest = rawManifest,
                                    baseUrl = overrideUrl,
                                    proxyPrefix = "http://127.0.0.1:$boundPort/proxy/$sessionToken/$targetId/seg?u=",
                                )
                                call.respondText(
                                    text = rewritten,
                                    contentType = ContentType.parse("application/vnd.apple.mpegurl"),
                                    status = upstream.status,
                                )
                            } else {
                                upstream.headers[HttpHeaders.ContentRange]?.let {
                                    call.response.header(HttpHeaders.ContentRange, it)
                                }
                                upstream.headers[HttpHeaders.AcceptRanges]?.let {
                                    call.response.header(HttpHeaders.AcceptRanges, it)
                                }
                                val ct = runCatching { ContentType.parse(contentType) }
                                    .getOrDefault(ContentType.Application.OctetStream)
                                call.respondBytesWriter(contentType = ct, status = upstream.status) {
                                    upstream.bodyAsChannel().copyAndClose(this)
                                }
                            }
                        }
                    }.onFailure {
                        call.respondText("Upstream unavailable", status = HttpStatusCode.BadGateway)
                    }
                }
            }
        }
        instance.start(wait = false)
        boundPort = instance.engine.resolvedConnectors().first().port
        server = instance
    }

    fun registerStream(url: String, headers: Map<String, String>): String {
        if (headers.isEmpty() && !url.contains(".m3u8", ignoreCase = true)) {
            return url
        }
        if (server == null || boundPort == 0) return url
        val id = SecurityUtils.generateSessionToken(12)
        routeTable[id] = ProxyTarget(url = url, headers = SecurityUtils.sanitizeProxyHeaders(headers))
        // Evict oldest entries if map grows beyond 64 active stream registrations.
        if (routeTable.size > 64) {
            routeTable.keys.firstOrNull()?.let(routeTable::remove)
        }
        val suffix = when {
            url.contains(".m3u8", ignoreCase = true) -> "master.m3u8"
            url.contains(".mpd", ignoreCase = true) -> "manifest.mpd"
            else -> "stream"
        }
        return "http://127.0.0.1:$boundPort/proxy/$sessionToken/$id/$suffix"
    }

    fun stop() {
        server?.stop(200, 500)
        server = null
        boundPort = 0
        routeTable.clear()
    }

    private suspend fun readBoundedUtf8(channel: ByteReadChannel, maxBytes: Int): String? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (!channel.isClosedForRead) {
            val read = channel.readAvailable(buf, 0, buf.size)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buf, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    companion object {
        private const val MAX_MANIFEST_BYTES = 2 * 1024 * 1024
    }
}

object HlsPlaylistRewriter {
    private val uriAttrRegex = Regex("""URI="([^"]+)"""")

    fun rewrite(manifest: String, baseUrl: String, proxyPrefix: String): String {
        val baseUri = runCatching { URI(baseUrl) }.getOrNull() ?: return manifest
        return manifest.lineSequence().joinToString("\n") { line ->
            val trimmed = line.trim()
            when {
                trimmed.isEmpty() -> line
                trimmed.startsWith("#") -> {
                    uriAttrRegex.replace(line) { match ->
                        val resolved = resolveUrl(baseUri, match.groupValues[1])
                        """URI="${proxyPrefix}${encodeQuery(resolved)}""""
                    }
                }
                else -> {
                    val resolved = resolveUrl(baseUri, trimmed)
                    "${proxyPrefix}${encodeQuery(resolved)}"
                }
            }
        }
    }

    private fun encodeQuery(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())

    private fun resolveUrl(base: URI, ref: String): String =
        runCatching { base.resolve(ref).toString() }.getOrDefault(ref)
}
