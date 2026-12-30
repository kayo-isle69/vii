package app.vii.player.data.provider

import app.vii.player.data.local.AddonDao
import app.vii.player.data.local.AddonEntity
import app.vii.player.data.local.ProviderHealthDao
import app.vii.player.data.local.SecurityUtils
import app.vii.player.data.metadata.CrossIdAndSkipClient
import app.vii.player.data.model.AudioPreference
import app.vii.player.data.model.Episode
import app.vii.player.data.model.MediaDetails
import app.vii.player.data.model.MediaItem
import app.vii.player.data.model.StreamSource
import app.vii.player.data.model.SubtitleTrack
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Coordinates pre-enabled open providers, built-in Jellyfin connectors,
 * and user-installed Stremio v3 / vii HTTP addons.
 */
class ProviderRegistry(
    private val http: HttpClient,
    private val addonDao: AddonDao,
    private val healthDao: ProviderHealthDao,
    private val crossIdClient: CrossIdAndSkipClient,
    val failoverEngine: FailoverEngine = FailoverEngine(healthDao),
) {
    private val blenderProvider = BlenderOpenFilmsProvider()
    private val archiveProvider = InternetArchiveProvider(http)
    private val ftaAnimationProvider = M3uIptvProvider(
        id = "builtin:fta_animation",
        name = "Open Free-to-Air Animation (iptv-org)",
        playlistUrl = "https://iptv-org.github.io/iptv/categories/animation.m3u",
        http = http,
    )
    private val ftaClassicProvider = M3uIptvProvider(
        id = "builtin:fta_classic",
        name = "Open Free-to-Air Classic Cinema (iptv-org)",
        playlistUrl = "https://iptv-org.github.io/iptv/categories/classic.m3u",
        http = http,
    )
    private val xtreamInstances = ConcurrentHashMap<String, XtreamCodesProvider>()
    private val m3uInstances = ConcurrentHashMap<String, M3uIptvProvider>()

    suspend fun ensureBuiltInAddonsSeeded() {
        val existing = addonDao.getAll().associateBy { it.id }
        if (blenderProvider.id !in existing) {
            addonDao.upsert(
                AddonEntity(
                    id = blenderProvider.id,
                    name = blenderProvider.name,
                    manifestUrl = "builtin://open-cinema",
                    kind = "BUILTIN",
                    enabled = true,
                    priority = 10,
                ),
            )
        }
        if (archiveProvider.id !in existing) {
            addonDao.upsert(
                AddonEntity(
                    id = archiveProvider.id,
                    name = archiveProvider.name,
                    manifestUrl = "builtin://internet-archive",
                    kind = "BUILTIN",
                    enabled = true,
                    priority = 20,
                ),
            )
        }
        if (ftaAnimationProvider.id !in existing) {
            addonDao.upsert(
                AddonEntity(
                    id = ftaAnimationProvider.id,
                    name = ftaAnimationProvider.name,
                    manifestUrl = "https://iptv-org.github.io/iptv/categories/animation.m3u",
                    kind = "BUILTIN",
                    enabled = true,
                    priority = 22,
                ),
            )
        }
        if (ftaClassicProvider.id !in existing) {
            addonDao.upsert(
                AddonEntity(
                    id = ftaClassicProvider.id,
                    name = ftaClassicProvider.name,
                    manifestUrl = "https://iptv-org.github.io/iptv/categories/classic.m3u",
                    kind = "BUILTIN",
                    enabled = true,
                    priority = 24,
                ),
            )
        }
    }

    suspend fun activeProviders(): List<MediaProvider> {
        ensureBuiltInAddonsSeeded()
        return addonDao.getEnabled().mapNotNull { entity ->
            when (entity.kind) {
                "BUILTIN" -> when (entity.id) {
                    blenderProvider.id -> blenderProvider
                    archiveProvider.id -> archiveProvider
                    ftaAnimationProvider.id -> ftaAnimationProvider
                    ftaClassicProvider.id -> ftaClassicProvider
                    else -> null
                }
                "STREMIO" -> StremioAddonProvider(entity.id, entity.name, entity.manifestUrl, http)
                "VII_HTTP" -> ViiHttpProvider(entity.id, entity.name, entity.manifestUrl, http)
                "JELLYFIN" -> JellyfinProvider(
                    id = entity.id,
                    name = entity.name,
                    serverUrl = entity.manifestUrl,
                    apiKey = entity.authToken.orEmpty(),
                    http = http,
                )
                "M3U_IPTV" -> m3uInstances.getOrPut(entity.id) {
                    M3uIptvProvider(
                        id = entity.id,
                        name = entity.name,
                        playlistUrl = entity.manifestUrl,
                        http = http,
                    )
                }
                "XTREAM" -> {
                    val creds = entity.authToken.orEmpty().split("\n", limit = 2)
                    val user = creds.getOrNull(0).orEmpty()
                    val pass = creds.getOrNull(1).orEmpty()
                    xtreamInstances.getOrPut(entity.id) {
                        XtreamCodesProvider(
                            id = entity.id,
                            name = entity.name,
                            serverUrl = entity.manifestUrl,
                            username = user,
                            password = pass,
                            http = http,
                        )
                    }
                }
                else -> null
            }
        }
    }

    suspend fun allowedPrivateHosts(): Set<String> =
        addonDao.getEnabled()
            .filter { it.kind == "JELLYFIN" || it.kind == "M3U_IPTV" || it.kind == "XTREAM" }
            .mapNotNull { runCatching { URI(it.manifestUrl).host }.getOrNull() }
            .toSet()

    suspend fun installAddonByManifestUrl(rawUrl: String): Result<AddonEntity> {
        val normalized = rawUrl.trim().let {
            if (it.endsWith("/manifest.json")) it else "${it.trimEnd('/')}/manifest.json"
        }
        if (!SecurityUtils.isSafeOutboundUrl(normalized, requireHttps = true)) {
            return Result.failure(IllegalArgumentException("Addon manifest must use a public HTTPS URL."))
        }
        val manifest = runCatching {
            http.get(normalized).body<AddonManifestPreview>()
        }.getOrElse {
            return Result.failure(IllegalStateException("Could not fetch addon manifest at $normalized."))
        }
        val kind = if (manifest.protocol.equals("vii-v1", ignoreCase = true)) "VII_HTTP" else "STREMIO"
        val rawId = manifest.id.trim().ifBlank { normalized.hashCode().toString() }
            .replace(Regex("[^a-zA-Z0-9._:-]"), "_")
        val scopedId = "ext:${kind.lowercase()}:$rawId"
        val entity = AddonEntity(
            id = scopedId,
            name = manifest.name.ifBlank { URI(normalized).host ?: "Custom Addon" },
            manifestUrl = normalized,
            kind = kind,
            enabled = true,
            priority = 50,
        )
        addonDao.upsert(entity)
        return Result.success(entity)
    }

    suspend fun addJellyfinServer(name: String, serverUrl: String, apiKey: String): Result<AddonEntity> {
        val cleanUrl = serverUrl.trim().trimEnd('/')
        val parsed = runCatching { URI(cleanUrl) }.getOrNull()
        if (parsed == null || parsed.scheme !in setOf("http", "https") || parsed.host.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Enter a valid http:// or https:// Jellyfin server URL."))
        }
        val entity = AddonEntity(
            id = "jellyfin:${cleanUrl.hashCode()}",
            name = name.ifBlank { "Jellyfin (${parsed.host})" },
            manifestUrl = cleanUrl,
            kind = "JELLYFIN",
            enabled = true,
            priority = 15,
            authToken = apiKey.trim(),
        )
        addonDao.upsert(entity)
        return Result.success(entity)
    }

    suspend fun addXtreamServer(
        name: String,
        serverUrl: String,
        username: String,
        password: String,
        acceptedLegalTerms: Boolean,
    ): Result<Pair<AddonEntity, XtreamSummary>> {
        if (!acceptedLegalTerms) {
            return Result.failure(
                IllegalArgumentException("Confirm that you are authorized to stream this IPTV service before adding it."),
            )
        }
        val cleanBase = serverUrl.trim().trimEnd('/')
        val parsed = runCatching { URI(cleanBase) }.getOrNull()
        val host = parsed?.host?.lowercase().orEmpty()
        if (parsed == null || parsed.scheme !in setOf("http", "https") || host.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter a valid http:// or https:// Xtream server URL."))
        }
        if (host == "localhost" || host == "127.0.0.1" || host == "169.254.169.254") {
            return Result.failure(IllegalArgumentException("Loopback and metadata addresses are not allowed."))
        }
        val label = name.trim().ifBlank { "IPTV (${parsed.host})" }
        val id = "xtream:${cleanBase.hashCode()}:${username.trim().hashCode()}"
        val provider = XtreamCodesProvider(
            id = id,
            name = label,
            serverUrl = cleanBase,
            username = username.trim(),
            password = password.trim(),
            http = http,
        )
        val summaryRes = withTimeoutOrNull(25_000L) { provider.verifyAndLoad() }
            ?: return Result.failure(IllegalStateException("Timed out after 25s connecting to Xtream player_api.php."))
        val summary = summaryRes.getOrElse { return Result.failure(it) }

        val entity = AddonEntity(
            id = id,
            name = label,
            manifestUrl = cleanBase,
            kind = "XTREAM",
            enabled = true,
            priority = 25,
            authToken = "${username.trim()}\n${password.trim()}",
        )
        xtreamInstances[id] = provider
        addonDao.upsert(entity)
        return Result.success(entity to summary)
    }

    suspend fun addM3uPlaylist(
        name: String,
        playlistUrl: String,
        acceptedLegalTerms: Boolean,
    ): Result<Pair<AddonEntity, String>> {
        if (!acceptedLegalTerms) {
            return Result.failure(
                IllegalArgumentException("Confirm that you are authorized to stream this playlist before adding it."),
            )
        }
        val cleanUrl = playlistUrl.trim()
        // Auto-detect Xtream get.php M3U links and upgrade to full native player_api.php (Live + Movies + Series)!
        val detectedXtream = extractXtreamFromM3uUrl(cleanUrl)
        if (detectedXtream != null) {
            val (srv, usr, pwd) = detectedXtream
            val xtreamAttempt = addXtreamServer(name, srv, usr, pwd, acceptedLegalTerms)
            if (xtreamAttempt.isSuccess) {
                val (entity, summary) = xtreamAttempt.getOrThrow()
                val msg = "${summary.liveCount} Live, ${summary.movieCount} Movies, ${summary.seriesCount} Series"
                return Result.success(entity to msg)
            }
        }

        val parsed = runCatching { URI(cleanUrl) }.getOrNull()
        val host = parsed?.host?.lowercase().orEmpty()
        if (parsed == null || parsed.scheme !in setOf("http", "https") || host.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter a valid http:// or https:// M3U / IPTV playlist URL."))
        }
        if (host == "localhost" || host == "127.0.0.1" || host == "169.254.169.254") {
            return Result.failure(IllegalArgumentException("Loopback and metadata addresses are not allowed."))
        }
        val label = name.trim().ifBlank { "IPTV (${parsed.host})" }
        val id = "m3u:${cleanUrl.hashCode()}"
        val provider = M3uIptvProvider(id = id, name = label, playlistUrl = cleanUrl, http = http)
        val verifiedCount = withTimeoutOrNull(20_000L) { provider.verifyAndLoad() }
            ?: return Result.failure(IllegalStateException("Timed out after 20s fetching the IPTV playlist."))
        val count = verifiedCount.getOrElse { return Result.failure(it) }

        val entity = AddonEntity(
            id = id,
            name = label,
            manifestUrl = cleanUrl,
            kind = "M3U_IPTV",
            enabled = true,
            priority = 30,
        )
        m3uInstances[id] = provider
        addonDao.upsert(entity)
        return Result.success(entity to "$count channels")
    }

    private fun extractXtreamFromM3uUrl(rawUrl: String): Triple<String, String, String>? {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return null
        val query = uri.rawQuery ?: return null
        val params = query.split("&").mapNotNull { kv ->
            val idx = kv.indexOf('=')
            if (idx <= 0) null else {
                val k = URLDecoder.decode(kv.substring(0, idx), "UTF-8").lowercase()
                val v = URLDecoder.decode(kv.substring(idx + 1), "UTF-8")
                k to v
            }
        }.toMap()
        val u = params["username"]?.takeIf { it.isNotBlank() } ?: return null
        val p = params["password"]?.takeIf { it.isNotBlank() } ?: return null
        val portPart = if (uri.port != -1) ":${uri.port}" else ""
        val serverBase = "${uri.scheme}://${uri.host}$portPart"
        return Triple(serverBase, u, p)
    }

    suspend fun getOpenCatalogHighlights(limit: Int = 24): List<MediaItem> = coroutineScope {
        val providers = activeProviders().filter { it.supportsCatalog }
        providers.map { p ->
            val timeoutMs = if (p is M3uIptvProvider || p is XtreamCodesProvider) 18_000L else 6_000L
            async { withTimeoutOrNull(timeoutMs) { p.getFeaturedCatalog(limit) }.orEmpty() }
        }.awaitAll().flatten().distinctBy { it.id }
    }

    suspend fun getIptvHomeRails(): List<Pair<String, List<MediaItem>>> = coroutineScope {
        val providers = activeProviders()
        val xtreamRails = providers.filterIsInstance<XtreamCodesProvider>().flatMap { p ->
            withTimeoutOrNull(20_000L) { p.getGroupedHomeRails(24) }.orEmpty()
        }
        val m3uRails = providers.filterIsInstance<M3uIptvProvider>().flatMap { p ->
            val items = withTimeoutOrNull(18_000L) { p.getFeaturedCatalog(120) }.orEmpty()
            items.groupBy { it.genres.firstOrNull() ?: p.name }.entries.take(8).map { it.key to it.value }
        }
        xtreamRails + m3uRails
    }

    suspend fun getProviderSeriesDetails(item: MediaItem): MediaDetails? {
        val providerId = item.providerId ?: return null
        val xtream = activeProviders().filterIsInstance<XtreamCodesProvider>()
            .firstOrNull { it.id == providerId } ?: return null
        return withTimeoutOrNull(15_000L) { xtream.getSeriesDetails(item) }
    }

    suspend fun searchProviders(query: String): List<MediaItem> = coroutineScope {
        val providers = activeProviders().filter { it.supportsCatalog }
        providers.map { p ->
            val timeoutMs = if (p is M3uIptvProvider || p is XtreamCodesProvider) 15_000L else 5_000L
            async { withTimeoutOrNull(timeoutMs) { p.search(query, 24) }.orEmpty() }
        }.awaitAll().flatten().distinctBy { it.id }
    }

    suspend fun resolveRankedStreams(
        item: MediaItem,
        episode: Episode?,
        preferredAudio: AudioPreference,
        preferredQualityHeight: Int,
    ): List<StreamSource> = coroutineScope {
        val enrichedItem = item.copy(externalIds = crossIdClient.enrichIds(item.externalIds))
        val providers = activeProviders()
        val rawStreams = providers.map { provider ->
            async {
                val start = System.currentTimeMillis()
                val found = withTimeoutOrNull(7_000L) {
                    runCatching { provider.resolveStreams(enrichedItem, episode) }.getOrDefault(emptyList())
                }
                if (found == null) {
                    failoverEngine.recordFailure(provider.id)
                    emptyList()
                } else {
                    if (found.isNotEmpty()) {
                        failoverEngine.recordSuccess(provider.id, System.currentTimeMillis() - start)
                    }
                    found
                }
            }
        }.awaitAll().flatten()

        val healthMap = healthDao.getAll().associateBy { it.providerId }
        failoverEngine.rankStreams(
            sources = rawStreams,
            healthMap = healthMap,
            preferredAudio = preferredAudio,
            preferredQualityHeight = preferredQualityHeight,
        )
    }

    suspend fun resolveExternalSubtitles(item: MediaItem, episode: Episode?): List<SubtitleTrack> = coroutineScope {
        val enrichedItem = item.copy(externalIds = crossIdClient.enrichIds(item.externalIds))
        activeProviders().map { provider ->
            async {
                withTimeoutOrNull(5_000L) {
                    runCatching { provider.resolveSubtitles(enrichedItem, episode) }.getOrDefault(emptyList())
                }.orEmpty()
            }
        }.awaitAll().flatten().distinctBy { it.url }
    }
}
