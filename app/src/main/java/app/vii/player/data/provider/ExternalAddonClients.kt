package app.vii.player.data.provider

import app.vii.player.data.local.SecurityUtils
import app.vii.player.data.model.Episode
import app.vii.player.data.model.MediaItem
import app.vii.player.data.model.MediaType
import app.vii.player.data.model.StreamSource
import app.vii.player.data.model.SubtitleFormat
import app.vii.player.data.model.SubtitleTrack
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.serialization.Serializable

/**
 * Standard Stremio Addon Protocol v3 HTTP client (/manifest.json, /stream, /subtitles).
 */
class StremioAddonProvider(
    override val id: String,
    override val name: String,
    manifestUrl: String,
    private val http: HttpClient,
) : MediaProvider {
    private val baseUrl = manifestUrl.removeSuffix("/manifest.json").trimEnd('/')

    override suspend fun resolveStreams(item: MediaItem, episode: Episode?): List<StreamSource> {
        val imdbId = item.externalIds.imdbId ?: return emptyList()
        val typeSegment = if (item.type == MediaType.MOVIE) "movie" else "series"
        val resourceId = if (item.type == MediaType.MOVIE || episode == null) {
            imdbId
        } else {
            "$imdbId:${episode.seasonNumber}:${episode.episodeNumber}"
        }
        val url = "$baseUrl/stream/$typeSegment/$resourceId.json"
        if (!SecurityUtils.isSafeOutboundUrl(url)) return emptyList()

        val resp = runCatching { http.get(url).body<StremioStreamResponse>() }.getOrNull()
            ?: return emptyList()

        return resp.streams.mapIndexedNotNull { index, s ->
            val streamUrl = s.url ?: return@mapIndexedNotNull null
            if (!SecurityUtils.isSafeOutboundUrl(streamUrl)) return@mapIndexedNotNull null
            val label = listOfNotNull(s.name, s.title, s.description).joinToString(" · ")
                .ifBlank { name }
            val quality = extractQualityHeight(label)
            val isDub = label.contains("dub", ignoreCase = true)
            val headers = SecurityUtils.sanitizeProxyHeaders(s.behaviorHints?.proxyHeaders?.request.orEmpty())
            val subs = s.subtitles.orEmpty().mapIndexed { sIdx, sub ->
                SubtitleTrack(
                    id = "$id:sub:$index:$sIdx",
                    label = sub.lang,
                    language = sub.lang,
                    url = sub.url,
                    format = detectSubtitleFormat(sub.url),
                )
            }
            StreamSource(
                id = "$id:$resourceId:$index",
                providerId = id,
                providerName = name,
                title = label,
                url = streamUrl,
                qualityHeight = quality,
                isDub = isDub,
                headers = headers,
                subtitles = subs,
            )
        }
    }

    override suspend fun resolveSubtitles(item: MediaItem, episode: Episode?): List<SubtitleTrack> {
        val imdbId = item.externalIds.imdbId ?: return emptyList()
        val typeSegment = if (item.type == MediaType.MOVIE) "movie" else "series"
        val resourceId = if (item.type == MediaType.MOVIE || episode == null) {
            imdbId
        } else {
            "$imdbId:${episode.seasonNumber}:${episode.episodeNumber}"
        }
        val url = "$baseUrl/subtitles/$typeSegment/$resourceId.json"
        if (!SecurityUtils.isSafeOutboundUrl(url)) return emptyList()

        val resp = runCatching { http.get(url).body<StremioSubtitlesResponse>() }.getOrNull()
            ?: return emptyList()

        return resp.subtitles.mapNotNull { sub ->
            if (!SecurityUtils.isSafeOutboundUrl(sub.url)) return@mapNotNull null
            SubtitleTrack(
                id = "$id:extsub:${sub.id}",
                label = sub.lang.uppercase(),
                language = sub.lang,
                url = sub.url,
                format = detectSubtitleFormat(sub.url),
            )
        }
    }

    @Serializable
    private data class StremioStreamResponse(val streams: List<StremioStream> = emptyList())

    @Serializable
    private data class StremioStream(
        val name: String? = null,
        val title: String? = null,
        val description: String? = null,
        val url: String? = null,
        val behaviorHints: StremioBehaviorHints? = null,
        val subtitles: List<StremioSub>? = null,
    )

    @Serializable
    private data class StremioBehaviorHints(val proxyHeaders: StremioProxyHeaders? = null)

    @Serializable
    private data class StremioProxyHeaders(val request: Map<String, String>? = null)

    @Serializable
    private data class StremioSubtitlesResponse(val subtitles: List<StremioSub> = emptyList())

    @Serializable
    private data class StremioSub(val id: String = "", val url: String, val lang: String = "en")
}

