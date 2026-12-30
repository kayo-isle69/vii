package app.vii.player.data.metadata

import app.vii.player.data.model.Episode
import app.vii.player.data.model.ExternalIds
import app.vii.player.data.model.MediaDetails
import app.vii.player.data.model.MediaItem
import app.vii.player.data.model.MediaType
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.Serializable

/**
 * Keyless Cinemeta default for live-action Movies & Series, seamlessly upgraded
 * with TMDB v3 when a user supplies a free TMDB Read Access Token.
 */
class LiveActionMetadataClient(private val http: HttpClient) {
    private val cinemetaBase = "https://v3-cinemeta.strem.io"
    private val tmdbBase = "https://api.themoviedb.org/3"
    private val tmdbImageBase = "https://image.tmdb.org/t/p"

    suspend fun getTrendingMovies(tmdbToken: String = ""): List<MediaItem> {
        if (tmdbToken.isNotBlank()) {
            val tmdb = fetchTmdbTrending("movie", tmdbToken)
            if (tmdb.isNotEmpty()) return tmdb
        }
        return fetchCinemetaCatalog("movie", "top")
    }

    suspend fun getTrendingSeries(tmdbToken: String = ""): List<MediaItem> {
        if (tmdbToken.isNotBlank()) {
            val tmdb = fetchTmdbTrending("tv", tmdbToken)
            if (tmdb.isNotEmpty()) return tmdb
        }
        return fetchCinemetaCatalog("series", "top")
    }

    suspend fun search(query: String, typeFilter: MediaType? = null, tmdbToken: String = ""): List<MediaItem> {
        if (query.isBlank()) return emptyList()
        if (tmdbToken.isNotBlank()) {
            val tmdb = searchTmdb(query, typeFilter, tmdbToken)
            if (tmdb.isNotEmpty()) return tmdb
        }
        val encoded = query.trim().encodeURLPathPart()
        val results = mutableListOf<MediaItem>()
        if (typeFilter == null || typeFilter == MediaType.MOVIE) {
            results += fetchCinemetaCatalog("movie", "top/search=$encoded")
        }
        if (typeFilter == null || typeFilter == MediaType.SERIES) {
            results += fetchCinemetaCatalog("series", "top/search=$encoded")
        }
        return results.take(24)
    }

    suspend fun getDetails(item: MediaItem, tmdbToken: String = ""): MediaDetails {
        val imdbId = item.externalIds.imdbId
        if (!imdbId.isNullOrBlank()) {
            val kind = if (item.type == MediaType.MOVIE) "movie" else "series"
            val meta = runCatching {
                http.get("$cinemetaBase/meta/$kind/$imdbId.json").body<CinemetaMetaResponse>()
            }.getOrNull()?.meta
            if (meta != null) {
                val enriched = meta.toMediaItem(item.type)
                val grouped = meta.videos.orEmpty()
                    .filter { (it.season ?: 1) >= 1 && (it.episode ?: 0) >= 1 }
                    .groupBy { it.season ?: 1 }
                    .mapValues { (season, eps) ->
                        eps.sortedBy { it.episode ?: 0 }.map { v ->
                            Episode(
                                id = v.id,
                                seasonNumber = season,
                                episodeNumber = v.episode ?: 1,
                                title = v.name?.takeIf { it.isNotBlank() } ?: "Episode ${v.episode ?: 1}",
                                synopsis = v.overview.orEmpty(),
                                thumbnailUrl = v.thumbnail ?: enriched.backdropUrl,
                                airDate = v.released?.take(10),
                            )
                        }
                    }
                val episodesBySeason = if (grouped.isNotEmpty()) {
                    grouped
                } else {
                    mapOf(
                        1 to listOf(
                            Episode(
                                id = "${enriched.id}:1:1",
                                seasonNumber = 1,
                                episodeNumber = 1,
                                title = enriched.title,
                                synopsis = enriched.synopsis,
                                thumbnailUrl = enriched.backdropUrl ?: enriched.posterUrl,
                            ),
                        ),
                    )
                }
                return MediaDetails(
                    item = enriched,
                    seasons = episodesBySeason.keys.sorted(),
                    episodesBySeason = episodesBySeason,
                    similar = emptyList(),
                )
            }
        }

        // Fallback single playable feature entry (e.g., Internet Archive / Blender films).
        return MediaDetails(
            item = item,
            seasons = listOf(1),
            episodesBySeason = mapOf(
                1 to listOf(
                    Episode(
                        id = "${item.id}:1:1",
                        seasonNumber = 1,
                        episodeNumber = 1,
                        title = item.title,
                        synopsis = item.synopsis,
                        thumbnailUrl = item.backdropUrl ?: item.posterUrl,
                    ),
                ),
            ),
        )
    }

