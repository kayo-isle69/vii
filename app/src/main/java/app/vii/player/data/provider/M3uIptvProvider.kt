package app.vii.player.data.provider

import app.vii.player.data.local.SecurityUtils
import app.vii.player.data.model.Episode
import app.vii.player.data.model.MediaItem
import app.vii.player.data.model.MediaType
import app.vii.player.data.model.StreamSource
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.encodeURLParameter
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readUTF8Line
import java.net.URI

data class M3uEntry(
    val id: String,
    val title: String,
    val group: String,
    val logoUrl: String?,
    val streamUrl: String,
)

/**
 * Streaming parser for standard extended M3U / M3U8 playlists (#EXTM3U / #EXTINF).
 * Validates every URL with a fast O(1) syntax/SSRF check and stops reading as soon
 * as [maxEntries] or [maxBytes] is reached so huge paid IPTV lists load quickly on TV.
 */
object M3uPlaylistParser {
    private val attrRegex = Regex("""([a-zA-Z0-9_-]+)="([^"]*)"""")

    fun parse(
        rawContent: String,
        providerId: String,
        allowedPrivateHosts: Set<String> = emptySet(),
        maxEntries: Int = 800,
    ): List<M3uEntry> {
        val entries = mutableListOf<M3uEntry>()
        val state = ParseState()
        for (rawLine in rawContent.lineSequence()) {
            if (entries.size >= maxEntries) break
            feedLine(rawLine, providerId, allowedPrivateHosts, entries, state)
        }
        return entries
    }

    suspend fun parseStreaming(
        channel: ByteReadChannel,
        providerId: String,
        allowedPrivateHosts: Set<String> = emptySet(),
        maxEntries: Int = 800,
        maxBytes: Int = 8 * 1024 * 1024,
    ): List<M3uEntry> {
        val entries = mutableListOf<M3uEntry>()
        val state = ParseState()
        var totalBytes = 0
        while (!channel.isClosedForRead && entries.size < maxEntries && totalBytes < maxBytes) {
            val line = channel.readUTF8Line(limit = 16_384) ?: break
            totalBytes += line.length + 1
            feedLine(line, providerId, allowedPrivateHosts, entries, state)
        }
        return entries
    }

    fun buildXtreamM3uUrl(serverUrl: String, username: String, password: String): String {
        val base = serverUrl.trim().trimEnd('/')
        val u = username.trim().encodeURLParameter()
        val p = password.trim().encodeURLParameter()
        return "$base/get.php?username=$u&password=$p&type=m3u_plus&output=m3u8"
    }

    private class ParseState(
        var pendingTitle: String? = null,
        var pendingGroup: String = "IPTV",
        var pendingLogo: String? = null,
    )

    private fun feedLine(
        rawLine: String,
        providerId: String,
        allowedPrivateHosts: Set<String>,
        entries: MutableList<M3uEntry>,
        state: ParseState,
    ) {
        val line = rawLine.trim().removePrefix("\uFEFF")
        if (line.isEmpty()) return

        if (line.startsWith("#EXTINF:", ignoreCase = true)) {
            val attrs = attrRegex.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
            state.pendingGroup = attrs["group-title"]?.takeIf { it.isNotBlank() } ?: "IPTV"
            state.pendingLogo = attrs["tvg-logo"]?.takeIf {
                it.startsWith("https://", true) || it.startsWith("http://", true)
            }
            val displayName = line.substringAfterLast(",", "").trim()
            state.pendingTitle = displayName
                .ifBlank { attrs["tvg-name"].orEmpty() }
                .ifBlank { "Channel ${entries.size + 1}" }
        } else if (!line.startsWith("#")) {
            if (isSafePlaylistStreamUrl(line, allowedPrivateHosts)) {
                val title = state.pendingTitle ?: "Stream ${entries.size + 1}"
                entries += M3uEntry(
                    id = "$providerId:${entries.size}:${line.hashCode()}",
                    title = title,
                    group = state.pendingGroup,
                    logoUrl = state.pendingLogo,
                    streamUrl = line,
                )
            }
            state.pendingTitle = null
            state.pendingGroup = "IPTV"
            state.pendingLogo = null
        }
    }

    /** Fast zero-DNS URL safety check for bulk M3U parsing. */
    internal fun isSafePlaylistStreamUrl(raw: String, allowedPrivateHosts: Set<String>): Boolean {
        val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "http" && scheme != "https") return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        if (host.isEmpty()) return false
        if (host in allowedPrivateHosts.map { it.lowercase() }) return true
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) return false
        if (host.startsWith("127.") || host.startsWith("169.254.") || host.startsWith("0.") || host == "::1") return false
        return true
    }
}

