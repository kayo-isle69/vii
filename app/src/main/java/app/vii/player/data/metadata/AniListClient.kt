package app.vii.player.data.metadata

import app.vii.player.data.model.Episode
import app.vii.player.data.model.ExternalIds
import app.vii.player.data.model.MediaDetails
import app.vii.player.data.model.MediaItem
import app.vii.player.data.model.MediaType
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * Keyless AniList GraphQL client for anime discovery, search, and details.
 */
class AniListClient(private val http: HttpClient) {
    private val endpoint = "https://graphql.anilist.co"

    suspend fun getTrending(limit: Int = 18): List<MediaItem> =
        queryMediaPage(
            query = PAGE_QUERY,
            variables = buildJsonObject {
                put("perPage", JsonPrimitive(limit))
                put("sort", JsonPrimitive("TRENDING_DESC"))
            },
        )

    suspend fun getAiringNow(limit: Int = 18): List<MediaItem> =
        queryMediaPage(
            query = AIRING_QUERY,
            variables = buildJsonObject {
                put("perPage", JsonPrimitive(limit))
            },
        )

    suspend fun getByGenre(genre: String, limit: Int = 16): List<MediaItem> =
        queryMediaPage(
            query = GENRE_QUERY,
            variables = buildJsonObject {
                put("perPage", JsonPrimitive(limit))
                put("genre", JsonPrimitive(genre))
            },
        )

    suspend fun search(queryText: String, genre: String? = null, limit: Int = 20): List<MediaItem> {
        val vars = buildJsonObject {
            put("perPage", JsonPrimitive(limit))
            put("search", JsonPrimitive(queryText))
            if (!genre.isNullOrBlank()) put("genre", JsonPrimitive(genre))
        }
        return queryMediaPage(if (genre.isNullOrBlank()) SEARCH_QUERY else SEARCH_GENRE_QUERY, vars)
    }

    suspend fun getDetails(anilistId: Int): MediaDetails? {
        val response = runCatching {
            http.post(endpoint) {
                contentType(ContentType.Application.Json)
                setBody(
                    GraphQlRequest(
                        query = DETAILS_QUERY,
                        variables = buildJsonObject { put("id", JsonPrimitive(anilistId)) },
                    ),
                )
            }.body<AniListSingleResponse>()
        }.getOrNull() ?: return null

        val m = response.data?.media ?: return null
        val item = m.toMediaItem()
        val epCount = (m.episodes ?: m.nextAiringEpisode?.episode?.minus(1) ?: 12).coerceIn(1, 2000)
        val epNumberRegex = Regex("""(?:Episode|Ep\.?)\s*(\d+)""", RegexOption.IGNORE_CASE)
        val streamingByNumber = m.streamingEpisodes.mapNotNull { ep ->
            val parsedNum = ep.title?.let { epNumberRegex.find(it)?.groupValues?.get(1)?.toIntOrNull() }
            if (parsedNum != null) parsedNum to ep else null
        }.toMap()

        val episodes = (1..epCount).map { num ->
            val streamEp = streamingByNumber[num]
                ?: if (streamingByNumber.isEmpty() && m.streamingEpisodes.size == epCount) {
                    m.streamingEpisodes.getOrNull(num - 1)
                } else null
            Episode(
                id = "anilist:${m.id}:1:$num",
                seasonNumber = 1,
                episodeNumber = num,
                title = streamEp?.title?.takeIf { it.isNotBlank() } ?: "Episode $num",
                thumbnailUrl = streamEp?.thumbnail ?: m.bannerImage ?: m.coverImage?.extraLarge,
                durationMinutes = m.duration,
            )
        }
        val similar = m.recommendations?.nodes.orEmpty()
            .mapNotNull { it.mediaRecommendation?.toMediaItem() }
            .take(12)

        return MediaDetails(
            item = item,
            seasons = listOf(1),
            episodesBySeason = mapOf(1 to episodes),
            similar = similar,
        )
    }

    private suspend fun queryMediaPage(query: String, variables: JsonObject): List<MediaItem> {
        val response = runCatching {
            http.post(endpoint) {
                contentType(ContentType.Application.Json)
                setBody(GraphQlRequest(query = query, variables = variables))
            }.body<AniListPageResponse>()
        }.getOrNull() ?: return emptyList()

        return response.data?.page?.media.orEmpty().map { it.toMediaItem() }
    }

