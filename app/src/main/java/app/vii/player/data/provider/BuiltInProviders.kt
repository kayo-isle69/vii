package app.vii.player.data.provider

import app.vii.player.data.local.SecurityUtils
import app.vii.player.data.model.Episode
import app.vii.player.data.model.ExternalIds
import app.vii.player.data.model.MediaItem
import app.vii.player.data.model.MediaType
import app.vii.player.data.model.StreamSource
import app.vii.player.data.model.SubtitleFormat
import app.vii.player.data.model.SubtitleTrack
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.Serializable

/**
 * Pre-enabled legal/open provider backed by Blender Studio Creative Commons open films.
 * Guarantees immediate, high-bitrate 24/7 playback on first launch with zero setup.
 */
class BlenderOpenFilmsProvider : MediaProvider {
    override val id: String = "builtin:blender"
    override val name: String = "Open Cinema (Creative Commons)"
    override val supportsCatalog: Boolean = true

    private val catalog: List<Pair<MediaItem, List<StreamSource>>> = listOf(
        MediaItem(
            id = "open:sintel",
            title = "Sintel",
            type = MediaType.ANIME,
            year = 2010,
            genres = listOf("Fantasy", "Adventure", "Animation"),
            synopsis = "A lone wanderer searches a frozen world for Scales, the baby dragon she rescued and lost.",
            posterUrl = "https://images.metahub.space/poster/medium/tt1727587/img",
            backdropUrl = "https://images.metahub.space/background/medium/tt1727587/img",
            rating = 7.5,
            externalIds = ExternalIds(imdbId = "tt1727587"),
            providerId = id,
        ) to listOf(
            StreamSource(
                id = "open:sintel:1080",
                providerId = id,
                providerName = name,
                title = "Open Cinema · 1080p MP4 (CC-BY)",
                url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
                qualityHeight = 1080,
                audioLanguage = "en",
                mimeType = "video/mp4",
            ),
        ),
        MediaItem(
            id = "open:tears-of-steel",
            title = "Tears of Steel",
            type = MediaType.MOVIE,
            year = 2012,
            genres = listOf("Sci-Fi", "Action"),
            synopsis = "In a dystopian Amsterdam, a group of scientists and warriors gather at the Oude Kerk to stage a crucial event from the past.",
            posterUrl = "https://images.metahub.space/poster/medium/tt2285752/img",
            backdropUrl = "https://images.metahub.space/background/medium/tt2285752/img",
            rating = 6.9,
            externalIds = ExternalIds(imdbId = "tt2285752"),
            providerId = id,
        ) to listOf(
            StreamSource(
                id = "open:tos:1080",
                providerId = id,
                providerName = name,
                title = "Open Cinema · 1080p MP4 (CC-BY)",
                url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
                qualityHeight = 1080,
                audioLanguage = "en",
                mimeType = "video/mp4",
            ),
        ),
        MediaItem(
            id = "open:big-buck-bunny",
            title = "Big Buck Bunny",
            type = MediaType.ANIME,
            year = 2008,
            genres = listOf("Comedy", "Animation"),
            synopsis = "A gentle forest rabbit turns the tables on three mischievous rodents after they ruin a quiet morning.",
            posterUrl = "https://images.metahub.space/poster/medium/tt1254207/img",
            backdropUrl = "https://images.metahub.space/background/medium/tt1254207/img",
            rating = 7.2,
            externalIds = ExternalIds(imdbId = "tt1254207"),
            providerId = id,
        ) to listOf(
            StreamSource(
                id = "open:bbb:1080",
                providerId = id,
                providerName = name,
                title = "Open Cinema · 1080p MP4 (CC-BY)",
                url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                qualityHeight = 1080,
                audioLanguage = "en",
                mimeType = "video/mp4",
            ),
        ),
        MediaItem(
            id = "open:elephants-dream",
            title = "Elephants Dream",
            type = MediaType.ANIME,
            year = 2006,
            genres = listOf("Sci-Fi", "Animation"),
            synopsis = "Two travelers explore the surreal interior of an endless mechanical world while questioning what is real.",
            posterUrl = "https://images.metahub.space/poster/medium/tt0807840/img",
            backdropUrl = "https://images.metahub.space/background/medium/tt0807840/img",
            rating = 6.7,
            externalIds = ExternalIds(imdbId = "tt0807840"),
            providerId = id,
        ) to listOf(
            StreamSource(
                id = "open:ed:1080",
                providerId = id,
                providerName = name,
                title = "Open Cinema · 1080p MP4 (CC-BY)",
                url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
                qualityHeight = 1080,
                audioLanguage = "en",
                mimeType = "video/mp4",
            ),
        ),
    )

