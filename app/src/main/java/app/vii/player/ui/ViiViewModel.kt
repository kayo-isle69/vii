package app.vii.player.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.vii.player.ViiContainer
import app.vii.player.data.local.AddonEntity
import app.vii.player.data.local.AppSettings
import app.vii.player.data.local.DownloadRecordEntity
import app.vii.player.data.local.MyListEntity
import app.vii.player.data.local.ProfileEntity
import app.vii.player.data.local.SearchHistoryEntity
import app.vii.player.data.local.SecurityUtils
import app.vii.player.data.local.WatchProgressEntity
import app.vii.player.data.model.AudioPreference
import app.vii.player.data.model.ContinueWatchingCard
import app.vii.player.data.model.Episode
import app.vii.player.data.model.ExternalIds
import app.vii.player.data.model.MediaDetails
import app.vii.player.data.model.MediaItem
import app.vii.player.data.model.MediaType
import app.vii.player.data.model.MediaUniverse
import app.vii.player.data.model.SkipInterval
import app.vii.player.data.model.StreamSource
import app.vii.player.data.model.SubtitleStyle
import app.vii.player.data.model.SubtitleTrack
import app.vii.player.data.provider.M3uPlaylistParser
import app.vii.player.sync.AppReleaseInfo
import app.vii.player.sync.PairingSession
import app.vii.player.ui.screens.ContentRail
import app.vii.player.ui.screens.HomeUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ActivePlaybackSession(
    val item: MediaItem,
    val episode: Episode,
    val allEpisodes: List<Episode>,
    val rankedSources: List<StreamSource>,
    val externalSubtitles: List<SubtitleTrack>,
    val skipIntervals: List<SkipInterval>,
    val initialPositionMs: Long,
)

class ViiViewModel(private val c: ViiContainer) : ViewModel() {