    private fun AniListMedia.toMediaItem(): MediaItem {
        val displayTitle = title?.english?.takeIf { it.isNotBlank() }
            ?: title?.romaji?.takeIf { it.isNotBlank() }
            ?: title?.native.orEmpty()
        val aliases = buildList {
            title?.english?.takeIf { it.isNotBlank() }?.let(::add)
            title?.romaji?.takeIf { it.isNotBlank() }?.let(::add)
            title?.native?.takeIf { it.isNotBlank() }?.let(::add)
            synonyms.filter { it.isNotBlank() }.forEach(::add)
        }.distinct().filterNot { it.equals(displayTitle, ignoreCase = true) }

        return MediaItem(
            id = "anilist:$id",
            title = displayTitle,
            type = MediaType.ANIME,
            year = seasonYear,
            genres = genres.take(4),
            synopsis = stripHtml(description.orEmpty()),
            posterUrl = coverImage?.extraLarge ?: coverImage?.large,
            backdropUrl = bannerImage ?: coverImage?.extraLarge,
            rating = averageScore?.div(10.0),
            externalIds = ExternalIds(anilistId = id, malId = idMal),
            alternateTitles = aliases,
            expectedEpisodeCount = episodes,
            expectedDurationSeconds = duration?.times(60),
        )
    }

    private fun stripHtml(raw: String): String =
        raw.replace(Regex("<[^>]*>"), " ")
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace("&#39;", "'")
            .replace(Regex("\\s+"), " ")
            .trim()

    @Serializable
    private data class GraphQlRequest(val query: String, val variables: JsonObject)

    @Serializable
    private data class AniListPageResponse(val data: PageData? = null)

    @Serializable
    private data class PageData(val page: PageNode? = null)

    @Serializable
    private data class PageNode(val media: List<AniListMedia> = emptyList())

    @Serializable
    private data class AniListSingleResponse(val data: SingleData? = null)

    @Serializable
    private data class SingleData(val media: AniListMedia? = null)

    @Serializable
    private data class AniListMedia(
        val id: Int,
        val idMal: Int? = null,
        val title: AniListTitle? = null,
        val synonyms: List<String> = emptyList(),
        val seasonYear: Int? = null,
        val genres: List<String> = emptyList(),
        val description: String? = null,
        val episodes: Int? = null,
        val duration: Int? = null,
        val averageScore: Int? = null,
        val bannerImage: String? = null,
        val coverImage: AniListCover? = null,
        val nextAiringEpisode: NextAiring? = null,
        val streamingEpisodes: List<StreamingEpisode> = emptyList(),
        val recommendations: RecommendationConnection? = null,
    )

    @Serializable
    private data class AniListTitle(
        val romaji: String? = null,
        val english: String? = null,
        val native: String? = null,
    )

    @Serializable
    private data class AniListCover(val extraLarge: String? = null, val large: String? = null)

    @Serializable
    private data class NextAiring(val episode: Int? = null)

    @Serializable
    private data class StreamingEpisode(val title: String? = null, val thumbnail: String? = null)

    @Serializable
    private data class RecommendationConnection(val nodes: List<RecommendationNode> = emptyList())

    @Serializable
    private data class RecommendationNode(val mediaRecommendation: AniListMedia? = null)

    companion object {
        private const val MEDIA_FIELDS = """
            id idMal seasonYear genres description episodes duration averageScore bannerImage synonyms
            title { romaji english native }
            coverImage { extraLarge large }
            nextAiringEpisode { episode }
        """

        private const val PAGE_QUERY = """
            query (${"$"}perPage: Int, ${"$"}sort: [MediaSort]) {
              page: Page(page: 1, perPage: ${"$"}perPage) {
                media(type: ANIME, sort: ${"$"}sort, isAdult: false) { $MEDIA_FIELDS }
              }
            }
        """

        private const val AIRING_QUERY = """
            query (${"$"}perPage: Int) {
              page: Page(page: 1, perPage: ${"$"}perPage) {
                media(type: ANIME, status: RELEASING, sort: [POPULARITY_DESC], isAdult: false) { $MEDIA_FIELDS }
              }
            }
        """

        private const val GENRE_QUERY = """
            query (${"$"}perPage: Int, ${"$"}genre: String) {
              page: Page(page: 1, perPage: ${"$"}perPage) {
                media(type: ANIME, genre: ${"$"}genre, sort: [SCORE_DESC], isAdult: false) { $MEDIA_FIELDS }
              }
            }
        """

        private const val SEARCH_QUERY = """
            query (${"$"}perPage: Int, ${"$"}search: String) {
              page: Page(page: 1, perPage: ${"$"}perPage) {
                media(type: ANIME, search: ${"$"}search, sort: [SEARCH_MATCH], isAdult: false) { $MEDIA_FIELDS }
              }
            }
        """

        private const val SEARCH_GENRE_QUERY = """
            query (${"$"}perPage: Int, ${"$"}search: String, ${"$"}genre: String) {
              page: Page(page: 1, perPage: ${"$"}perPage) {
                media(type: ANIME, search: ${"$"}search, genre: ${"$"}genre, sort: [SEARCH_MATCH], isAdult: false) { $MEDIA_FIELDS }
              }
            }
        """

        private const val DETAILS_QUERY = """
            query (${"$"}id: Int) {
              media: Media(id: ${"$"}id, type: ANIME) {
                $MEDIA_FIELDS
                streamingEpisodes { title thumbnail }
                recommendations(perPage: 10, sort: [RATING_DESC]) {
                  nodes { mediaRecommendation { $MEDIA_FIELDS } }
                }
              }
            }
        """
    }
}
