package app.vii.player

import android.app.PictureInPictureParams
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.vii.player.data.model.ExternalIds
import app.vii.player.data.model.MediaItem
import app.vii.player.player.ViiPlayerScreen
import app.vii.player.ui.ViiAppShell
import app.vii.player.ui.ViiDestination
import app.vii.player.ui.ViiViewModel
import app.vii.player.ui.screens.DetailsScreen
import app.vii.player.ui.screens.HomeScreen
import app.vii.player.ui.screens.MyListScreen
import app.vii.player.ui.screens.SearchScreen
import app.vii.player.ui.screens.SettingsScreen
import app.vii.player.ui.theme.ViiColors
import app.vii.player.ui.theme.ViiSpacing
import app.vii.player.ui.theme.ViiTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ViiViewModel by viewModels {
        ViiViewModel.Factory((application as ViiApplication).container)
    }

    private val voiceSearchLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            viewModel.updateSearch(query = spoken)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as ViiApplication).container

        setContent {
            ViiTheme {
                var currentDest by rememberSaveable { mutableStateOf(ViiDestination.HOME) }
                var showingDetails by rememberSaveable { mutableStateOf(false) }

                val settings by viewModel.settings.collectAsState()
                val homeState by viewModel.homeState.collectAsState()
                val details by viewModel.details.collectAsState()
                val detailsProgress by viewModel.detailsProgress.collectAsState()
                val isDetailsLoading by viewModel.isDetailsLoading.collectAsState()
                val myList by viewModel.myList.collectAsState()
                val downloads by viewModel.downloads.collectAsState()
                val profiles by viewModel.profiles.collectAsState()
                val addons by viewModel.addons.collectAsState()
                val pairing by viewModel.pairingSession.collectAsState()
                val release by viewModel.latestRelease.collectAsState()
                val statusMessage by viewModel.statusMessage.collectAsState()
                val searchQuery by viewModel.searchQuery.collectAsState()
                val searchType by viewModel.searchType.collectAsState()
                val searchGenre by viewModel.searchGenre.collectAsState()
                val searchResults by viewModel.searchResults.collectAsState()
                val recentSearches by viewModel.recentSearches.collectAsState()
                val isSearching by viewModel.isSearching.collectAsState()
                val activePlayback by viewModel.activePlayback.collectAsState()

                val playback = activePlayback
                Box(Modifier.fillMaxSize()) {
                    if (playback != null) {
                        BackHandler { viewModel.closePlayback() }
                        key(playback.episode.id) {
                            ViiPlayerScreen(
                                title = playback.item.title,
                                subtitleLabel = "S${playback.episode.seasonNumber} · E${playback.episode.episodeNumber} · ${playback.episode.title}",
                                rankedSources = playback.rankedSources,
                                externalSubtitles = playback.externalSubtitles,
                                skipIntervals = playback.skipIntervals,
                                initialPositionMs = playback.initialPositionMs,
                                subtitleStyle = settings.subtitleStyle,
                                autoPlayNext = settings.autoPlayNextEpisode,
                                hasNextEpisode = playback.allEpisodes.indexOfFirst { it.id == playback.episode.id } in 0 until (playback.allEpisodes.size - 1),
                                localProxy = container.localStreamProxy,
                                failoverEngine = container.failoverEngine,
                                httpClient = container.httpClient,
                                onSubtitleStyleChange = viewModel::updateSubtitleStyle,
                                onProgressSave = { pos, dur -> viewModel.saveWatchProgress(playback, pos, dur) },
                                onNextEpisode = viewModel::playNextEpisode,
                                onEnterPip = ::enterPipSafely,
                                onBack = viewModel::closePlayback,
                            )
                        }
                    } else if (showingDetails && (isDetailsLoading || details != null)) {
                        BackHandler { showingDetails = false }
                        val allEps = details?.episodesBySeason?.values?.flatten().orEmpty()
                        val resumeEp = detailsProgress?.let { prog ->
                            allEps.firstOrNull { it.id == prog.episodeId || (it.seasonNumber == prog.seasonNumber && it.episodeNumber == prog.episodeNumber) }
                        }
                        val watchedIds = detailsProgress?.takeIf { it.completed }?.episodeId?.let(::setOf).orEmpty()
                        DetailsScreen(
                            details = details,
                            isLoading = isDetailsLoading,
                            inMyList = details?.item?.id in homeState.myListIds,
                            watchedEpisodeIds = watchedIds,
                            resumeEpisode = resumeEp,
                            onBack = { showingDetails = false },
                            onPlayEpisode = { item, ep ->
                                viewModel.startPlayback(item, ep, allEps)
                            },
                            onDownloadEpisode = viewModel::downloadEpisode,
                            onToggleMyList = viewModel::toggleMyList,
                            onOpenSimilar = { sim -> viewModel.openDetails(sim) },
                        )
                    } else {
                        if (showingDetails) showingDetails = false
                        ViiAppShell(
                            current = currentDest,
                            onSelect = { currentDest = it },
                        ) {
                            when (currentDest) {
                                ViiDestination.HOME -> HomeScreen(
                                    state = homeState,
                                    onSelectUniverse = viewModel::selectUniverse,
                                    onOpenDetails = { item ->
                                        if ("Live" in item.genres) {
                                            viewModel.startPlayback(item)
                                        } else {
                                            viewModel.openDetails(item)
                                            showingDetails = true
                                        }
                                    },
                                    onPlayItem = { item -> viewModel.startPlayback(item) },
                                    onResumeCard = { card ->
                                        val stub = MediaItem(
                                            id = card.mediaId,
                                            title = card.title,
                                            type = card.type,
                                            backdropUrl = card.backdropUrl,
                                            externalIds = ExternalIds.fromCanonicalMediaId(card.mediaId),
                                        )
                                        viewModel.openDetails(stub)
                                        showingDetails = true
                                    },
                                    onToggleMyList = viewModel::toggleMyList,
                                    onRefresh = { viewModel.loadHome() },
                                )

                                ViiDestination.SEARCH -> SearchScreen(
                                    query = searchQuery,
                                    selectedType = searchType,
                                    selectedGenre = searchGenre,
                                    recentSearches = recentSearches,
                                    results = searchResults,
                                    isSearching = isSearching,
                                    onQueryChange = { viewModel.updateSearch(query = it) },
                                    onTypeChange = { viewModel.updateSearch(type = it) },
                                    onGenreChange = { viewModel.updateSearch(genre = it) },
                                    onVoiceSearch = ::launchVoiceSearch,
                                    onOpenDetails = { item ->
                                        if ("Live" in item.genres) {
                                            viewModel.startPlayback(item)
                                        } else {
                                            viewModel.openDetails(item)
                                            showingDetails = true
                                        }
                                    },
                                )

                                ViiDestination.MY_LIST -> MyListScreen(
                                    items = myList,
                                    downloads = downloads,
                                    onOpenDetails = { item ->
                                        if ("Live" in item.genres) {
                                            viewModel.startPlayback(item)
                                        } else {
                                            viewModel.openDetails(item)
                                            showingDetails = true
                                        }
                                    },
                                    onPlayDownload = viewModel::playOfflineDownload,
                                    onRemoveDownload = viewModel::removeDownload,
                                    onBrowseHome = { currentDest = ViiDestination.HOME },
                                )

                                ViiDestination.SETTINGS -> SettingsScreen(
                                    settings = settings,
                                    profiles = profiles,
                                    addons = addons,
                                    pairingSession = pairing,
                                    latestRelease = release,
                                    statusMessage = statusMessage,
                                    onSelectProfile = viewModel::selectProfile,
                                    onCreateProfile = viewModel::createProfile,
                                    onInstallAddonUrl = viewModel::installAddon,
                                    onAddJellyfin = viewModel::addJellyfin,
                                    onAddM3uPlaylist = viewModel::addM3uPlaylist,
                                    onAddXtreamIptv = viewModel::addXtreamIptv,
                                    onToggleAddon = viewModel::toggleAddon,
                                    onDeleteAddon = viewModel::deleteAddon,
                                    onStartTvReceiver = viewModel::startTvReceiver,
                                    onStopTvReceiver = viewModel::stopTvReceiver,
                                    onBeamToTv = viewModel::beamToTv,
                                    onSaveTmdbToken = viewModel::saveTmdbToken,
                                    onSaveCloudUrl = viewModel::saveCloudUrl,
                                    onUpdatePlaybackPrefs = viewModel::updatePlaybackPrefs,
                                    onUpdateDownloadPrefs = viewModel::updateDownloadPrefs,
                                    onCheckUpdates = viewModel::checkForUpdates,
                                )
                            }
                        }
                    }

                    // Global status banner visible across Home, Details, Search, and My List
                    if (!statusMessage.isNullOrBlank() && playback == null && currentDest != ViiDestination.SETTINGS) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(ViiSpacing.Xs),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = ViiSpacing.Sm, vertical = 88.dp)
                                .clip(RoundedCornerShape(ViiSpacing.CardRadius))
                                .background(ViiColors.Surface)
                                .border(1.dp, ViiColors.Primary, RoundedCornerShape(ViiSpacing.CardRadius))
                                .padding(ViiSpacing.Sm),
                        ) {
                            Text(
                                text = statusMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = ViiColors.Primary,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Xs)) {
                                Button(
                                    onClick = {
                                        viewModel.dismissStatusMessage()
                                        showingDetails = false
                                        currentDest = ViiDestination.SETTINGS
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ViiColors.Primary,
                                        contentColor = ViiColors.Canvas,
                                    ),
                                ) {
                                    Text("Open Settings")
                                }
                                OutlinedButton(onClick = viewModel::dismissStatusMessage) {
                                    Text("Dismiss", color = ViiColors.Secondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun enterPipSafely() {
        runCatching {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }

    private fun launchVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Search vii")
        }
        runCatching { voiceSearchLauncher.launch(intent) }
    }
}
