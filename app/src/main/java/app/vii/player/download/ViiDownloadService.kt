package app.vii.player.download

import android.app.Notification
import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Requirements
import androidx.media3.exoplayer.scheduler.Scheduler
import app.vii.player.R
import app.vii.player.data.local.DownloadRecordDao
import app.vii.player.data.local.DownloadRecordEntity
import app.vii.player.data.local.SecurityUtils
import app.vii.player.data.model.StreamSource
import app.vii.player.data.model.SubtitleTrack
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import java.io.File
import java.util.concurrent.Executors

@OptIn(UnstableApi::class)
object ViiDownloadHolder {
    const val CHANNEL_ID = "vii_downloads"
    private const val NOTIFICATION_ID = 7001

    @Volatile
    private var downloadManager: DownloadManager? = null
    @Volatile
    private var notificationHelper: DownloadNotificationHelper? = null

    fun getDownloadManager(context: Context): DownloadManager =
        downloadManager ?: synchronized(this) {
            downloadManager ?: buildDownloadManager(context.applicationContext).also {
                downloadManager = it
            }
        }

    fun getNotificationHelper(context: Context): DownloadNotificationHelper =
        notificationHelper ?: synchronized(this) {
            notificationHelper ?: DownloadNotificationHelper(
                context.applicationContext,
                CHANNEL_ID,
            ).also { notificationHelper = it }
        }

    private fun buildDownloadManager(appContext: Context): DownloadManager {
        val dbProvider = StandaloneDatabaseProvider(appContext)
        val downloadDir = File(appContext.filesDir, "vii_downloads")
        val cache = SimpleCache(downloadDir, NoOpCacheEvictor(), dbProvider)
        val httpFactory = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)
        return DownloadManager(
            appContext,
            dbProvider,
            cache,
            httpFactory,
            Executors.newFixedThreadPool(3),
        ).apply {
            maxParallelDownloads = 2
        }
    }

    fun buildProgressNotification(context: Context, downloads: List<Download>): Notification =
        getNotificationHelper(context).buildProgressNotification(
            context,
            R.drawable.ic_sakura_petal,
            null,
            null,
            downloads,
            0,
        )

    fun notificationId(): Int = NOTIFICATION_ID
}

/**
 * Foreground Media3 DownloadService handling HLS, DASH, and MP4 offline downloads on Phone.
 */
@OptIn(UnstableApi::class)
class ViiDownloadService : DownloadService(
    ViiDownloadHolder.notificationId(),
    DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
    ViiDownloadHolder.CHANNEL_ID,
    R.string.download_channel_name,
    R.string.download_channel_description,
) {
    override fun getDownloadManager(): DownloadManager =
        ViiDownloadHolder.getDownloadManager(this)

    override fun getScheduler(): Scheduler =
        PlatformScheduler(this, 7010)

    override fun getForegroundNotification(
        downloads: MutableList<Download>,
        notMetRequirements: Int,
    ): Notification = ViiDownloadHolder.buildProgressNotification(this, downloads)
}

/**
 * Phone offline download coordinator: queues Media3 downloads, applies Wi-Fi-only
 * constraints, bundles selected external subtitles, and supports auto-delete after watched.
 */
@OptIn(UnstableApi::class)
class DownloadController(
    private val context: Context,
    private val downloadDao: DownloadRecordDao,
    private val http: HttpClient,
) {
    suspend fun enqueueDownload(
        profileId: String,
        mediaId: String,
        title: String,
        episodeLabel: String,
        source: StreamSource,
        subtitle: SubtitleTrack?,
        wifiOnly: Boolean,
    ): Result<String> {
        if (!SecurityUtils.isSafeOutboundUrl(source.url)) {
            return Result.failure(IllegalArgumentException("Stream URL is not valid for download."))
        }
        val downloadId = "${mediaId}:${episodeLabel}:${source.qualityHeight}"

        // Bundle selected external subtitle locally for offline viewing.
        val localSubPath = subtitle?.let { sub ->
            runCatching {
                val subDir = File(context.filesDir, "subtitles").apply { mkdirs() }
                val ext = sub.format.name.lowercase()
                val file = File(subDir, "${downloadId.hashCode()}.$ext")
                file.writeText(http.get(sub.url).bodyAsText())
                file.absolutePath
            }.getOrNull()
        }

        val manager = ViiDownloadHolder.getDownloadManager(context)
        manager.requirements = if (wifiOnly) {
            Requirements(Requirements.NETWORK_UNMETERED)
        } else {
            Requirements(Requirements.NETWORK)
        }

        val request = DownloadRequest.Builder(downloadId, Uri.parse(source.url)).build()
        DownloadService.sendAddDownload(context, ViiDownloadService::class.java, request, false)

        downloadDao.upsert(
            DownloadRecordEntity(
                downloadId = downloadId,
                profileId = profileId,
                mediaId = mediaId,
                title = title,
                episodeLabel = episodeLabel,
                streamUrl = source.url,
                subtitleLocalPath = localSubPath,
                qualityHeight = source.qualityHeight,
                state = "QUEUED",
                progressPercent = 0,
                bytesDownloaded = 0L,
                createdAtEpochMs = System.currentTimeMillis(),
            ),
        )
        return Result.success(downloadId)
    }

    fun pauseAll() {
        DownloadService.sendPauseDownloads(context, ViiDownloadService::class.java, false)
    }

    fun resumeAll() {
        DownloadService.sendResumeDownloads(context, ViiDownloadService::class.java, false)
    }

    suspend fun removeDownload(downloadId: String) {
        val existing = downloadDao.get(downloadId)
        existing?.subtitleLocalPath?.let { runCatching { File(it).delete() } }
        DownloadService.sendRemoveDownload(context, ViiDownloadService::class.java, downloadId, false)
        downloadDao.delete(downloadId)
    }
}
