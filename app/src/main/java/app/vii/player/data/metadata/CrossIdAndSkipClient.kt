package app.vii.player.data.metadata

import app.vii.player.data.local.CrossIdDao
import app.vii.player.data.local.CrossIdEntity
import app.vii.player.data.model.ExternalIds
import app.vii.player.data.model.SkipInterval
import app.vii.player.data.model.SkipKind
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.serialization.Serializable

/**
 * Resolves cross-database IDs (AniList <-> MAL <-> IMDB <-> TMDB via Fribb/anime-lists)
 * and fetches Intro/Outro skip intervals from AniSkip (anime) and IntroDB (series).
 */
class CrossIdAndSkipClient(
    private val http: HttpClient,
    private val crossIdDao: CrossIdDao,
) {
    private val fribbUrl =
        "https://raw.githubusercontent.com/Fribb/anime-lists/master/anime-list-mini.json"

    suspend fun ensureMappingWarm() {
        if (crossIdDao.count() > 0) return
        val entries = runCatching {
            http.get(fribbUrl).body<List<FribbEntry>>()
        }.getOrNull() ?: return

        val now = System.currentTimeMillis()
        val mapped = entries.mapNotNull { e ->
            val key = when {
                e.anilist_id != null -> "al:${e.anilist_id}"
                e.mal_id != null -> "mal:${e.mal_id}"
                !e.imdb_id.isNullOrBlank() -> "imdb:${e.imdb_id}"
                else -> return@mapNotNull null
            }
            CrossIdEntity(
                canonicalKey = key,
                anilistId = e.anilist_id,
                malId = e.mal_id,
                imdbId = e.imdb_id,
                tmdbId = e.themoviedb_id,
                updatedAtEpochMs = now,
            )
        }
        mapped.chunked(500).forEach { crossIdDao.upsertAll(it) }
    }

    suspend fun enrichIds(ids: ExternalIds): ExternalIds {
        val hit = ids.anilistId?.let { crossIdDao.findByAnilist(it) }
            ?: ids.imdbId?.let { crossIdDao.findByImdb(it) }
            ?: ids.tmdbId?.let { crossIdDao.findByTmdb(it) }
            ?: return ids
        return ids.copy(
            anilistId = ids.anilistId ?: hit.anilistId,
            malId = ids.malId ?: hit.malId,
            imdbId = ids.imdbId ?: hit.imdbId,
            tmdbId = ids.tmdbId ?: hit.tmdbId,
        )
    }

    suspend fun fetchSkipIntervals(
        ids: ExternalIds,
        seasonNumber: Int,
        episodeNumber: Int,
    ): List<SkipInterval> {
        val enriched = enrichIds(ids)
        val malId = enriched.malId
        if (malId != null) {
            val aniSkip = fetchAniSkip(malId, episodeNumber)
            if (aniSkip.isNotEmpty()) return aniSkip
        }
        val imdbId = enriched.imdbId
        if (!imdbId.isNullOrBlank()) {
            return fetchIntroDb(imdbId, seasonNumber, episodeNumber)
        }
        return emptyList()
    }

    private suspend fun fetchAniSkip(malId: Int, episodeNumber: Int): List<SkipInterval> {
        val resp = runCatching {
            http.get("https://api.aniskip.com/v2/skip-times/$malId/$episodeNumber") {
                parameter("types[]", "op")
                parameter("types[]", "ed")
                parameter("types[]", "recap")
                parameter("episodeLength", "0")
            }.body<AniSkipResponse>()
        }.getOrNull() ?: return emptyList()

        return resp.results.mapNotNull { r ->
            val kind = when (r.skipType.lowercase()) {
                "op", "mixed-op" -> SkipKind.INTRO
                "ed", "mixed-ed" -> SkipKind.OUTRO
                "recap" -> SkipKind.RECAP
                else -> return@mapNotNull null
            }
            val startMs = (r.interval.startTime * 1000.0).toLong()
            val endMs = (r.interval.endTime * 1000.0).toLong()
            if (endMs > startMs) SkipInterval(kind, startMs, endMs) else null
        }
    }

    private suspend fun fetchIntroDb(
        imdbId: String,
        seasonNumber: Int,
        episodeNumber: Int,
    ): List<SkipInterval> {
        val resp = runCatching {
            http.get("https://api.theintrodb.org/v1/media") {
                parameter("imdb_id", imdbId)
                parameter("season", seasonNumber)
                parameter("episode", episodeNumber)
            }.body<IntroDbResponse>()
        }.getOrNull() ?: return emptyList()

        return buildList {
            resp.intro?.let { if (it.end_ms > it.start_ms) add(SkipInterval(SkipKind.INTRO, it.start_ms, it.end_ms)) }
            resp.outro?.let { if (it.end_ms > it.start_ms) add(SkipInterval(SkipKind.OUTRO, it.start_ms, it.end_ms)) }
            resp.recap?.let { if (it.end_ms > it.start_ms) add(SkipInterval(SkipKind.RECAP, it.start_ms, it.end_ms)) }
        }
    }

    @Serializable
    private data class FribbEntry(
        val anilist_id: Int? = null,
        val mal_id: Int? = null,
        val imdb_id: String? = null,
        val themoviedb_id: Int? = null,
    )

    @Serializable
    private data class AniSkipResponse(val found: Boolean = false, val results: List<AniSkipItem> = emptyList())

    @Serializable
    private data class AniSkipItem(val skipType: String, val interval: AniSkipInterval)

    @Serializable
    private data class AniSkipInterval(val startTime: Double, val endTime: Double)

    @Serializable
    private data class IntroDbResponse(
        val intro: IntroDbSegment? = null,
        val outro: IntroDbSegment? = null,
        val recap: IntroDbSegment? = null,
    )

    @Serializable
    private data class IntroDbSegment(val start_ms: Long = 0L, val end_ms: Long = 0L)
}
