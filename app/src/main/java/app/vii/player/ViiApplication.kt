package app.vii.player

import android.app.Application
import app.vii.player.data.local.ViiDatabase
import app.vii.player.data.local.ViiPreferences
import app.vii.player.data.metadata.AniListClient
import app.vii.player.data.metadata.CrossIdAndSkipClient
import app.vii.player.data.metadata.LiveActionMetadataClient
import app.vii.player.data.provider.FailoverEngine
import app.vii.player.data.provider.ProviderRegistry
import app.vii.player.data.proxy.LocalStreamProxy
import app.vii.player.download.DownloadController
import app.vii.player.sync.LanSyncCoordinator
import app.vii.player.sync.TrackerAndUpdateClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

class ViiContainer(app: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    val httpClient: HttpClient = HttpClient(CIO) {
        install(ContentNegotiation) { json(json) }
        install(HttpTimeout) {
            requestTimeoutMillis = 12_000
            connectTimeoutMillis = 8_000
            socketTimeoutMillis = 12_000
        }
    }

    val database: ViiDatabase = ViiDatabase.build(app)
    val preferences: ViiPreferences = ViiPreferences(app)

    val aniListClient = AniListClient(httpClient)
    val liveActionClient = LiveActionMetadataClient(httpClient)
    val crossIdAndSkipClient = CrossIdAndSkipClient(httpClient, database.crossIdDao())
    val failoverEngine = FailoverEngine(database.providerHealthDao())

    val providerRegistry = ProviderRegistry(
        http = httpClient,
        addonDao = database.addonDao(),
        healthDao = database.providerHealthDao(),
        crossIdClient = crossIdAndSkipClient,
        failoverEngine = failoverEngine,
    )

    @Volatile
    private var cachedAllowedPrivateHosts: Set<String> = emptySet()

    // Separate Ktor client with redirects disabled so proxied streams cannot 302-bypass SSRF checks.
    private val proxyHttpClient: HttpClient = HttpClient(CIO) {
        followRedirects = false
        install(HttpTimeout) {
            requestTimeoutMillis = 15_000
            connectTimeoutMillis = 8_000
            socketTimeoutMillis = 15_000
        }
    }

    val localStreamProxy = LocalStreamProxy(
        httpClient = proxyHttpClient,
        allowedPrivateHostsProvider = { cachedAllowedPrivateHosts },
    )

    val downloadController = DownloadController(
        context = app,
        downloadDao = database.downloadRecordDao(),
        http = httpClient,
    )

    val lanSync = LanSyncCoordinator(
        httpClient = httpClient,
        addonDao = database.addonDao(),
        profileDao = database.profileDao(),
        myListDao = database.myListDao(),
        watchProgressDao = database.watchProgressDao(),
    )

    val trackerAndUpdater = TrackerAndUpdateClient(httpClient)

    fun boot() {
        appScope.launch {
            providerRegistry.ensureBuiltInAddonsSeeded()
            cachedAllowedPrivateHosts = providerRegistry.allowedPrivateHosts()
            localStreamProxy.start()
            crossIdAndSkipClient.ensureMappingWarm()
        }
    }

    suspend fun refreshAllowedPrivateHosts() {
        cachedAllowedPrivateHosts = providerRegistry.allowedPrivateHosts()
    }
}

class ViiApplication : Application() {
    lateinit var container: ViiContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = ViiContainer(this).also { it.boot() }
    }
}
