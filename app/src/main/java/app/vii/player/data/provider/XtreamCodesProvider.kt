package app.vii.player.data.provider

import app.vii.player.data.model.Episode
import app.vii.player.data.model.MediaDetails
import app.vii.player.data.model.MediaItem
import app.vii.player.data.model.MediaType
import app.vii.player.data.model.StreamSource
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class XtreamSummary(
    val liveCount: Int,
    val movieCount: Int,
    val seriesCount: Int,
)

/**
 * Native Xtream Codes JSON API (player_api.php) provider for authorized paid IPTV subscriptions.
 * Supports Live TV / Radio, VOD Movies, and multi-season Series with category & title search,
 * plus automatic .m3u8 -> .ts failover on live channels.
 */
class XtreamCodesProvider(
    override val id: String,
    override val name: String,
    serverUrl: String,
    private val username: String,
    private val password: String,
    private val http: HttpClient,
) : MediaProvider {
    override val supportsCatalog: Boolean = true

    private val base = serverUrl.trim().trimEnd('/')
    private val apiUrl = "$base/player_api.php"
    private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    @Volatile private var liveCategories: Map<String, String> = emptyMap()
    @Volatile private var vodCategories: Map<String, String> = emptyMap()
    @Volatile private var seriesCategories: Map<String, String> = emptyMap()

    @Volatile private var cachedLive: List<XtreamLiveStream> = emptyList()
    @Volatile private var cachedMovies: List<XtreamVodStream> = emptyList()
    @Volatile private var cachedSeries: List<XtreamSeriesItem> = emptyList()
    @Volatile private var loadedAtMs: Long = 0L

    suspend fun verifyAndLoad(): Result<XtreamSummary> = runCatching {
        val authJson = http.get(apiUrl) {
            parameter("username", username)
            parameter("password", password)
        }.body<JsonObject>()

        val userInfo = authJson["user_info"]?.jsonObject
            ?: error("Server did not return Xtream player_api.php user_info. Verify the Server URL.")
        val authVal = userInfo["auth"]?.jsonPrimitive?.intOrNull ?: 0
        val status = userInfo["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (authVal != 1 && !status.equals("Active", ignoreCase = true)) {
            error("Xtream login rejected (status: ${status.ifBlank { "unauthorized" }}). Check username and password.")
        }
        refreshCatalogs(force = true)
        XtreamSummary(
            liveCount = cachedLive.size,
            movieCount = cachedMovies.size,
            seriesCount = cachedSeries.size,
        )
    }

    suspend fun refreshCatalogs(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && loadedAtMs > 0L && now - loadedAtMs < CACHE_TTL_MS) return

        supervisorScope {
            val liveCatDef = async { fetchCategories("get_live_categories") }
            val vodCatDef = async { fetchCategories("get_vod_categories") }
            val seriesCatDef = async { fetchCategories("get_series_categories") }

            val liveDef = async { fetchActionList<XtreamLiveStream>("get_live_streams") }
            val vodDef = async { fetchActionList<XtreamVodStream>("get_vod_streams") }
            val seriesDef = async { fetchActionList<XtreamSeriesItem>("get_series") }

            liveCategories = liveCatDef.await()
            vodCategories = vodCatDef.await()
            seriesCategories = seriesCatDef.await()

            cachedLive = liveDef.await()
            cachedMovies = vodDef.await()
            cachedSeries = seriesDef.await()
            loadedAtMs = System.currentTimeMillis()
        }
    }

    suspend fun getGroupedHomeRails(limitPerRail: Int = 24): List<Pair<String, List<MediaItem>>> {
        refreshCatalogs()
        return buildList {
            if (cachedLive.isNotEmpty()) {
                add("Live TV & Radio (${cachedLive.size})" to cachedLive.take(limitPerRail).map { it.toMediaItem() })
            }
            if (cachedMovies.isNotEmpty()) {
                add("IPTV Movies (${cachedMovies.size})" to cachedMovies.take(limitPerRail).map { it.toMediaItem() })
            }
            if (cachedSeries.isNotEmpty()) {
                add("IPTV Series (${cachedSeries.size})" to cachedSeries.take(limitPerRail).map { it.toMediaItem() })
            }
            // Add top populated live & series categories as dedicated rails
            cachedLive.groupBy { liveCategories[it.category_id].orEmpty().ifBlank { "Live TV" } }
                .entries.take(4)
                .forEach { (cat, items) ->
                    if (items.isNotEmpty()) add("Live · $cat" to items.take(limitPerRail).map { it.toMediaItem() })
                }
            cachedSeries.groupBy { seriesCategories[it.category_id].orEmpty().ifBlank { "Series" } }
                .entries.take(4)
                .forEach { (cat, items) ->
                    if (items.isNotEmpty()) add("Series · $cat" to items.take(limitPerRail).map { it.toMediaItem() })
                }
        }
    }

    override suspend fun getFeaturedCatalog(limit: Int): List<MediaItem> {
        refreshCatalogs()
        val mixed = cachedLive.take(limit / 3).map { it.toMediaItem() } +
            cachedMovies.take(limit / 3).map { it.toMediaItem() } +
            cachedSeries.take(limit / 3).map { it.toMediaItem() }
        return mixed.take(limit)
    }

    override suspend fun search(query: String, limit: Int): List<MediaItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        refreshCatalogs()

        val liveHits = cachedLive.asSequence()
            .filter {
                it.name.lowercase().contains(q) ||
                    (liveCategories[it.category_id]?.lowercase()?.contains(q) == true)
            }
            .take(limit)
            .map { it.toMediaItem() }
            .toList()

        val movieHits = cachedMovies.asSequence()
            .filter {
                it.name.lowercase().contains(q) ||
                    (vodCategories[it.category_id]?.lowercase()?.contains(q) == true)
            }
            .take(limit)
            .map { it.toMediaItem() }
            .toList()

        val seriesHits = cachedSeries.asSequence()
            .filter {
                it.name.lowercase().contains(q) ||
                    (seriesCategories[it.category_id]?.lowercase()?.contains(q) == true) ||
                    (it.genre?.lowercase()?.contains(q) == true)
            }
            .take(limit)
            .map { it.toMediaItem() }
            .toList()

        return (seriesHits + movieHits + liveHits).take(limit * 2)
    }

    suspend fun getSeriesDetails(item: MediaItem): MediaDetails? {
        if (!item.id.startsWith("$id:series:")) return null
        val seriesId = item.id.removePrefix("$id:series:")
        val root = runCatching {
            http.get(apiUrl) {
                parameter("username", username)
                parameter("password", password)
                parameter("action", "get_series_info")
                parameter("series_id", seriesId)
            }.body<JsonObject>()
        }.getOrNull() ?: return null

        val episodesMap = parseSeriesEpisodes(root["episodes"], seriesId)
        if (episodesMap.isEmpty()) return null
        return MediaDetails(
            item = item,
            seasons = episodesMap.keys.sorted(),
            episodesBySeason = episodesMap,
        )
    }

    override suspend fun resolveStreams(item: MediaItem, episode: Episode?): List<StreamSource> {
        val u = username.encodeURLPathPart()
        val p = password.encodeURLPathPart()

        // 1. Direct Xtream Series Episode (id = "$id:ep:<episodeId>:<ext>")
        if (episode != null && episode.id.startsWith("$id:ep:")) {
            val parts = episode.id.removePrefix("$id:ep:").split(":")
            val epId = parts.getOrNull(0) ?: return emptyList()
            val ext = parts.getOrNull(1)?.ifBlank { "mp4" } ?: "mp4"
            return listOf(
                StreamSource(
                    id = "$id:series_ep:$epId",
                    providerId = id,
                    providerName = name,
                    title = "$name · S${episode.seasonNumber}E${episode.episodeNumber} (${ext.uppercase()})",
                    url = "$base/series/$u/$p/$epId.$ext",
                    qualityHeight = 1080,
                ),
            )
        }

        // 2. Direct Xtream Live TV / Radio channel
        if (item.id.startsWith("$id:live:")) {
            val streamId = item.id.removePrefix("$id:live:")
            return buildLiveFailoverSources(base, u, p, streamId, item.title, id, name)
        }

        // 3. Direct Xtream VOD Movie
        if (item.id.startsWith("$id:vod:")) {
            val parts = item.id.removePrefix("$id:vod:").split(":")
            val streamId = parts.getOrNull(0) ?: return emptyList()
            val ext = parts.getOrNull(1)?.ifBlank { "mp4" } ?: "mp4"
            return listOf(
                StreamSource(
                    id = "$id:vod_play:$streamId",
                    providerId = id,
                    providerName = name,
                    title = "$name · ${item.title} (${ext.uppercase()})",
                    url = "$base/movie/$u/$p/$streamId.$ext",
                    qualityHeight = 1080,
                ),
            )
        }

        // 4. Precision multi-alias match from AniList / Cinemeta into user's paid Xtream VOD or Series library!
        refreshCatalogs()
        if (item.type == MediaType.MOVIE) {
            val vodMatch = PrecisionMediaMatcher.findBestMatch(
                item = item,
                candidates = cachedMovies.map { m ->
                    MatchCandidate(value = m, title = m.name)
                },
                minScore = 0.82,
            )
            if (vodMatch != null) {
                val ext = vodMatch.container_extension?.ifBlank { "mp4" } ?: "mp4"
                return listOf(
                    StreamSource(
                        id = "$id:vod_match:${vodMatch.stream_id}",
                        providerId = id,
                        providerName = name,
                        title = "$name · ${vodMatch.name}",
                        url = "$base/movie/$u/$p/${vodMatch.stream_id}.$ext",
                        qualityHeight = 1080,
                    ),
                )
            }
        } else {
            val seriesMatch = PrecisionMediaMatcher.findBestMatch(
                item = item,
                candidates = cachedSeries.map { s ->
                    MatchCandidate(
                        value = s,
                        title = s.name,
                        year = s.releaseDate?.take(4)?.toIntOrNull(),
                    )
                },
                minScore = 0.82,
            )
            if (seriesMatch != null) {
                val stub = seriesMatch.toMediaItem()
                val details = getSeriesDetails(stub)
                val allSeriesEps = details?.episodesBySeason?.values?.flatten().orEmpty()
                if (!PrecisionMediaMatcher.isEpisodeCountAcceptable(item.expectedEpisodeCount, allSeriesEps.size)) {
                    return emptyList()
                }
                val targetSeason = episode?.seasonNumber ?: 1
                val targetEpNum = episode?.episodeNumber ?: 1
                val matchedEp = details?.episodesBySeason?.get(targetSeason)
                    ?.firstOrNull { it.episodeNumber == targetEpNum }
                    ?: allSeriesEps.firstOrNull { it.episodeNumber == targetEpNum }
                if (matchedEp != null) {
                    return resolveStreams(stub, matchedEp)
                }
            }
        }
        return emptyList()
    }

    private suspend fun fetchCategories(action: String): Map<String, String> = runCatching {
        val list = http.get(apiUrl) {
            parameter("username", username)
            parameter("password", password)
            parameter("action", action)
        }.body<List<XtreamCategory>>()
        list.associate { it.category_id to it.category_name }
    }.getOrDefault(emptyMap())

    private suspend inline fun <reified T> fetchActionList(action: String): List<T> = runCatching {
        val raw = http.get(apiUrl) {
            parameter("username", username)
            parameter("password", password)
            parameter("action", action)
        }.body<JsonElement>()
        if (raw is JsonArray) {
            raw.mapNotNull { el -> runCatching { lenientJson.decodeFromJsonElement(kotlinx.serialization.serializer<T>(), el) }.getOrNull() }
        } else {
            emptyList()
        }
    }.getOrDefault(emptyList())

    internal fun parseSeriesEpisodes(episodesNode: JsonElement?, seriesId: String): Map<Int, List<Episode>> {
        if (episodesNode == null) return emptyMap()
        val result = mutableMapOf<Int, List<Episode>>()
        when (episodesNode) {
            is JsonObject -> {
                for ((seasonKey, seasonValue) in episodesNode) {
                    val seasonNum = seasonKey.toIntOrNull() ?: 1
                    val arr = runCatching { seasonValue.jsonArray }.getOrNull() ?: continue
                    val eps = arr.mapIndexedNotNull { idx, el -> decodeEpisode(el, seasonNum, idx + 1) }
                    if (eps.isNotEmpty()) result[seasonNum] = eps.sortedBy { it.episodeNumber }
                }
            }
            is JsonArray -> {
                val eps = episodesNode.mapIndexedNotNull { idx, el -> decodeEpisode(el, 1, idx + 1) }
                if (eps.isNotEmpty()) result[1] = eps.sortedBy { it.episodeNumber }
            }
            else -> Unit
        }
        return result
    }

    private fun decodeEpisode(el: JsonElement, fallbackSeason: Int, fallbackIndex: Int): Episode? {
        val obj = runCatching { el.jsonObject }.getOrNull() ?: return null
        val epId = obj["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val ext = obj["container_extension"]?.jsonPrimitive?.contentOrNull?.ifBlank { "mp4" } ?: "mp4"
        val epNum = obj["episode_num"]?.jsonPrimitive?.intOrNull ?: fallbackIndex
        val seasonNum = obj["season"]?.jsonPrimitive?.intOrNull ?: fallbackSeason
        val title = obj["title"]?.jsonPrimitive?.contentOrNull?.ifBlank { "Episode $epNum" } ?: "Episode $epNum"
        val infoObj = obj["info"] as? JsonObject
        val thumb = infoObj?.get("movie_image")?.jsonPrimitive?.contentOrNull
        val plot = infoObj?.get("plot")?.jsonPrimitive?.contentOrNull.orEmpty()
        return Episode(
            id = "$id:ep:$epId:$ext",
            seasonNumber = seasonNum,
            episodeNumber = epNum,
            title = title,
            synopsis = plot,
            thumbnailUrl = thumb,
        )
    }

    private fun XtreamLiveStream.toMediaItem(): MediaItem {
        val cat = liveCategories[category_id]?.ifBlank { null } ?: "Live TV"
        return MediaItem(
            id = "$id:live:$stream_id",
            title = name,
            type = MediaType.SERIES,
            genres = listOf(cat, "IPTV", "Live"),
            synopsis = "Live channel from $name ($cat).",
            posterUrl = stream_icon?.takeIf { it.startsWith("http", true) },
            backdropUrl = stream_icon?.takeIf { it.startsWith("http", true) },
            providerId = id,
        )
    }

    private fun XtreamVodStream.toMediaItem(): MediaItem {
        val cat = vodCategories[category_id]?.ifBlank { null } ?: "Movies"
        val ext = container_extension?.ifBlank { "mp4" } ?: "mp4"
        return MediaItem(
            id = "$id:vod:$stream_id:$ext",
            title = name,
            type = MediaType.MOVIE,
            genres = listOf(cat, "IPTV"),
            synopsis = "Movie from $name ($cat).",
            posterUrl = stream_icon?.takeIf { it.startsWith("http", true) },
            backdropUrl = stream_icon?.takeIf { it.startsWith("http", true) },
            rating = rating?.toDoubleOrNull(),
            providerId = id,
        )
    }

    private fun XtreamSeriesItem.toMediaItem(): MediaItem {
        val cat = seriesCategories[category_id]?.ifBlank { null } ?: "Series"
        return MediaItem(
            id = "$id:series:$series_id",
            title = name,
            type = MediaType.SERIES,
            year = releaseDate?.take(4)?.toIntOrNull(),
            genres = listOfNotNull(cat, genre?.takeIf { it.isNotBlank() }, "IPTV").distinct(),
            synopsis = plot.orEmpty(),
            posterUrl = cover?.takeIf { it.startsWith("http", true) },
            backdropUrl = backdrop_path?.firstOrNull()?.takeIf { it.startsWith("http", true) }
                ?: cover?.takeIf { it.startsWith("http", true) },
            rating = rating?.toDoubleOrNull(),
            providerId = id,
        )
    }

    @Serializable
    private data class XtreamCategory(
        val category_id: String = "",
        val category_name: String = "",
    )

    @Serializable
    private data class XtreamLiveStream(
        val stream_id: Int = 0,
        val name: String = "",
        val stream_icon: String? = null,
        val category_id: String? = null,
    )

    @Serializable
    private data class XtreamVodStream(
        val stream_id: Int = 0,
        val name: String = "",
        val stream_icon: String? = null,
        val container_extension: String? = null,
        val category_id: String? = null,
        val rating: String? = null,
    )

    @Serializable
    private data class XtreamSeriesItem(
        val series_id: Int = 0,
        val name: String = "",
        val cover: String? = null,
        val plot: String? = null,
        val genre: String? = null,
        val releaseDate: String? = null,
        val rating: String? = null,
        val category_id: String? = null,
        val backdrop_path: List<String>? = null,
    )

    companion object {
        private const val CACHE_TTL_MS = 10 * 60 * 1000L

        internal fun normalizeTitle(raw: String): String =
            raw.lowercase()
                .replace(Regex("""\[[^\]]*]|\([^)]*\)"""), " ")
                .replace(Regex("""[^a-z0-9\s]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()

        internal fun buildLiveFailoverSources(
            base: String,
            encodedUser: String,
            encodedPass: String,
            streamId: String,
            channelTitle: String,
            providerId: String,
            providerName: String,
        ): List<StreamSource> = listOf(
            StreamSource(
                id = "$providerId:live:$streamId:hls",
                providerId = providerId,
                providerName = providerName,
                title = "$providerName · $channelTitle (HLS)",
                url = "$base/live/$encodedUser/$encodedPass/$streamId.m3u8",
                qualityHeight = 1080,
                mimeType = "application/x-mpegURL",
            ),
            StreamSource(
                id = "$providerId:live:$streamId:ts",
                providerId = providerId,
                providerName = providerName,
                title = "$providerName · $channelTitle (MPEG-TS)",
                url = "$base/live/$encodedUser/$encodedPass/$streamId.ts",
                qualityHeight = 1080,
                mimeType = "video/mp2t",
            ),
        )
    }
}
