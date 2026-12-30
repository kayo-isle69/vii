package app.vii.player.player

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.compose.ContentFrame
import app.vii.player.download.ViiDownloadHolder
import app.vii.player.data.model.SkipInterval
import app.vii.player.data.model.SkipKind
import app.vii.player.data.model.StreamSource
import app.vii.player.data.model.SubtitleStyle
import app.vii.player.data.model.SubtitleTrack
import app.vii.player.data.provider.FailoverEngine
import app.vii.player.data.proxy.LocalStreamProxy
import app.vii.player.ui.theme.FrauncesFamily
import app.vii.player.ui.theme.LocalIsTv
import app.vii.player.ui.theme.LocalReducedMotion
import app.vii.player.ui.theme.ManropeFamily
import app.vii.player.ui.theme.ViiColors
import app.vii.player.ui.theme.ViiMotion
import app.vii.player.ui.theme.ViiSpacing
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class PlayerPanel {
    NONE,
    SOURCES,
    SUBTITLES,
}

enum class VideoZoomMode(val label: String, val scale: ContentScale) {
    FIT("Fit", ContentScale.Fit),
    FILL("Fill", ContentScale.Crop),
    STRETCH("Stretch", ContentScale.FillBounds),
}

@OptIn(UnstableApi::class)
@Composable
fun ViiPlayerScreen(
    title: String,
    subtitleLabel: String,
    rankedSources: List<StreamSource>,
    externalSubtitles: List<SubtitleTrack>,
    skipIntervals: List<SkipInterval>,
    initialPositionMs: Long,
    subtitleStyle: SubtitleStyle,
    autoPlayNext: Boolean,
    hasNextEpisode: Boolean,
    localProxy: LocalStreamProxy,
    failoverEngine: FailoverEngine,
    httpClient: HttpClient,
    onSubtitleStyleChange: (SubtitleStyle) -> Unit,
    onProgressSave: (positionMs: Long, durationMs: Long) -> Unit,
    onNextEpisode: () -> Unit,
    onEnterPip: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val isTv = LocalIsTv.current
    val reducedMotion = LocalReducedMotion.current
    val scope = rememberCoroutineScope()

    val failedSourceIds = remember(rankedSources) { mutableStateListOf<String>() }
    var activeSource by remember(rankedSources) { mutableStateOf(rankedSources.firstOrNull()) }
    var playbackError by remember { mutableStateOf<String?>(null) }

    var controlsVisible by remember { mutableStateOf(true) }
    var activePanel by remember { mutableStateOf(PlayerPanel.NONE) }
    var isPlaying by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(initialPositionMs) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var zoomMode by remember { mutableStateOf(VideoZoomMode.FIT) }
    var autoNextCanceled by remember { mutableStateOf(false) }

    val availableSubtitles = remember(activeSource, externalSubtitles) {
        (activeSource?.subtitles.orEmpty() + externalSubtitles).distinctBy { it.url }
    }
    var selectedSubtitle by remember(availableSubtitles) {
        mutableStateOf(availableSubtitles.firstOrNull())
    }
    var parsedCues by remember { mutableStateOf<List<StyledCue>>(emptyList()) }

    val exoPlayer = remember(context) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
            .setAllowCrossProtocolRedirects(true)
        val cacheFactory = CacheDataSource.Factory()
            .setCache(ViiDownloadHolder.getCache(context))
            .setUpstreamDataSourceFactory(httpFactory)
            .setCacheWriteDataSinkFactory(null)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(cacheFactory))
            .build()
    }

    // Load active source through embedded loopback proxy when headers or HLS rewriting are needed.
    LaunchedEffect(activeSource) {
        val source = activeSource ?: return@LaunchedEffect
        playbackError = null
        val playUrl = if (source.providerId == "offline") {
            source.url
        } else {
            localProxy.registerStream(source.url, source.headers)
        }
        val inferredMime = source.mimeType ?: when {
            source.url.contains(".m3u8", ignoreCase = true) -> MimeTypes.APPLICATION_M3U8
            source.url.contains(".mpd", ignoreCase = true) -> MimeTypes.APPLICATION_MPD
            else -> null
        }
        val itemBuilder = Media3Item.Builder().setUri(playUrl)
        inferredMime?.let(itemBuilder::setMimeType)
        exoPlayer.setMediaItem(itemBuilder.build(), initialPositionMs.coerceAtLeast(0L))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    // Load & parse selected ASS/SSA/SRT/VTT track directly in-app.
    LaunchedEffect(selectedSubtitle) {
        val track = selectedSubtitle
        if (track == null) {
            parsedCues = emptyList()
            return@LaunchedEffect
        }
        val text = runCatching { httpClient.get(track.url).bodyAsText() }.getOrNull()
        parsedCues = if (text != null) AssSubtitleEngine.parse(text, track.format) else emptyList()
    }

    // Silent 24/7 failover listener + playback state tracking.
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                val failed = activeSource ?: return
                failedSourceIds += failed.id
                scope.launch {
                    failoverEngine.recordFailure(failed.providerId)
                    val next = failoverEngine.nextFallback(rankedSources, failedSourceIds.toSet())
                    if (next != null) {
                        activeSource = next
                    } else {
                        playbackError = "All available sources failed (${error.errorCodeName}). Open Sources to pick another provider or check your connection."
                    }
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            onProgressSave(exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Position ticker + periodic watch-progress persistence + auto-hide controls.
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(exoPlayer) {
        var tickCount = 0
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: durationMs
            tickCount++
            if (tickCount % 20 == 0 && durationMs > 0L) {
                onProgressSave(positionMs, durationMs)
            }
            if (controlsVisible && activePanel == PlayerPanel.NONE && isPlaying &&
                System.currentTimeMillis() - lastInteractionMs > 4_500L
            ) {
                controlsVisible = false
            }
            delay(250L)
        }
    }

    val activeSkip = remember(positionMs, skipIntervals) {
        skipIntervals.firstOrNull { positionMs in it.startMs..it.endMs }
    }
    val activeCues = remember(positionMs, parsedCues, subtitleStyle.delayMs) {
        AssSubtitleEngine.activeCuesAt(parsedCues, positionMs, subtitleStyle.delayMs)
    }
    val remainingMs = (durationMs - positionMs).coerceAtLeast(0L)
    val showAutoNext = autoPlayNext && hasNextEpisode && !autoNextCanceled &&
        durationMs > 60_000L && remainingMs in 1L..15_000L

    LaunchedEffect(showAutoNext) {
        if (showAutoNext) {
            delay(remainingMs.coerceAtMost(10_000L))
            if (!autoNextCanceled) onNextEpisode()
        }
    }

    val animMs = if (reducedMotion) 0 else ViiMotion.FastMs

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ViiColors.Canvas)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                lastInteractionMs = System.currentTimeMillis()
                when (event.key) {
                    Key.Back -> {
                        if (activePanel != PlayerPanel.NONE) {
                            activePanel = PlayerPanel.NONE
                            true
                        } else {
                            onBack()
                            true
                        }
                    }
                    Key.DirectionCenter, Key.Enter, Key.Spacebar -> {
                        if (!controlsVisible) {
                            controlsVisible = true
                        } else if (activePanel == PlayerPanel.NONE) {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        }
                        true
                    }
                    Key.DirectionLeft -> {
                        if (activePanel == PlayerPanel.NONE) {
                            exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                            controlsVisible = true
                            true
                        } else false
                    }
                    Key.DirectionRight -> {
                        if (activePanel == PlayerPanel.NONE) {
                            exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L)
                            controlsVisible = true
                            true
                        } else false
                    }
                    else -> false
                }
            }
            .pointerInput(isTv) {
                if (!isTv) {
                    detectTapGestures(
                        onTap = {
                            lastInteractionMs = System.currentTimeMillis()
                            controlsVisible = !controlsVisible
                            if (!controlsVisible) activePanel = PlayerPanel.NONE
                        },
                        onDoubleTap = { offset ->
                            lastInteractionMs = System.currentTimeMillis()
                            val delta = if (offset.x < size.width / 2f) -10_000L else 10_000L
                            exoPlayer.seekTo((exoPlayer.currentPosition + delta).coerceAtLeast(0L))
                        },
                    )
                }
            }
            .pointerInput(isTv) {
                if (!isTv) {
                    detectVerticalDragGestures { change, dragAmount ->
                        val isLeft = change.position.x < size.width / 2f
                        if (isLeft) {
                            adjustWindowBrightness(context, -dragAmount / 600f)
                        } else {
                            adjustMediaVolume(context, dragAmount < 0f)
                        }
                    }
                }
            },
    ) {
        ContentFrame(
            player = exoPlayer,
            modifier = Modifier.fillMaxSize(),
            contentScale = zoomMode.scale,
            shutter = { Box(Modifier.fillMaxSize().background(ViiColors.Canvas)) },
        )

        // Built-in styled ASS/SSA + SRT subtitle overlay
        SubtitleOverlay(
            cues = activeCues,
            style = subtitleStyle,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = ViiSpacing.Lg, vertical = ViiSpacing.Xl),
        )

        // Skip Intro / Outro / Recap button
        if (activeSkip != null && activePanel == PlayerPanel.NONE) {
            val label = when (activeSkip.kind) {
                SkipKind.INTRO -> "Skip intro"
                SkipKind.OUTRO -> "Skip outro"
                SkipKind.RECAP -> "Skip recap"
            }
            Button(
                onClick = { exoPlayer.seekTo(activeSkip.endMs) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ViiColors.Primary,
                    contentColor = ViiColors.Canvas,
                ),
                shape = RoundedCornerShape(ViiSpacing.ButtonRadius),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = ViiSpacing.Lg, bottom = 104.dp),
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge)
            }
        }

        // Auto-Next Episode Countdown card
        if (showAutoNext && activePanel == PlayerPanel.NONE) {
            val secs = ((remainingMs / 1000L) + 1L).coerceAtMost(15L)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Sm),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = ViiSpacing.Lg, bottom = 104.dp)
                    .clip(RoundedCornerShape(ViiSpacing.CardRadius))
                    .background(ViiColors.Surface)
                    .border(1.dp, ViiColors.Muted, RoundedCornerShape(ViiSpacing.CardRadius))
                    .padding(ViiSpacing.Sm),
            ) {
                Text(
                    text = "Next episode in ${secs}s",
                    color = ViiColors.Primary,
                    style = MaterialTheme.typography.titleMedium,
                )
                OutlinedButton(onClick = { autoNextCanceled = true }) {
                    Text("Cancel", color = ViiColors.Secondary)
                }
                Button(
                    onClick = onNextEpisode,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ViiColors.Primary,
                        contentColor = ViiColors.Canvas,
                    ),
                ) {
                    Text("Play now")
                }
            }
        }

        // Minimal dark gradient overlay + controls
        AnimatedVisibility(
            visible = controlsVisible && playbackError == null,
            enter = fadeIn(tween(animMs)),
            exit = fadeOut(tween(animMs)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ViiColors.Canvas.copy(alpha = 0.85f),
                                Color.Transparent,
                                ViiColors.Canvas.copy(alpha = 0.90f),
                            ),
                        ),
                    )
                    .padding(
                        horizontal = if (isTv) ViiSpacing.TvSafeHorizontal else ViiSpacing.Sm,
                        vertical = if (isTv) ViiSpacing.TvSafeVertical else ViiSpacing.Sm,
                    ),
            ) {
                // Top bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.align(Alignment.TopStart).fillMaxWidth(),
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ViiColors.Primary)
                    }
                    Spacer(Modifier.width(ViiSpacing.Xs))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleLarge, color = ViiColors.Primary, maxLines = 1)
                        val sourceInfo = activeSource?.providerName?.let { "$subtitleLabel · $it" } ?: subtitleLabel
                        Text(sourceInfo, style = MaterialTheme.typography.labelMedium, color = ViiColors.Secondary, maxLines = 1)
                    }
                    if (!isTv) {
                        IconButton(onClick = onEnterPip, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.PictureInPictureAlt, contentDescription = "Picture in picture", tint = ViiColors.Primary)
                        }
                    }
                }

                // Center transport controls
                Row(
                    horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Lg),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    IconButton(
                        onClick = { exoPlayer.seekTo((positionMs - 10_000L).coerceAtLeast(0L)) },
                        modifier = Modifier.size(56.dp),
                    ) {
                        Icon(Icons.Default.FastRewind, contentDescription = "Rewind 10 seconds", tint = ViiColors.Primary, modifier = Modifier.size(32.dp))
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(ViiSpacing.ButtonRadius))
                            .background(ViiColors.Primary)
                            .clickable {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            },
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = ViiColors.Canvas,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                    IconButton(
                        onClick = { exoPlayer.seekTo(positionMs + 10_000L) },
                        modifier = Modifier.size(56.dp),
                    ) {
                        Icon(Icons.Default.FastForward, contentDescription = "Forward 10 seconds", tint = ViiColors.Primary, modifier = Modifier.size(32.dp))
                    }
                }

                // Bottom seekbar & tool buttons
                Column(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(formatTimeMs(positionMs), style = MaterialTheme.typography.labelMedium, color = ViiColors.Secondary)
                        Text(formatTimeMs(durationMs), style = MaterialTheme.typography.labelMedium, color = ViiColors.Secondary)
                    }
                    Slider(
                        value = if (durationMs > 0L) positionMs.toFloat() / durationMs.toFloat() else 0f,
                        onValueChange = { frac ->
                            lastInteractionMs = System.currentTimeMillis()
                            if (durationMs > 0L) exoPlayer.seekTo((frac * durationMs).toLong())
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = ViiColors.Primary,
                            activeTrackColor = ViiColors.Secondary,
                            inactiveTrackColor = ViiColors.Muted,
                        ),
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        item {
                            PlayerChipButton("Sources (${rankedSources.size})", Icons.Default.Tune) {
                                activePanel = if (activePanel == PlayerPanel.SOURCES) PlayerPanel.NONE else PlayerPanel.SOURCES
                            }
                        }
                        item {
                            PlayerChipButton("Subtitles", Icons.Default.ClosedCaption) {
                                activePanel = if (activePanel == PlayerPanel.SUBTITLES) PlayerPanel.NONE else PlayerPanel.SUBTITLES
                            }
                        }
                        item {
                            PlayerChipButton("${playbackSpeed}x", Icons.Default.Speed) {
                                val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                                playbackSpeed = speeds[(speeds.indexOf(playbackSpeed) + 1) % speeds.size]
                                exoPlayer.setPlaybackSpeed(playbackSpeed)
                            }
                        }
                        item {
                            PlayerChipButton(zoomMode.label, Icons.Default.AspectRatio) {
                                val modes = VideoZoomMode.entries
                                zoomMode = modes[(modes.indexOf(zoomMode) + 1) % modes.size]
                            }
                        }
                        if (hasNextEpisode) {
                            item {
                                PlayerChipButton("Next", Icons.Default.SkipNext, onClick = onNextEpisode)
                            }
                        }
                    }
                }
            }
        }

        // Side/Bottom selection panels for Sources and Subtitles/Styling
        if (activePanel != PlayerPanel.NONE) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(ViiSpacing.Md)
                    .width(if (isTv) 420.dp else 320.dp)
                    .clip(RoundedCornerShape(ViiSpacing.SheetRadius))
                    .background(ViiColors.Surface)
                    .border(1.dp, ViiColors.Muted, RoundedCornerShape(ViiSpacing.SheetRadius))
                    .padding(ViiSpacing.Sm),
            ) {
                when (activePanel) {
                    PlayerPanel.SOURCES -> SourceSelectorPanel(
                        sources = rankedSources,
                        activeId = activeSource?.id,
                        failedIds = failedSourceIds.toSet(),
                        onSelect = {
                            failedSourceIds.remove(it.id)
                            activeSource = it
                            activePanel = PlayerPanel.NONE
                        },
                        onClose = { activePanel = PlayerPanel.NONE },
                    )
                    PlayerPanel.SUBTITLES -> SubtitleSelectorPanel(
                        tracks = availableSubtitles,
                        selected = selectedSubtitle,
                        style = subtitleStyle,
                        onSelectTrack = { selectedSubtitle = it },
                        onStyleChange = onSubtitleStyleChange,
                        onClose = { activePanel = PlayerPanel.NONE },
                    )
                    else -> Unit
                }
            }
        }

        // Clear error recovery state (explains what happened + next actions)
        if (playbackError != null) {
            Column(
                verticalArrangement = Arrangement.spacedBy(ViiSpacing.Sm),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(ViiSpacing.Lg)
                    .clip(RoundedCornerShape(ViiSpacing.CardRadius))
                    .background(ViiColors.Surface)
                    .border(1.dp, ViiColors.Muted, RoundedCornerShape(ViiSpacing.CardRadius))
                    .padding(ViiSpacing.Md),
            ) {
                Text("Stream unavailable", style = MaterialTheme.typography.titleLarge, color = ViiColors.Primary)
                Text(playbackError.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = ViiColors.Secondary)
                Row(horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Sm)) {
                    Button(
                        onClick = {
                            failedSourceIds.clear()
                            playbackError = null
                            activeSource = rankedSources.firstOrNull()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ViiColors.Primary, contentColor = ViiColors.Canvas),
                    ) {
                        Text("Retry")
                    }
                    OutlinedButton(onClick = { activePanel = PlayerPanel.SOURCES }) {
                        Text("Switch source", color = ViiColors.Primary)
                    }
                    OutlinedButton(onClick = onBack) {
                        Text("Go back", color = ViiColors.Secondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun SubtitleOverlay(
    cues: List<StyledCue>,
    style: SubtitleStyle,
    modifier: Modifier = Modifier,
) {
    if (cues.isEmpty()) return
    Box(modifier = modifier) {
        cues.forEach { cue ->
            val align = when (cue.alignment) {
                7 -> Alignment.TopStart
                8 -> Alignment.TopCenter
                9 -> Alignment.TopEnd
                4 -> Alignment.CenterStart
                5 -> Alignment.Center
                6 -> Alignment.CenterEnd
                1 -> Alignment.BottomStart
                3 -> Alignment.BottomEnd
                else -> Alignment.BottomCenter
            }
            val color = Color(cue.colorArgb ?: style.textColorArgb)
            Text(
                text = cue.text,
                color = color,
                fontSize = style.fontSizeSp.sp,
                fontFamily = if (style.useSerifFont) FrauncesFamily else ManropeFamily,
                fontWeight = if (cue.bold) FontWeight.Bold else FontWeight.SemiBold,
                fontStyle = if (cue.italic) FontStyle.Italic else FontStyle.Normal,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(align)
                    .padding(vertical = ViiSpacing.Xs)
                    .clip(RoundedCornerShape(6.dp))
                    .background(ViiColors.Canvas.copy(alpha = style.backgroundOpacity))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun PlayerChipButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(ViiSpacing.ButtonRadius))
            .background(ViiColors.Surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = ViiColors.Primary, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = ViiColors.Primary)
    }
}

@Composable
private fun SourceSelectorPanel(
    sources: List<StreamSource>,
    activeId: String?,
    failedIds: Set<String>,
    onSelect: (StreamSource) -> Unit,
    onClose: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(ViiSpacing.Xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Switch source", style = MaterialTheme.typography.titleLarge, color = ViiColors.Primary, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = onClose) { Text("Close", color = ViiColors.Secondary) }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(ViiSpacing.Xs)) {
            items(sources, key = { it.id }) { src ->
                val isSelected = src.id == activeId
                val hasFailed = src.id in failedIds
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ViiSpacing.ButtonRadius))
                        .background(if (isSelected) ViiColors.Canvas else ViiColors.Surface)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) ViiColors.Primary else ViiColors.Muted,
                            shape = RoundedCornerShape(ViiSpacing.ButtonRadius),
                        )
                        .clickable { onSelect(src) }
                        .padding(12.dp),
                ) {
                    Text(src.title, style = MaterialTheme.typography.titleMedium, color = ViiColors.Primary)
                    val meta = buildString {
                        append(src.providerName)
                        append(" · ${src.qualityHeight}p")
                        if (src.isDub) append(" · DUB") else append(" · SUB")
                        if (hasFailed) append(" · Failed earlier")
                    }
                    Text(meta, style = MaterialTheme.typography.labelMedium, color = ViiColors.Secondary)
                }
            }
        }
    }
}

