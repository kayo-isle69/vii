package app.vii.player.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val avatarKey: String = "lantern",
    val pinHash: String? = null,
    val anilistToken: String? = null,
    val traktToken: String? = null,
    val preferredAudio: String = "SUB",
    val preferredQualityHeight: Int = 1080,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "watch_progress",
    primaryKeys = ["profileId", "mediaId"],
    indices = [Index("profileId", "updatedAtEpochMs")],
)
data class WatchProgressEntity(
    val profileId: String,
    val mediaId: String,
    val title: String,
    val mediaType: String,
    val episodeId: String?,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val backdropUrl: String?,
    val positionMs: Long,
    val durationMs: Long,
    val completed: Boolean,
    val updatedAtEpochMs: Long,
)

@Entity(
    tableName = "my_list",
    primaryKeys = ["profileId", "mediaId"],
    indices = [Index("profileId", "addedAtEpochMs")],
)
data class MyListEntity(
    val profileId: String,
    val mediaId: String,
    val title: String,
    val mediaType: String,
    val posterUrl: String?,
    val year: Int?,
    val addedAtEpochMs: Long,
)

@Entity(tableName = "addons")
data class AddonEntity(
    @PrimaryKey val id: String,
    val name: String,
    val manifestUrl: String,
    val kind: String, // "BUILTIN", "STREMIO", "VII_HTTP", "JELLYFIN"
    val enabled: Boolean = true,
    val priority: Int = 100,
    val authToken: String? = null,
    val addedAtEpochMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "provider_health")
data class ProviderHealthEntity(
    @PrimaryKey val providerId: String,
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val emaLatencyMs: Double = 400.0,
    val consecutiveFailures: Int = 0,
    val cooldownUntilEpochMs: Long = 0L,
    val lastCheckedEpochMs: Long = 0L,
)

@Entity(
    tableName = "downloads",
    primaryKeys = ["downloadId"],
    indices = [Index("profileId")],
)
data class DownloadRecordEntity(
    val downloadId: String,
    val profileId: String,
    val mediaId: String,
    val title: String,
    val episodeLabel: String,
    val streamUrl: String,
    val subtitleLocalPath: String?,
    val qualityHeight: Int,
    val state: String, // QUEUED, DOWNLOADING, PAUSED, COMPLETED, FAILED
    val progressPercent: Int,
    val bytesDownloaded: Long,
    val createdAtEpochMs: Long,
)

@Entity(
    tableName = "search_history",
    primaryKeys = ["profileId", "query"],
)
data class SearchHistoryEntity(
    val profileId: String,
    val query: String,
    val searchedAtEpochMs: Long,
)

@Entity(tableName = "cross_id_cache")
data class CrossIdEntity(
    @PrimaryKey val canonicalKey: String,
    val anilistId: Int?,
    val malId: Int?,
    val imdbId: String?,
    val tmdbId: Int?,
    val updatedAtEpochMs: Long,
)
