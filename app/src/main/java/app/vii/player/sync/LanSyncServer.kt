package app.vii.player.sync

import app.vii.player.data.local.AddonDao
import app.vii.player.data.local.AddonEntity
import app.vii.player.data.local.MyListDao
import app.vii.player.data.local.MyListEntity
import app.vii.player.data.local.ProfileDao
import app.vii.player.data.local.ProfileEntity
import app.vii.player.data.local.SecurityUtils
import app.vii.player.data.local.WatchProgressDao
import app.vii.player.data.local.WatchProgressEntity
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class SyncBundle(
    val exportedAtEpochMs: Long = System.currentTimeMillis(),
    val addons: List<SyncAddon> = emptyList(),
    val profiles: List<SyncProfile> = emptyList(),
    val myList: List<SyncMyList> = emptyList(),
    val watchProgress: List<SyncProgress> = emptyList(),
)

@Serializable
data class SyncAddon(
    val id: String,
    val name: String,
    val manifestUrl: String,
    val kind: String,
    val enabled: Boolean,
    val priority: Int,
)

@Serializable
data class SyncProfile(
    val id: String,
    val name: String,
    val avatarKey: String,
    val preferredAudio: String,
    val preferredQualityHeight: Int,
)

@Serializable
data class SyncMyList(
    val profileId: String,
    val mediaId: String,
    val title: String,
    val mediaType: String,
    val posterUrl: String?,
    val year: Int?,
    val addedAtEpochMs: Long,
)