@Composable
private fun SubtitleSelectorPanel(
    tracks: List<SubtitleTrack>,
    selected: SubtitleTrack?,
    style: SubtitleStyle,
    onSelectTrack: (SubtitleTrack?) -> Unit,
    onStyleChange: (SubtitleStyle) -> Unit,
    onClose: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(ViiSpacing.Xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Subtitles & style", style = MaterialTheme.typography.titleLarge, color = ViiColors.Primary, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = onClose) { Text("Close", color = ViiColors.Secondary) }
        }
        // Timing offset & size controls
        Text("Sync offset: ${style.delayMs} ms", style = MaterialTheme.typography.labelMedium, color = ViiColors.Secondary)
        Row(horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Xs)) {
            listOf(-500L, -100L, 100L, 500L).forEach { delta ->
                OutlinedButton(onClick = { onStyleChange(style.copy(delayMs = style.delayMs + delta)) }) {
                    Text(if (delta > 0) "+${delta}ms" else "${delta}ms", color = ViiColors.Primary)
                }
            }
        }
        Text("Text size: ${style.fontSizeSp.toInt()} sp", style = MaterialTheme.typography.labelMedium, color = ViiColors.Secondary)
        Row(horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Xs)) {
            OutlinedButton(onClick = { onStyleChange(style.copy(fontSizeSp = (style.fontSizeSp - 2f).coerceAtLeast(14f))) }) {
                Text("A-", color = ViiColors.Primary)
            }
            OutlinedButton(onClick = { onStyleChange(style.copy(fontSizeSp = (style.fontSizeSp + 2f).coerceAtMost(36f))) }) {
                Text("A+", color = ViiColors.Primary)
            }
            OutlinedButton(onClick = { onStyleChange(style.copy(useSerifFont = !style.useSerifFont)) }) {
                Text(if (style.useSerifFont) "Fraunces" else "Manrope", color = ViiColors.Primary)
            }
        }
        Spacer(Modifier.height(ViiSpacing.Xs))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(ViiSpacing.Xs)) {
            item {
                Text(
                    text = if (selected == null) "Off (active)" else "Off",
                    style = MaterialTheme.typography.titleMedium,
                    color = ViiColors.Primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectTrack(null) }
                        .padding(10.dp),
                )
            }
            items(tracks, key = { it.id }) { track ->
                val isCurrent = track.id == selected?.id
                Text(
                    text = "${track.label} (${track.format.name})" + if (isCurrent) " · Active" else "",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isCurrent) ViiColors.Primary else ViiColors.Secondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectTrack(track) }
                        .padding(10.dp),
                )
            }
        }
    }
}

private fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

private fun adjustWindowBrightness(context: Context, delta: Float) {
    val activity = context as? Activity ?: return
    val lp = activity.window.attributes
    val current = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
    lp.screenBrightness = (current + delta).coerceIn(0.05f, 1.0f)
    activity.window.attributes = lp
}

private fun adjustMediaVolume(context: Context, increase: Boolean) {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
    am.adjustStreamVolume(
        AudioManager.STREAM_MUSIC,
        if (increase) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
        0,
    )
}
