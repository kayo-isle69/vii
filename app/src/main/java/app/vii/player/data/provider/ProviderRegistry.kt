package app.vii.player.data.provider

import app.vii.player.data.local.AddonDao
import app.vii.player.data.local.AddonEntity
import app.vii.player.data.local.ProviderHealthDao
import app.vii.player.data.local.SecurityUtils
import app.vii.player.data.metadata.CrossIdAndSkipClient
import app.vii.player.data.model.AudioPreference
import app.vii.player.data.model.Episode
import app.vii.player.data.model.MediaItem
import app.vii.player.data.model.StreamSource
import app.vii.player.data.model.SubtitleTrack
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import java.net.URI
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
    }

    suspend fun activeProviders(): List<MediaProvider> {
        ensureBuiltInAddonsSeeded()
        return addonDao.getEnabled().mapNotNull { entity ->
            when (entity.kind) {
                "BUILTIN" -> when (entity.id) {
                    blenderProvider.id -> blenderProvider
                    archiveProvider.id -> archiveProvider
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
                "M3U_IPTV" -> M3uIptvProvider(
                    id = entity.id,
                    name = entity.name,
                    playlistUrl = entity.manifestUrl,
                    http = http,
                )
                else -> null
            }
        }
    }

    suspend fun allowedPrivateHosts(): Set<String> =
        addonDao.getEnabled()
            .filter { it.kind == "JELLYFIN" || it.kind == "M3U_IPTV" }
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

    suspend fun addM3uPlaylist(
        name: String,
        playlistUrl: String,
        acceptedLegalTerms: Boolean,
    ): Result<Pair<AddonEntity, Int>> {
        if (!acceptedLegalTerms) {
            return Result.failure(
                IllegalArgumentException("Confirm that you are authorized to stream this playlist before adding it."),
            )
        }
        val cleanUrl = playlistUrl.trim()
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
        addonDao.upsert(entity)
        return Result.success(entity to count)
    }

    suspend fun getOpenCatalogHighlights(limit: Int = 24): List<MediaItem> = coroutineScope {
        val providers = activeProviders().filter { it.supportsCatalog }
        providers.map { p ->
            val timeoutMs = if (p is M3uIptvProvider) 18_000L else 6_000L
            async { withTimeoutOrNull(timeoutMs) { p.getFeaturedCatalog(limit) }.orEmpty() }
        }.awaitAll().flatten().distinctBy { it.id }
    }

    suspend fun getIptvChannelsByGroup(limitPerProvider: Int = 120): Map<String, List<MediaItem>> = coroutineScope {
        val iptvProviders = activeProviders().filterIsInstance<M3uIptvProvider>()
        val items = iptvProviders.map { p ->
            async { withTimeoutOrNull(18_000L) { p.getFeaturedCatalog(limitPerProvider) }.orEmpty() }
        }.awaitAll().flatten()
        items.groupBy { it.genres.firstOrNull() ?: "IPTV" }
    }

    suspend fun searchProviders(query: String): List<MediaItem> = coroutineScope {
        val providers = activeProviders().filter { it.supportsCatalog }
        providers.map { p ->
            async { withTimeoutOrNull(4_000L) { p.search(query, 10) }.orEmpty() }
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