    private suspend fun fetchCinemetaCatalog(kind: String, path: String): List<MediaItem> {
        val resp = runCatching {
            http.get("$cinemetaBase/catalog/$kind/$path.json").body<CinemetaCatalogResponse>()
        }.getOrNull() ?: return emptyList()
        val mediaType = if (kind == "movie") MediaType.MOVIE else MediaType.SERIES
        return resp.metas.take(20).map { it.toMediaItem(mediaType) }
    }

    private suspend fun fetchTmdbTrending(kind: String, token: String): List<MediaItem> {
        val resp = runCatching {
            http.get("$tmdbBase/trending/$kind/week") {
                header("Authorization", "Bearer $token")
            }.body<TmdbPageResponse>()
        }.getOrNull() ?: return emptyList()
        val type = if (kind == "movie") MediaType.MOVIE else MediaType.SERIES
        return resp.results.take(20).map { it.toMediaItem(type, tmdbImageBase) }
    }

    private suspend fun searchTmdb(query: String, typeFilter: MediaType?, token: String): List<MediaItem> {
        val path = when (typeFilter) {
            MediaType.MOVIE -> "search/movie"
            MediaType.SERIES -> "search/tv"
            else -> "search/multi"
        }
        val resp = runCatching {
            http.get("$tmdbBase/$path") {
                header("Authorization", "Bearer $token")
                parameter("query", query)
                parameter("include_adult", "false")
            }.body<TmdbPageResponse>()
        }.getOrNull() ?: return emptyList()

        return resp.results
            .filter { it.media_type != "person" }
            .take(20)
            .map {
                val type = when {
                    typeFilter != null -> typeFilter
                    it.media_type == "tv" || !it.name.isNullOrBlank() -> MediaType.SERIES
                    else -> MediaType.MOVIE
                }
                it.toMediaItem(type, tmdbImageBase)
            }
    }

    @Serializable
    private data class CinemetaCatalogResponse(val metas: List<CinemetaMeta> = emptyList())

    @Serializable
    private data class CinemetaMetaResponse(val meta: CinemetaMeta? = null)

    @Serializable
    private data class CinemetaMeta(
        val id: String,
        val name: String = "",
        val releaseInfo: String? = null,
        val genres: List<String>? = null,
        val description: String? = null,
        val poster: String? = null,
        val background: String? = null,
        val imdbRating: String? = null,
        val videos: List<CinemetaVideo>? = null,
    ) {
        fun toMediaItem(type: MediaType): MediaItem = MediaItem(
            id = "imdb:$id",
            title = name,
            type = type,
            year = releaseInfo?.take(4)?.toIntOrNull(),
            genres = genres.orEmpty().take(4),
            synopsis = description.orEmpty(),
            posterUrl = poster,
            backdropUrl = background ?: poster,
            rating = imdbRating?.toDoubleOrNull(),
            externalIds = ExternalIds(imdbId = id),
        )
    }

    @Serializable
    private data class CinemetaVideo(
        val id: String,
        val name: String? = null,
        val season: Int? = null,
        val episode: Int? = null,
        val overview: String? = null,
        val thumbnail: String? = null,
        val released: String? = null,
    )

    @Serializable
    private data class TmdbPageResponse(val results: List<TmdbEntry> = emptyList())

    @Serializable
    private data class TmdbEntry(
        val id: Int,
        val title: String? = null,
        val name: String? = null,
        val media_type: String? = null,
        val overview: String? = null,
        val poster_path: String? = null,
        val backdrop_path: String? = null,
        val release_date: String? = null,
        val first_air_date: String? = null,
        val vote_average: Double? = null,
    ) {
        fun toMediaItem(type: MediaType, imgBase: String): MediaItem = MediaItem(
            id = "tmdb:${type.name.lowercase()}:$id",
            title = title ?: name.orEmpty(),
            type = type,
            year = (release_date ?: first_air_date)?.take(4)?.toIntOrNull(),
            synopsis = overview.orEmpty(),
            posterUrl = poster_path?.let { "$imgBase/w500$it" },
            backdropUrl = backdrop_path?.let { "$imgBase/w1280$it" } ?: poster_path?.let { "$imgBase/w500$it" },
            rating = vote_average,
            externalIds = ExternalIds(tmdbId = id),
        )
    }
}