    override suspend fun getFeaturedCatalog(limit: Int): List<MediaItem> =
        catalog.map { it.first }.take(limit)

    override suspend fun search(query: String, limit: Int): List<MediaItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return catalog.map { it.first }
            .filter { it.title.lowercase().contains(q) || it.genres.any { g -> g.lowercase().contains(q) } }
            .take(limit)
    }

    override suspend fun resolveStreams(item: MediaItem, episode: Episode?): List<StreamSource> =
        catalog.firstOrNull { (m, _) ->
            m.id == item.id || m.title.equals(item.title, ignoreCase = true)
        }?.second.orEmpty()
}

/**
 * Pre-enabled legal/open provider backed by the Internet Archive public-domain film & animation collections.
 */
class InternetArchiveProvider(private val http: HttpClient) : MediaProvider {
    override val id: String = "builtin:archive"
    override val name: String = "Internet Archive (Public Domain)"
    override val supportsCatalog: Boolean = true

    override suspend fun getFeaturedCatalog(limit: Int): List<MediaItem> =
        runArchiveQuery("collection:(feature_films OR classic_cartoons) AND mediatype:movies", limit)

    override suspend fun search(query: String, limit: Int): List<MediaItem> {
        val safe = query.replace(Regex("[^a-zA-Z0-9\\s-]"), " ").trim()
        if (safe.isEmpty()) return emptyList()
        return runArchiveQuery("title:($safe) AND mediatype:movies", limit)
    }

    override suspend fun resolveStreams(item: MediaItem, episode: Episode?): List<StreamSource> {
        val archiveId = item.externalIds.archiveId ?: run {
            // Precision lookup across official aliases with strict >=0.90 title + duration verification.
            val searchTerms = (listOf(item.title) + item.alternateTitles).distinct().take(2)
            val hits = searchTerms.flatMap { q -> search(q, limit = 4) }.distinctBy { it.id }
            val matched = PrecisionMediaMatcher.findBestMatch(
                item = item,
                candidates = hits.map { h ->
                    MatchCandidate(value = h, title = h.title, year = h.year)
                },
                minScore = 0.90,
            )
            matched?.externalIds?.archiveId
        } ?: return emptyList()

        val meta = runCatching {
            http.get("https://archive.org/metadata/${archiveId.encodeURLPathPart()}").body<ArchiveMetadata>()
        }.getOrNull() ?: return emptyList()

        val subtitleTracks = meta.files.orEmpty()
            .filter { it.name.endsWith(".srt", ignoreCase = true) || it.name.endsWith(".vtt", ignoreCase = true) }
            .mapIndexed { idx, f ->
                SubtitleTrack(
                    id = "archive:$archiveId:sub:$idx",
                    label = f.name,
                    language = "en",
                    url = "https://archive.org/download/${archiveId.encodeURLPathPart()}/${f.name.encodeURLPathPart()}",
                    format = if (f.name.endsWith(".vtt", true)) SubtitleFormat.VTT else SubtitleFormat.SRT,
                )
            }

        return meta.files.orEmpty()
            .filter { f ->
                f.name.endsWith(".mp4", ignoreCase = true) || f.name.endsWith(".mkv", ignoreCase = true)
            }
            .filter { f ->
                val lenSec = parseArchiveLengthSeconds(f.length)
                PrecisionMediaMatcher.isDurationAcceptable(
                    expectedSeconds = item.expectedDurationSeconds,
                    candidateSeconds = lenSec,
                    minValidClipSeconds = 300,
                )
            }
            .sortedByDescending { it.height?.toIntOrNull() ?: 480 }
            .take(3)
            .mapIndexed { idx, f ->
                val height = f.height?.toIntOrNull() ?: 720
                StreamSource(
                    id = "archive:$archiveId:$idx",
                    providerId = id,
                    providerName = name,
                    title = "Internet Archive · ${height}p (${f.format ?: "MP4"})",
                    url = "https://archive.org/download/${archiveId.encodeURLPathPart()}/${f.name.encodeURLPathPart()}",
                    qualityHeight = height,
                    audioLanguage = "en",
                    subtitles = subtitleTracks,
                    mimeType = if (f.name.endsWith(".mkv", true)) "video/x-matroska" else "video/mp4",
                )
            }
    }

    private fun parseArchiveLengthSeconds(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        raw.toDoubleOrNull()?.let { return it.toInt() }
        val parts = raw.split(":").mapNotNull { it.toDoubleOrNull()?.toInt() }
        return when (parts.size) {
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            2 -> parts[0] * 60 + parts[1]
            else -> null
        }
    }

