package app.vii.player.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class MediaUniverse {
    ANIME,
    MOVIES_SERIES,
    IPTV,
}

@Serializable
enum class MediaType {
    ANIME,
    MOVIE,
    SERIES,
}

@Serializable
enum class AudioPreference {
    SUB,
    DUB,
    ORIGINAL,
}

@Serializable
data class ExternalIds(
    val anilistId: Int? = null,
    val malId: Int? = null,
    val imdbId: String? = null,
    val tmdbId: Int? = null,
    val archiveId: String? = null,
    val jellyfinId: String? = null,
) {
    companion object {
        fun fromCanonicalMediaId(mediaId: String): ExternalIds = when {
            mediaId.startsWith("anilist:") -> ExternalIds(anilistId = mediaId.removePrefix("anilist:").toIntOrNull())
            mediaId.startsWith("imdb:") -> ExternalIds(imdbId = mediaId.removePrefix("imdb:"))
            mediaId.startsWith("archive:") -> ExternalIds(archiveId = mediaId.removePrefix("archive:"))
            mediaId.startsWith("jellyfin:") -> ExternalIds(jellyfinId = mediaId.removePrefix("jellyfin:"))
            mediaId.startsWith("tmdb:") -> ExternalIds(tmdbId = mediaId.substringAfterLast(":").toIntOrNull())
            else -> ExternalIds()
        }
    }
}

@Serializable
data class MediaItem(
    val id: String,
    val title: String,
    val type: MediaType,
    val year: Int? = null,
    val genres: List<String> = emptyList(),
    val synopsis: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val rating: Double? = null,
    val externalIds: ExternalIds = ExternalIds(),
    val providerId: String? = null,
    val alternateTitles: List<String> = emptyList(),
    val expectedEpisodeCount: Int? = null,
    val expectedDurationSeconds: Int? = null,
)

@Serializable
data class Episode(
    val id: String,
    val seasonNumber: Int = 1,
    val episodeNumber: Int,
    val title: String,
    val synopsis: String = "",
    val thumbnailUrl: String? = null,
    val durationMinutes: Int? = null,
    val airDate: String? = null,
)

@Serializable
data class MediaDetails(
    val item: MediaItem,
    val seasons: List<Int> = listOf(1),
    val episodesBySeason: Map<Int, List<Episode>> = emptyMap(),
    val similar: List<MediaItem> = emptyList(),
)

@Serializable
data class StreamSource(
    val id: String,
    val providerId: String,
    val providerName: String,
    val title: String,
    val url: String,
    val qualityHeight: Int = 1080,
    val audioLanguage: String = "und",
    val isDub: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<SubtitleTrack> = emptyList(),
    val mimeType: String? = null,
)

@Serializable
data class SubtitleTrack(
    val id: String,
    val label: String,
    val language: String,
    val url: String,
    val format: SubtitleFormat = SubtitleFormat.SRT,
)

@Serializable
enum class SubtitleFormat {
    ASS,
    SSA,
    SRT,
    VTT,
}

@Serializable
data class SkipInterval(
    val kind: SkipKind,
    val startMs: Long,
    val endMs: Long,
)

@Serializable
enum class SkipKind {
    INTRO,
    OUTRO,
    RECAP,
}

@Serializable
data class SubtitleStyle(
    val fontSizeSp: Float = 20f,
    val delayMs: Long = 0L,
    val textColorArgb: Long = 0xFFF0D9E4,
    val backgroundOpacity: Float = 0.55f,
    val useSerifFont: Boolean = false,
)

@Serializable
data class ContinueWatchingCard(
    val mediaId: String,
    val title: String,
    val type: MediaType,
    val episodeId: String?,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val backdropUrl: String?,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtEpochMs: Long,
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}