    val settings: StateFlow<AppSettings> = c.preferences.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppSettings(),
    )

    val profiles: StateFlow<List<ProfileEntity>> = c.database.profileDao().observeAll().stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList(),
    )

    val addons: StateFlow<List<AddonEntity>> = c.database.addonDao().observeAll().stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList(),
    )

    @Suppress("OPT_IN_USAGE")
    val continueWatching: StateFlow<List<ContinueWatchingCard>> = settings
        .flatMapLatest { s -> c.database.watchProgressDao().observeContinueWatching(s.activeProfileId) }
        .combine(MutableStateFlow(Unit)) { list, _ ->
            list.filter { !it.completed }.map { w ->
                ContinueWatchingCard(
                    mediaId = w.mediaId,
                    title = w.title,
                    type = runCatching { MediaType.valueOf(w.mediaType) }.getOrDefault(MediaType.ANIME),
                    episodeId = w.episodeId,
                    seasonNumber = w.seasonNumber,
                    episodeNumber = w.episodeNumber,
                    backdropUrl = w.backdropUrl,
                    positionMs = w.positionMs,
                    durationMs = w.durationMs,
                    updatedAtEpochMs = w.updatedAtEpochMs,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    @Suppress("OPT_IN_USAGE")
    val myList: StateFlow<List<MediaItem>> = settings
        .flatMapLatest { s -> c.database.myListDao().observeForProfile(s.activeProfileId) }
        .combine(MutableStateFlow(Unit)) { list, _ ->
            list.map { e ->
                MediaItem(
                    id = e.mediaId,
                    title = e.title,
                    type = runCatching { MediaType.valueOf(e.mediaType) }.getOrDefault(MediaType.ANIME),
                    year = e.year,
                    posterUrl = e.posterUrl,
                    backdropUrl = e.posterUrl,
                    externalIds = ExternalIds.fromCanonicalMediaId(e.mediaId),
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    @Suppress("OPT_IN_USAGE")
    val downloads: StateFlow<List<DownloadRecordEntity>> = settings
        .flatMapLatest { s -> c.database.downloadRecordDao().observeForProfile(s.activeProfileId) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    @Suppress("OPT_IN_USAGE")
    val recentSearches: StateFlow<List<String>> = settings
        .flatMapLatest { s -> c.database.searchHistoryDao().observeRecent(s.activeProfileId) }
        .combine(MutableStateFlow(Unit)) { list, _ -> list.map { it.query } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _homeState = MutableStateFlow(HomeUiState())
    val homeState: StateFlow<HomeUiState> = combine(
        _homeState,
        continueWatching,
        myList,
        addons,
    ) { home, cw, saved, installedAddons ->
        val extraRails = if (saved.isNotEmpty() && home.rails.none { it.id == "my_list" }) {
            home.rails + ContentRail("my_list", "My List", saved)
        } else home.rails
        home.copy(
            continueWatching = cw,
            rails = extraRails,
            myListIds = saved.map { it.id }.toSet(),
            hasIptvEnabled = installedAddons.any {
                (it.kind == "M3U_IPTV" || it.kind == "XTREAM" || it.id.startsWith("builtin:fta_")) && it.enabled
            },
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, HomeUiState())

    private val _details = MutableStateFlow<MediaDetails?>(null)
    val details: StateFlow<MediaDetails?> = _details.asStateFlow()

    private val _detailsProgress = MutableStateFlow<WatchProgressEntity?>(null)
    val detailsProgress: StateFlow<WatchProgressEntity?> = _detailsProgress.asStateFlow()

    private val _isDetailsLoading = MutableStateFlow(false)
    val isDetailsLoading: StateFlow<Boolean> = _isDetailsLoading.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchType = MutableStateFlow<MediaType?>(null)
    val searchType: StateFlow<MediaType?> = _searchType.asStateFlow()

    private val _searchGenre = MutableStateFlow<String?>(null)
    val searchGenre: StateFlow<String?> = _searchGenre.asStateFlow()

    private val _searchResults = MutableStateFlow<List<MediaItem>>(emptyList())
    val searchResults: StateFlow<List<MediaItem>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _activePlayback = MutableStateFlow<ActivePlaybackSession?>(null)
    val activePlayback: StateFlow<ActivePlaybackSession?> = _activePlayback.asStateFlow()

    private val _pairingSession = MutableStateFlow<PairingSession?>(null)
    val pairingSession: StateFlow<PairingSession?> = _pairingSession.asStateFlow()

    private val _latestRelease = MutableStateFlow<AppReleaseInfo?>(null)
    val latestRelease: StateFlow<AppReleaseInfo?> = _latestRelease.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var searchJob: Job? = null

    init {
        c.downloadController.attachProgressSync(viewModelScope)
        viewModelScope.launch {
            if (c.database.profileDao().getAll().isEmpty()) {
                c.database.profileDao().upsert(ProfileEntity(id = "default", name = "Main"))
            }
            loadHome(settings.first().activeUniverse)
        }
    }

    fun selectUniverse(universe: MediaUniverse) {
        viewModelScope.launch {
            c.preferences.setActiveUniverse(universe)
            loadHome(universe)
        }
    }

    fun loadHome(universe: MediaUniverse = settings.value.activeUniverse) {
        viewModelScope.launch {
            _homeState.value = _homeState.value.copy(universe = universe, isLoading = true, errorMessage = null)
            val tmdb = settings.value.tmdbToken
            val result = runCatching {
                supervisorScope {
                    if (universe == MediaUniverse.IPTV) {
                        c.providerRegistry.getIptvHomeRails().mapIndexed { idx, (railTitle, channels) ->
                            ContentRail("iptv_rail_${idx}_$railTitle", railTitle, channels)
                        }
                    } else {
                        val openHighlightsDef = async { runCatching { c.providerRegistry.getOpenCatalogHighlights(24) }.getOrDefault(emptyList()) }
                        if (universe == MediaUniverse.ANIME) {
                            val trendingDef = async { runCatching { c.aniListClient.getTrending(16) }.getOrDefault(emptyList()) }
                            val airingDef = async { runCatching { c.aniListClient.getAiringNow(16) }.getOrDefault(emptyList()) }
                            val actionDef = async { runCatching { c.aniListClient.getByGenre("Action", 14) }.getOrDefault(emptyList()) }
                            val fantasyDef = async { runCatching { c.aniListClient.getByGenre("Fantasy", 14) }.getOrDefault(emptyList()) }
                            val allOpen = openHighlightsDef.await()
                            val openItems = allOpen.filter { it.type == MediaType.ANIME && "IPTV" !in it.genres }
                            val iptvItems = allOpen.filter { "IPTV" in it.genres }
                            buildList {
                                if (iptvItems.isNotEmpty()) add(ContentRail("iptv_live", "IPTV & playlists", iptvItems))
                                if (openItems.isNotEmpty()) add(ContentRail("open_ready", "Ready to watch (Open Cinema)", openItems))
                                trendingDef.await().takeIf { it.isNotEmpty() }?.let { add(ContentRail("trending", "Trending", it)) }
                                airingDef.await().takeIf { it.isNotEmpty() }?.let { add(ContentRail("new_episodes", "New episodes", it)) }
                                actionDef.await().takeIf { it.isNotEmpty() }?.let { add(ContentRail("genre_action", "Action", it)) }
                                fantasyDef.await().takeIf { it.isNotEmpty() }?.let { add(ContentRail("genre_fantasy", "Fantasy", it)) }
                            }
                        } else {
                            val moviesDef = async { runCatching { c.liveActionClient.getTrendingMovies(tmdb) }.getOrDefault(emptyList()) }
                            val seriesDef = async { runCatching { c.liveActionClient.getTrendingSeries(tmdb) }.getOrDefault(emptyList()) }
                            val allOpen = openHighlightsDef.await()
                            val openItems = allOpen.filter { it.type != MediaType.ANIME && "IPTV" !in it.genres }
                            val iptvItems = allOpen.filter { "IPTV" in it.genres }
                            buildList {
                                if (iptvItems.isNotEmpty()) add(ContentRail("iptv_live", "IPTV & playlists", iptvItems))
                                if (openItems.isNotEmpty()) add(ContentRail("open_ready", "Ready to watch (Public Domain & Open)", openItems))
                                moviesDef.await().takeIf { it.isNotEmpty() }?.let { add(ContentRail("trending_movies", "Trending movies", it)) }
                                seriesDef.await().takeIf { it.isNotEmpty() }?.let { add(ContentRail("trending_series", "Trending series", it)) }
                            }
                        }
                    }
                }
            }

            result.onSuccess { rails ->
                val hero = rails.firstOrNull()?.items?.firstOrNull()
                _homeState.value = _homeState.value.copy(
                    universe = universe,
                    isLoading = false,
                    heroItem = hero,
                    rails = rails,
                )
            }.onFailure { err ->
                _homeState.value = _homeState.value.copy(
                    universe = universe,
                    isLoading = false,
                    errorMessage = err.message ?: "Check your network connection and tap Retry.",
                )
            }
        }
    }

    fun openDetails(item: MediaItem) {
        viewModelScope.launch {
            _isDetailsLoading.value = true
            _details.value = null
            val loaded = c.providerRegistry.getProviderSeriesDetails(item)
                ?: if (item.type == MediaType.ANIME && item.externalIds.anilistId != null) {
                    c.aniListClient.getDetails(item.externalIds.anilistId)
                } else {
                    c.liveActionClient.getDetails(item, settings.value.tmdbToken)
                }
                ?: MediaDetails(
                    item = item,
                    seasons = listOf(1),
                    episodesBySeason = mapOf(1 to listOf(Episode("${item.id}:1:1", 1, 1, item.title, item.synopsis, item.backdropUrl))),
                )
            _details.value = loaded
            _detailsProgress.value = c.database.watchProgressDao().get(settings.value.activeProfileId, loaded.item.id)
            _isDetailsLoading.value = false
        }
    }

    fun startPlayback(item: MediaItem, episode: Episode? = null, allEpisodes: List<Episode> = emptyList()) {
        viewModelScope.launch {
            val s = settings.value
            val targetEp = episode ?: Episode("${item.id}:1:1", 1, 1, item.title, item.synopsis, item.backdropUrl)
            val epList = allEpisodes.ifEmpty { listOf(targetEp) }

            val streamsDef = async {
                c.providerRegistry.resolveRankedStreams(
                    item = item,
                    episode = targetEp,
                    preferredAudio = s.preferredAudio,
                    preferredQualityHeight = s.preferredQualityHeight,
                )
            }
            val subsDef = async { c.providerRegistry.resolveExternalSubtitles(item, targetEp) }
            val skipDef = async {
                c.crossIdAndSkipClient.fetchSkipIntervals(item.externalIds, targetEp.seasonNumber, targetEp.episodeNumber)
            }
            val savedPos = c.database.watchProgressDao().get(s.activeProfileId, item.id)
                ?.takeIf { it.episodeId == targetEp.id && !it.completed }?.positionMs ?: 0L

            val ranked = streamsDef.await()
            if (ranked.isEmpty()) {
                _statusMessage.value = "No playable sources found for ${item.title}. Add a compatible provider in Settings or pick an Open Cinema / Internet Archive title."
                return@launch
            }
            _activePlayback.value = ActivePlaybackSession(
                item = item,
                episode = targetEp,
                allEpisodes = epList,
                rankedSources = ranked,
                externalSubtitles = subsDef.await(),
                skipIntervals = skipDef.await(),
                initialPositionMs = savedPos,
            )
        }
    }

    fun closePlayback() {
        _activePlayback.value = null
    }

    fun playNextEpisode() {
        val current = _activePlayback.value ?: return
        val idx = current.allEpisodes.indexOfFirst { it.id == current.episode.id }
        val next = current.allEpisodes.getOrNull(idx + 1) ?: return
        startPlayback(current.item, next, current.allEpisodes)
    }

    fun playOfflineDownload(record: DownloadRecordEntity) {
        val item = MediaItem(
            id = record.mediaId,
            title = record.title,
            type = MediaType.MOVIE,
            externalIds = ExternalIds.fromCanonicalMediaId(record.mediaId),
        )
        val ep = Episode(
            id = record.downloadId,
            seasonNumber = 1,
            episodeNumber = 1,
            title = record.episodeLabel,
        )
        val offlineSource = StreamSource(
            id = record.downloadId,
            providerId = "offline",
            providerName = "Offline download",
            title = "${record.title} · ${record.qualityHeight}p (Offline)",
            url = record.streamUrl,
            qualityHeight = record.qualityHeight,
        )
        _activePlayback.value = ActivePlaybackSession(
            item = item,
            episode = ep,
            allEpisodes = listOf(ep),
            rankedSources = listOf(offlineSource),
            externalSubtitles = emptyList(),
            skipIntervals = emptyList(),
            initialPositionMs = 0L,
        )
    }

    fun saveWatchProgress(session: ActivePlaybackSession, positionMs: Long, durationMs: Long) {
        val s = settings.value
        val completed = durationMs > 0L && (positionMs.toFloat() / durationMs.toFloat()) >= 0.90f
        viewModelScope.launch {
            c.database.watchProgressDao().upsert(
                WatchProgressEntity(
                    profileId = s.activeProfileId,
                    mediaId = session.item.id,
                    title = session.item.title,
                    mediaType = session.item.type.name,
                    episodeId = session.episode.id,
                    seasonNumber = session.episode.seasonNumber,
                    episodeNumber = session.episode.episodeNumber,
                    backdropUrl = session.item.backdropUrl ?: session.item.posterUrl,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    completed = completed,
                    updatedAtEpochMs = System.currentTimeMillis(),
                ),
            )
            if (completed) {
                if (s.autoDeleteWatchedDownloads) {
                    val epLabel = "S${session.episode.seasonNumber} E${session.episode.episodeNumber}"
                    downloads.value
                        .filter { it.mediaId == session.item.id && it.episodeLabel == epLabel }
                        .forEach { c.downloadController.removeDownload(it.downloadId) }
                }
                // Optional AniList sync if the active profile has an OAuth token configured.
                val profile = c.database.profileDao().getById(s.activeProfileId)
                val anilistId = session.item.externalIds.anilistId
                if (!profile?.anilistToken.isNullOrBlank() && anilistId != null) {
                    c.trackerAndUpdater.syncAniListProgress(
                        oauthToken = profile!!.anilistToken!!,
                        anilistMediaId = anilistId,
                        episodeProgress = session.episode.episodeNumber,
                    )
                }
            }
        }
    }

    fun toggleMyList(item: MediaItem) {
        val profileId = settings.value.activeProfileId
        viewModelScope.launch {
            val exists = myList.value.any { it.id == item.id }
            if (exists) {
                c.database.myListDao().delete(profileId, item.id)
            } else {
                c.database.myListDao().upsert(
                    MyListEntity(
                        profileId = profileId,
                        mediaId = item.id,
                        title = item.title,
                        mediaType = item.type.name,
                        posterUrl = item.posterUrl,
                        year = item.year,
                        addedAtEpochMs = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    fun downloadEpisode(item: MediaItem, episode: Episode) {
        viewModelScope.launch {
            val s = settings.value
            val ranked = c.providerRegistry.resolveRankedStreams(item, episode, s.preferredAudio, s.preferredQualityHeight)
            val best = ranked.firstOrNull()
            if (best == null) {
                _statusMessage.value = "No downloadable stream available for ${item.title}."
                return@launch
            }
            val result = c.downloadController.enqueueDownload(
                profileId = s.activeProfileId,
                mediaId = item.id,
                title = item.title,
                episodeLabel = "S${episode.seasonNumber} E${episode.episodeNumber}",
                source = best,
                subtitle = best.subtitles.firstOrNull(),
                wifiOnly = s.wifiOnlyDownloads,
            )
            _statusMessage.value = result.fold(
                onSuccess = { "Queued ${item.title} (${best.qualityHeight}p) for offline viewing." },
                onFailure = { it.message ?: "Download could not be started." },
            )
        }
    }

    fun removeDownload(downloadId: String) {
        viewModelScope.launch { c.downloadController.removeDownload(downloadId) }
    }

    fun dismissStatusMessage() {
        _statusMessage.value = null
    }

    fun updateSearch(query: String? = null, type: MediaType? = _searchType.value, genre: String? = _searchGenre.value) {
        if (query != null) _searchQuery.value = query
        _searchType.value = type
        _searchGenre.value = genre

        val q = _searchQuery.value.trim()
        searchJob?.cancel()
        if (q.isEmpty()) {
            _searchResults.value = emptyList()
            _isSearching.value = false
            return
        }
        searchJob = viewModelScope.launch {
            delay(280L)
            _isSearching.value = true
            c.database.searchHistoryDao().upsert(
                SearchHistoryEntity(settings.value.activeProfileId, q, System.currentTimeMillis()),
            )
            val merged = supervisorScope {
                val animeDef = async {
                    if (type == null || type == MediaType.ANIME) {
                        runCatching { c.aniListClient.search(q, genre) }.getOrDefault(emptyList())
                    } else emptyList()
                }
                val liveDef = async {
                    if (type == null || type != MediaType.ANIME) {
                        runCatching { c.liveActionClient.search(q, type, settings.value.tmdbToken) }.getOrDefault(emptyList())
                    } else emptyList()
                }
                val openDef = async {
                    runCatching { c.providerRegistry.searchProviders(q) }.getOrDefault(emptyList())
                }
                (openDef.await() + animeDef.await() + liveDef.await())
                    .filter { type == null || it.type == type || "IPTV" in it.genres }
                    .filter { genre == null || it.genres.any { g -> g.equals(genre, true) } }
                    .distinctBy { it.id }
            }
            _searchResults.value = merged
            _isSearching.value = false
        }
    }

    fun selectProfile(profileId: String, pinAttempt: String? = null) {
        viewModelScope.launch {
            val profile = c.database.profileDao().getById(profileId) ?: return@launch
            if (profile.pinHash != null) {
                if (pinAttempt.isNullOrBlank() || !SecurityUtils.verifyPin(pinAttempt, profile.pinHash)) {
                    _statusMessage.value = "Incorrect PIN for profile \"${profile.name}\"."
                    return@launch
                }
            }
            c.preferences.setActiveProfile(profileId)
            _statusMessage.value = "Switched to profile \"${profile.name}\"."
        }
    }

    fun createProfile(name: String, pin: String) {
        viewModelScope.launch {
            val hash = if (pin.isNotBlank()) {
                runCatching { SecurityUtils.hashPin(pin) }.getOrElse {
                    _statusMessage.value = it.message
                    return@launch
                }
            } else null
            val id = "profile_${System.currentTimeMillis()}"
            c.database.profileDao().upsert(ProfileEntity(id = id, name = name, pinHash = hash))
            c.preferences.setActiveProfile(id)
            _statusMessage.value = "Created profile \"$name\"."
        }
    }

    fun installAddon(url: String) {
        viewModelScope.launch {
            val res = c.providerRegistry.installAddonByManifestUrl(url)
            _statusMessage.value = res.fold(
                onSuccess = { "Installed provider \"${it.name}\"." },
                onFailure = { it.message ?: "Failed to install addon." },
            )
        }
    }

    fun addJellyfin(name: String, url: String, apiKey: String) {
        viewModelScope.launch {
            val res = c.providerRegistry.addJellyfinServer(name, url, apiKey)
            c.refreshAllowedPrivateHosts()
            _statusMessage.value = res.fold(
                onSuccess = { "Connected Jellyfin server \"${it.name}\"." },
                onFailure = { it.message ?: "Could not add Jellyfin server." },
            )
        }
    }

    fun addM3uPlaylist(name: String, url: String, acceptedLegalTerms: Boolean) {
        viewModelScope.launch {
            _statusMessage.value = "Connecting and verifying IPTV service..."
            val res = c.providerRegistry.addM3uPlaylist(name, url, acceptedLegalTerms)
            c.refreshAllowedPrivateHosts()
            _statusMessage.value = res.fold(
                onSuccess = { (entity, summaryText) ->
                    c.preferences.setActiveUniverse(MediaUniverse.IPTV)
                    loadHome(MediaUniverse.IPTV)
                    "Connected \"${entity.name}\" ($summaryText). Open Home -> IPTV or Search to browse."
                },
                onFailure = { it.message ?: "Could not load M3U / IPTV playlist." },
            )
        }
    }

    fun addXtreamIptv(
        name: String,
        serverUrl: String,
        username: String,
        password: String,
        acceptedLegalTerms: Boolean,
    ) {
        if (serverUrl.isBlank() || username.isBlank() || password.isBlank()) {
            _statusMessage.value = "Enter Xtream Server URL, username, and password."
            return
        }
        viewModelScope.launch {
            _statusMessage.value = "Signing into Xtream player_api.php (Live, Movies & Series)..."
            val res = c.providerRegistry.addXtreamServer(name, serverUrl, username, password, acceptedLegalTerms)
            c.refreshAllowedPrivateHosts()
            _statusMessage.value = res.fold(
                onSuccess = { (entity, summary) ->
                    c.preferences.setActiveUniverse(MediaUniverse.IPTV)
                    loadHome(MediaUniverse.IPTV)
                    "Connected \"${entity.name}\": ${summary.liveCount} Live, ${summary.movieCount} Movies, ${summary.seriesCount} Series."
                },
                onFailure = { err ->
                    // Fallback to standard get.php M3U if provider only supports M3U
                    val fallbackUrl = M3uPlaylistParser.buildXtreamM3uUrl(serverUrl, username, password)
                    val m3uRes = c.providerRegistry.addM3uPlaylist(name.ifBlank { "IPTV" }, fallbackUrl, acceptedLegalTerms)
                    m3uRes.fold(
                        onSuccess = { (entity, summaryText) ->
                            c.preferences.setActiveUniverse(MediaUniverse.IPTV)
                            loadHome(MediaUniverse.IPTV)
                            "Connected \"${entity.name}\" via M3U ($summaryText)."
                        },
                        onFailure = { err.message ?: "Could not connect to Xtream IPTV server." },
                    )
                },
            )
        }
    }

    fun toggleAddon(id: String, enabled: Boolean) {
        viewModelScope.launch {
            c.database.addonDao().setEnabled(id, enabled)
            c.refreshAllowedPrivateHosts()
            loadHome()
        }
    }

    fun deleteAddon(id: String) {
        viewModelScope.launch {
            c.database.addonDao().delete(id)
            c.refreshAllowedPrivateHosts()
            loadHome()
        }
    }

    fun startTvReceiver() {
        viewModelScope.launch {
            _pairingSession.value = c.lanSync.startReceiver()
        }
    }

    fun stopTvReceiver() {
        c.lanSync.stopReceiver()
        _pairingSession.value = null
    }

    fun beamToTv(hostPort: String, code: String) {
        viewModelScope.launch {
            val res = c.lanSync.beamToTv(hostPort, code)
            _statusMessage.value = res.fold(onSuccess = { it }, onFailure = { it.message })
        }
    }

    fun saveTmdbToken(token: String) {
        viewModelScope.launch {
            c.preferences.setTmdbToken(token)
            _statusMessage.value = if (token.isBlank()) "Reverted to keyless Cinemeta metadata." else "Saved TMDB metadata token."
        }
    }

    fun saveCloudUrl(url: String) {
        viewModelScope.launch {
            c.preferences.setCloudSyncUrl(url)
            _statusMessage.value = "Updated optional cloud sync endpoint."
        }
    }

    fun updatePlaybackPrefs(audio: AudioPreference, quality: Int, autoNext: Boolean) {
        viewModelScope.launch { c.preferences.setPlaybackPreferences(audio, quality, autoNext) }
    }

    fun updateDownloadPrefs(wifiOnly: Boolean, autoDelete: Boolean) {
        viewModelScope.launch { c.preferences.setDownloadOptions(wifiOnly, autoDelete) }
    }

    fun updateSubtitleStyle(style: SubtitleStyle) {
        viewModelScope.launch { c.preferences.setSubtitleStyle(style) }
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            val info = c.trackerAndUpdater.checkLatestRelease()
            _latestRelease.value = info
            _statusMessage.value = when {
                info == null -> "Could not reach GitHub Releases. Try again when online."
                info.isNewer -> "New version ${info.tagName} is available on GitHub Releases."
                else -> "vii is up to date."
            }
        }
    }

    override fun onCleared() {
        c.lanSync.stopReceiver()
        super.onCleared()
    }

    class Factory(private val container: ViiContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ViiViewModel(container) as T
    }
}