    private suspend fun runArchiveQuery(q: String, limit: Int): List<MediaItem> {
        val resp = runCatching {
            http.get("https://archive.org/advancedsearch.php") {
                parameter("q", q)
                parameter("fl[]", "identifier")
                parameter("fl[]", "title")
                parameter("fl[]", "year")
                parameter("fl[]", "description")
                parameter("sort[]", "downloads desc")
                parameter("rows", limit)
                parameter("output", "json")
            }.body<ArchiveSearchResponse>()
        }.getOrNull() ?: return emptyList()

        return resp.response?.docs.orEmpty().mapNotNull { doc ->
            val identifier = doc.identifier ?: return@mapNotNull null
            val poster = "https://archive.org/services/img/$identifier"
            MediaItem(
                id = "archive:$identifier",
                title = doc.title ?: identifier,
                type = MediaType.MOVIE,
                year = doc.year?.toString()?.take(4)?.toIntOrNull(),
                genres = listOf("Public Domain", "Classic"),
                synopsis = doc.description?.take(240).orEmpty(),
                posterUrl = poster,
                backdropUrl = poster,
                externalIds = ExternalIds(archiveId = identifier),
                providerId = id,
            )
        }
    }

    @Serializable
    private data class ArchiveSearchResponse(val response: ArchiveDocsWrapper? = null)

    @Serializable
    private data class ArchiveDocsWrapper(val docs: List<ArchiveDoc> = emptyList())

    @Serializable
    private data class ArchiveDoc(
        val identifier: String? = null,
        val title: String? = null,
        val year: String? = null,
        val description: String? = null,
    )

    @Serializable
    private data class ArchiveMetadata(val files: List<ArchiveFile>? = null)

    @Serializable
    private data class ArchiveFile(
        val name: String,
        val format: String? = null,
        val height: String? = null,
        val length: String? = null,
    )
}

/**
 * Built-in connector for a user's personal self-hosted Jellyfin or Emby server.
 */
class JellyfinProvider(
    override val id: String,
    override val name: String,
    private val serverUrl: String,
    private val apiKey: String,
    private val http: HttpClient,
) : MediaProvider {
    override val supportsCatalog: Boolean = true
    private val base = serverUrl.trimEnd('/')

    override suspend fun search(query: String, limit: Int): List<MediaItem> {
        if (query.isBlank() || apiKey.isBlank()) return emptyList()
        val resp = runCatching {
            http.get("$base/Items") {
                header("X-Emby-Token", apiKey)
                parameter("searchTerm", query)
                parameter("Recursive", "true")
                parameter("IncludeItemTypes", "Movie,Series")
                parameter("Limit", limit)
            }.body<JellyfinItemsResponse>()
        }.getOrNull() ?: return emptyList()

        return resp.Items.map { entry ->
            val type = if (entry.Type.equals("Series", true)) MediaType.SERIES else MediaType.MOVIE
            MediaItem(
                id = "jellyfin:${entry.Id}",
                title = entry.Name,
                type = type,
                year = entry.ProductionYear,
                synopsis = entry.Overview.orEmpty(),
                posterUrl = "$base/Items/${entry.Id}/Images/Primary",
                backdropUrl = "$base/Items/${entry.Id}/Images/Backdrop",
                externalIds = ExternalIds(jellyfinId = entry.Id),
                providerId = id,
            )
        }
    }

    override suspend fun resolveStreams(item: MediaItem, episode: Episode?): List<StreamSource> {
        val jfId = item.externalIds.jellyfinId ?: return emptyList()
        val streamUrl = "$base/Videos/$jfId/stream?static=true"
        // Allow user-configured local host via explicit private-host exemption.
        val host = runCatching { java.net.URI(base).host }.getOrNull().orEmpty()
        if (!SecurityUtils.isSafeOutboundUrl(streamUrl, allowedPrivateHosts = setOf(host))) {
            return emptyList()
        }
        return listOf(
            StreamSource(
                id = "jellyfin:$jfId:direct",
                providerId = id,
                providerName = name,
                title = "$name · Direct Play",
                url = streamUrl,
                qualityHeight = 1080,
                headers = mapOf("X-Emby-Token" to apiKey),
            ),
        )
    }

    @Serializable
    private data class JellyfinItemsResponse(val Items: List<JellyfinItem> = emptyList())

    @Serializable
    private data class JellyfinItem(
        val Id: String,
        val Name: String,
        val Type: String? = null,
        val ProductionYear: Int? = null,
        val Overview: String? = null,
    )
}