/**
 * User-configured M3U / M3U8 playlist provider (supports legal FTA lists, personal servers,
 * and authorized paid IPTV / Xtream subscriptions). Never ships with hardcoded URLs.
 */
class M3uIptvProvider(
    override val id: String,
    override val name: String,
    private val playlistUrl: String,
    private val http: HttpClient,
) : MediaProvider {
    override val supportsCatalog: Boolean = true

    @Volatile
    private var cachedEntries: List<M3uEntry> = emptyList()
    @Volatile
    private var cachedAtMs: Long = 0L

    suspend fun verifyAndLoad(): Result<Int> {
        val host = runCatching { URI(playlistUrl).host }.getOrNull().orEmpty()
        val allowed = if (host.isNotBlank()) setOf(host) else emptySet()
        if (!SecurityUtils.isSafeOutboundUrl(playlistUrl, allowedPrivateHosts = allowed)) {
            return Result.failure(IllegalArgumentException("Playlist URL host is blocked or unreachable."))
        }
        return runCatching {
            http.prepareGet(playlistUrl) {
                header(HttpHeaders.Accept, "*/*")
            }.execute { resp ->
                if (resp.status.value !in 200..299) {
                    error("Server returned HTTP ${resp.status.value}. Check your playlist URL or credentials.")
                }
                val parsed = M3uPlaylistParser.parseStreaming(
                    channel = resp.bodyAsChannel(),
                    providerId = id,
                    allowedPrivateHosts = allowed,
                )
                if (parsed.isEmpty()) {
                    error("Connected (HTTP ${resp.status.value}), but found 0 playable #EXTINF streams in this URL.")
                }
                cachedEntries = parsed
                cachedAtMs = System.currentTimeMillis()
                parsed.size
            }
        }
    }

    private suspend fun loadEntries(): List<M3uEntry> {
        val now = System.currentTimeMillis()
        if (cachedEntries.isNotEmpty() && now - cachedAtMs < CACHE_TTL_MS) {
            return cachedEntries
        }
        verifyAndLoad()
        return cachedEntries
    }

    override suspend fun getFeaturedCatalog(limit: Int): List<MediaItem> =
        loadEntries().take(limit).map { it.toMediaItem(id) }

    override suspend fun search(query: String, limit: Int): List<MediaItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return loadEntries()
            .filter { it.title.lowercase().contains(q) || it.group.lowercase().contains(q) }
            .take(limit)
            .map { it.toMediaItem(id) }
    }

    override suspend fun resolveStreams(item: MediaItem, episode: Episode?): List<StreamSource> {
        val entries = loadEntries()
        val match = entries.firstOrNull { it.id == item.id }
            ?: entries.firstOrNull { it.title.equals(item.title, ignoreCase = true) }
            ?: return emptyList()

        return listOf(
            StreamSource(
                id = "${match.id}:live",
                providerId = id,
                providerName = name,
                title = "$name · ${match.title}",
                url = match.streamUrl,
                qualityHeight = 1080,
                audioLanguage = "und",
            ),
        )
    }

    private fun M3uEntry.toMediaItem(providerId: String): MediaItem = MediaItem(
        id = id,
        title = title,
        type = MediaType.SERIES,
        genres = listOf(group, "IPTV"),
        synopsis = "Channel from \"$name\" ($group).",
        posterUrl = logoUrl,
        backdropUrl = logoUrl,
        providerId = providerId,
    )

    companion object {
        private const val CACHE_TTL_MS = 10 * 60 * 1000L
    }
}
