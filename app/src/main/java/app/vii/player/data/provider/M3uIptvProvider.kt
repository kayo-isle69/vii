package app.vii.player.data.provider

import app.vii.player.data.local.SecurityUtils
import app.vii.player.data.model.Episode
import app.vii.player.data.model.MediaItem
import app.vii.player.data.model.MediaType
import app.vii.player.data.model.StreamSource
import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import java.io.ByteArrayOutputStream
import java.net.URI

data class M3uEntry(
    val id: String,
    val title: String,
    val group: String,
    val logoUrl: String?,
    val streamUrl: String,
)

/**
 * Pure parser for standard extended M3U / M3U8 playlists (#EXTM3U / #EXTINF).
 * Rejects unsafe schemes (file://, javascript:) and restricted loopback/metadata URLs.
 */
object M3uPlaylistParser {
    private val attrRegex = Regex("""([a-zA-Z0-9_-]+)="([^"]*)"""")

    fun parse(
        rawContent: String,
        providerId: String,
        allowedPrivateHosts: Set<String> = emptySet(),
        maxEntries: Int = 500,
    ): List<M3uEntry> {
        val entries = mutableListOf<M3uEntry>()
        var pendingTitle: String? = null
        var pendingGroup = "IPTV"
        var pendingLogo: String? = null

        for (rawLine in rawContent.lineSequence()) {
            if (entries.size >= maxEntries) break
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                val attrs = attrRegex.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                pendingGroup = attrs["group-title"]?.takeIf { it.isNotBlank() } ?: "IPTV"
                pendingLogo = attrs["tvg-logo"]?.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
                val displayName = line.substringAfterLast(",", "").trim()
                pendingTitle = displayName.ifBlank { attrs["tvg-name"].orEmpty() }.ifBlank { "Channel ${entries.size + 1}" }
            } else if (!line.startsWith("#")) {
                if (isSafePlaylistStreamUrl(line, allowedPrivateHosts)) {
                    val title = pendingTitle ?: "Stream ${entries.size + 1}"
                    entries += M3uEntry(
                        id = "$providerId:${entries.size}:${line.hashCode()}",
                        title = title,
                        group = pendingGroup,
                        logoUrl = pendingLogo,
                        streamUrl = line,
                    )
                }
                pendingTitle = null
                pendingGroup = "IPTV"
                pendingLogo = null
            }
        }
        return entries
    }

    /** Fast zero-DNS URL safety check for bulk M3U parsing (full DNS guard still runs at fetch time). */
    private fun isSafePlaylistStreamUrl(raw: String, allowedPrivateHosts: Set<String>): Boolean {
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
 * and authorized paid IPTV M3U URLs). Never ships with hardcoded URLs.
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

    private suspend fun loadEntries(): List<M3uEntry> {
        val now = System.currentTimeMillis()
        if (cachedEntries.isNotEmpty() && now - cachedAtMs < CACHE_TTL_MS) {
            return cachedEntries
        }
        val host = runCatching { URI(playlistUrl).host }.getOrNull().orEmpty()
        val allowed = if (host.isNotBlank()) setOf(host) else emptySet()
        if (!SecurityUtils.isSafeOutboundUrl(playlistUrl, allowedPrivateHosts = allowed)) {
            return emptyList()
        }

        val text = runCatching {
            http.prepareGet(playlistUrl).execute { resp ->
                readBoundedText(resp.bodyAsChannel(), MAX_PLAYLIST_BYTES)
            }
        }.getOrNull() ?: return cachedEntries

        val parsed = M3uPlaylistParser.parse(text, providerId = id, allowedPrivateHosts = allowed)
        cachedEntries = parsed
        cachedAtMs = now
        return parsed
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
        synopsis = "Stream from user playlist \"$name\" ($group).",
        posterUrl = logoUrl,
        backdropUrl = logoUrl,
        providerId = providerId,
    )

    private suspend fun readBoundedText(channel: ByteReadChannel, maxBytes: Int): String? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (!channel.isClosedForRead) {
            val read = channel.readAvailable(buf, 0, buf.size)
            if (read <= 0) break
            total += read
            if (total > maxBytes) break
            out.write(buf, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    companion object {
        private const val CACHE_TTL_MS = 10 * 60 * 1000L
        private const val MAX_PLAYLIST_BYTES = 4 * 1024 * 1024
    }
}