/**
 * Custom vii HTTP JSON Provider Spec v1 client (/manifest.json + /resolve).
 */
class ViiHttpProvider(
    override val id: String,
    override val name: String,
    manifestUrl: String,
    private val http: HttpClient,
) : MediaProvider {
    private val baseUrl = manifestUrl.removeSuffix("/manifest.json").trimEnd('/')

    override suspend fun resolveStreams(item: MediaItem, episode: Episode?): List<StreamSource> {
        val url = "$baseUrl/resolve"
        if (!SecurityUtils.isSafeOutboundUrl(url)) return emptyList()

        val resp = runCatching {
            http.get(url) {
                parameter("id", item.id)
                parameter("title", item.title)
                parameter("type", item.type.name.lowercase())
                item.externalIds.anilistId?.let { parameter("anilistId", it) }
                item.externalIds.imdbId?.let { parameter("imdbId", it) }
                episode?.let {
                    parameter("season", it.seasonNumber)
                    parameter("episode", it.episodeNumber)
                }
            }.body<ViiResolveResponse>()
        }.getOrNull() ?: return emptyList()

        return resp.streams.mapIndexedNotNull { idx, entry ->
            if (!SecurityUtils.isSafeOutboundUrl(entry.url)) return@mapIndexedNotNull null
            StreamSource(
                id = "$id:$idx:${entry.url.hashCode()}",
                providerId = id,
                providerName = name,
                title = entry.label.ifBlank { "$name · ${entry.qualityHeight}p" },
                url = entry.url,
                qualityHeight = entry.qualityHeight,
                audioLanguage = entry.audioLanguage,
                isDub = entry.isDub,
                headers = SecurityUtils.sanitizeProxyHeaders(entry.headers),
                subtitles = entry.subtitles.filter { SecurityUtils.isSafeOutboundUrl(it.url) },
                mimeType = entry.mimeType,
            )
        }
    }

    @Serializable
    private data class ViiResolveResponse(val streams: List<ViiStreamEntry> = emptyList())

    @Serializable
    private data class ViiStreamEntry(
        val label: String = "",
        val url: String,
        val qualityHeight: Int = 1080,
        val audioLanguage: String = "und",
        val isDub: Boolean = false,
        val headers: Map<String, String> = emptyMap(),
        val subtitles: List<SubtitleTrack> = emptyList(),
        val mimeType: String? = null,
    )
}

@Serializable
data class AddonManifestPreview(
    val id: String = "",
    val name: String = "",
    val version: String = "1.0.0",
    val description: String = "",
    val protocol: String? = null, // "vii-v1" or null (Stremio v3)
)

internal fun extractQualityHeight(label: String): Int = when {
    label.contains("2160") || label.contains("4k", true) -> 2160
    label.contains("1080") -> 1080
    label.contains("720") -> 720
    label.contains("480") -> 480
    else -> 1080
}

internal fun detectSubtitleFormat(url: String): SubtitleFormat = when {
    url.contains(".ass", true) -> SubtitleFormat.ASS
    url.contains(".ssa", true) -> SubtitleFormat.SSA
    url.contains(".vtt", true) -> SubtitleFormat.VTT
    else -> SubtitleFormat.SRT
}