@Serializable
data class SyncProgress(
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

data class PairingSession(
    val host: String,
    val port: Int,
    val code: String,
    val expiresAtEpochMs: Long,
) {
    val qrPayload: String get() = "vii-pair://$host:$port/$code"
}

/**
 * Opt-in LAN Phone-to-TV sync over Wi-Fi using an ephemeral 6-digit pairing code
 * with a 5-minute TTL and constant-time verification.
 */
class LanSyncCoordinator(
    private val httpClient: HttpClient,
    private val addonDao: AddonDao,
    private val profileDao: ProfileDao,
    private val myListDao: MyListDao,
    private val watchProgressDao: WatchProgressDao,
) {
    private val lifecycleMutex = Mutex()
    private val importMutex = Mutex()
    private var server: EmbeddedServer<*, *>? = null
    private var activeSession: PairingSession? = null

    suspend fun startReceiver(ttlMs: Long = 5 * 60 * 1000L): PairingSession = lifecycleMutex.withLock {
        stopReceiverLocked()
        val code = SecurityUtils.generatePairingCode()
        val expiresAt = System.currentTimeMillis() + ttlMs
        val instance = embeddedServer(CIO, host = "0.0.0.0", port = 0) {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
            routing {
                post("/pair/sync") {
                    val providedCode = call.request.headers["X-Vii-Pair-Code"]
                    val expired = System.currentTimeMillis() > expiresAt
                    if (expired || !SecurityUtils.constantTimeEquals(providedCode, code)) {
                        call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Invalid or expired pairing code"))
                        return@post
                    }
                    val incoming = call.receive<SyncBundle>()
                    importBundle(incoming)
                    call.respond(HttpStatusCode.OK, mapOf("status" to "synced", "addons" to incoming.addons.size.toString()))
                }
            }
        }
        instance.start(wait = false)
        val port = instance.engine.resolvedConnectors().first().port
        val ip = detectLanIpv4() ?: "127.0.0.1"
        val session = PairingSession(host = ip, port = port, code = code, expiresAtEpochMs = expiresAt)
        server = instance
        activeSession = session
        session
    }

    fun stopReceiver() {
        stopReceiverLocked()
    }

    private fun stopReceiverLocked() {
        server?.stop(200, 500)
        server = null
        activeSession = null
    }

    suspend fun beamToTv(targetHostPort: String, pairingCode: String): Result<String> {
        val cleanTarget = targetHostPort.trim().removePrefix("http://").removePrefix("vii-pair://").substringBefore("/")
        val cleanCode = pairingCode.trim()
        if (cleanTarget.isBlank() || cleanCode.length != 6 || !cleanCode.all { it.isDigit() }) {
            return Result.failure(IllegalArgumentException("Enter the TV address (e.g. 192.168.1.20:41234) and 6-digit code."))
        }
        val bundle = exportBundle()
        return runCatching {
            val response = httpClient.post("http://$cleanTarget/pair/sync") {
                header("X-Vii-Pair-Code", cleanCode)
                contentType(ContentType.Application.Json)
                setBody(bundle)
            }
            if (response.status != HttpStatusCode.OK) {
                error("TV rejected pairing (${response.status.value}). Verify the 6-digit code.")
            }
            "Synced ${bundle.addons.size} providers and ${bundle.profiles.size} profiles to TV."
        }
    }

    suspend fun exportBundle(): SyncBundle {
        val profiles = profileDao.getAll()
        val myList = profiles.flatMap { myListDao.getAllForProfile(it.id) }
        val progress = profiles.flatMap { watchProgressDao.getAllForProfile(it.id) }
        return SyncBundle(
            addons = addonDao.getAll().map {
                SyncAddon(it.id, it.name, it.manifestUrl, it.kind, it.enabled, it.priority)
            },
            profiles = profiles.map {
                SyncProfile(it.id, it.name, it.avatarKey, it.preferredAudio, it.preferredQualityHeight)
            },
            myList = myList.map {
                SyncMyList(it.profileId, it.mediaId, it.title, it.mediaType, it.posterUrl, it.year, it.addedAtEpochMs)
            },
            watchProgress = progress.map {
                SyncProgress(
                    it.profileId, it.mediaId, it.title, it.mediaType, it.episodeId,
                    it.seasonNumber, it.episodeNumber, it.backdropUrl, it.positionMs,
                    it.durationMs, it.completed, it.updatedAtEpochMs,
                )
            },
        )
    }

    suspend fun importBundle(bundle: SyncBundle) = importMutex.withLock {
        bundle.addons.forEach { a ->
            addonDao.upsert(
                AddonEntity(
                    id = a.id,
                    name = a.name,
                    manifestUrl = a.manifestUrl,
                    kind = a.kind,
                    enabled = a.enabled,
                    priority = a.priority,
                ),
            )
        }
        bundle.profiles.forEach { p ->
            val existing = profileDao.getById(p.id)
            profileDao.upsert(
                (existing ?: ProfileEntity(id = p.id, name = p.name)).copy(
                    name = p.name,
                    avatarKey = p.avatarKey,
                    preferredAudio = p.preferredAudio,
                    preferredQualityHeight = p.preferredQualityHeight,
                ),
            )
        }
        bundle.myList.forEach { m ->
            myListDao.upsert(
                MyListEntity(m.profileId, m.mediaId, m.title, m.mediaType, m.posterUrl, m.year, m.addedAtEpochMs),
            )
        }
        bundle.watchProgress.forEach { w ->
            val current = watchProgressDao.get(w.profileId, w.mediaId)
            if (current == null || w.updatedAtEpochMs >= current.updatedAtEpochMs) {
                watchProgressDao.upsert(
                    WatchProgressEntity(
                        w.profileId, w.mediaId, w.title, w.mediaType, w.episodeId,
                        w.seasonNumber, w.episodeNumber, w.backdropUrl, w.positionMs,
                        w.durationMs, w.completed, w.updatedAtEpochMs,
                    ),
                )
            }
        }
    }

    companion object {
        fun parseQrPayload(payload: String): Pair<String, String>? {
            val cleaned = payload.trim()
            if (!cleaned.startsWith("vii-pair://")) return null
            val body = cleaned.removePrefix("vii-pair://")
            val hostPort = body.substringBefore("/", "")
            val code = body.substringAfter("/", "")
            if (hostPort.isBlank() || code.length != 6 || !code.all { it.isDigit() }) return null
            return hostPort to code
        }

        private fun detectLanIpv4(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                ?.hostAddress
        }.getOrNull()
    }
}
