package app.vii.player.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.vii.player.R
import app.vii.player.data.model.ContinueWatchingCard
import app.vii.player.data.model.MediaItem
import app.vii.player.ui.theme.LocalIsTv
import app.vii.player.ui.theme.LocalReducedMotion
import app.vii.player.ui.theme.ViiColors
import app.vii.player.ui.theme.ViiMotion
import app.vii.player.ui.theme.ViiSpacing
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade

/**
 * Subtle sakura petal loader — the ONLY place animated sakura appears.
 */
@Composable
fun ViiSakuraLoader(
    label: String = "Loading catalog",
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    val rotation = if (reducedMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "sakura_loader")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "petal_rotation",
        ).value
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ViiSpacing.Sm),
        modifier = modifier.padding(ViiSpacing.Lg),
    ) {
        Image(
            painter = painterResource(R.drawable.ic_sakura_petal),
            contentDescription = null,
            modifier = Modifier.size(32.dp).rotate(rotation),
        )
        Text(label, style = MaterialTheme.typography.bodyMedium, color = ViiColors.Secondary)
    }
}

/**
 * Clear empty state with static sakura petal, explaining what is empty and what to do next.
 */
@Composable
fun ViiEmptyState(
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(ViiSpacing.Sm),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ViiSpacing.CardRadius))
            .background(ViiColors.Surface)
            .border(1.dp, ViiColors.Muted, RoundedCornerShape(ViiSpacing.CardRadius))
            .padding(ViiSpacing.Md),
    ) {
        Image(
            painter = painterResource(R.drawable.ic_sakura_petal),
            contentDescription = null,
            modifier = Modifier.size(28.dp),
        )
        Text(title, style = MaterialTheme.typography.titleLarge, color = ViiColors.Primary)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = ViiColors.Secondary)
        if (actionLabel != null && onAction != null) {
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ViiColors.Primary,
                    contentColor = ViiColors.Canvas,
                ),
                shape = RoundedCornerShape(ViiSpacing.ButtonRadius),
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * Clear offline / error state with strict 5-token styling (no red) and recovery CTA.
 */
@Composable
fun ViiErrorState(
    title: String,
    detail: String,
    actionLabel: String = "Try again",
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(ViiSpacing.Sm),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ViiSpacing.CardRadius))
            .background(ViiColors.Surface)
            .border(1.dp, ViiColors.Primary, RoundedCornerShape(ViiSpacing.CardRadius))
            .padding(ViiSpacing.Md),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = ViiColors.Primary)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = ViiColors.Secondary)
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(
                containerColor = ViiColors.Primary,
                contentColor = ViiColors.Canvas,
            ),
            shape = RoundedCornerShape(ViiSpacing.ButtonRadius),
        ) {
            Text(actionLabel, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Lightweight flat skeleton row (no shimmer bloat for low-end TVs). */
@Composable
fun ViiRowSkeleton(title: String) {
    val isTv = LocalIsTv.current
    Column(verticalArrangement = Arrangement.spacedBy(ViiSpacing.Sm)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = ViiColors.Primary,
            modifier = Modifier.padding(horizontal = if (isTv) 0.dp else ViiSpacing.Sm),
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Sm),
            contentPadding = PaddingValues(horizontal = if (isTv) 0.dp else ViiSpacing.Sm),
        ) {
            items(6) {
                Box(
                    modifier = Modifier
                        .width(if (isTv) 168.dp else 128.dp)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(ViiSpacing.PosterRadius))
                        .background(ViiColors.Surface),
                )
            }
        }
    }
}

/**
 * Full-width hero backdrop fading cleanly into #16131F with left-aligned metadata,
 * Play (#F0D9E4 fill, #16131F ink), and Add to My List.
 */
@Composable
fun ViiHeroStage(
    item: MediaItem,
    inMyList: Boolean,
    onPlay: () -> Unit,
    onToggleMyList: () -> Unit,
    onOpenDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTv.current
    val context = LocalContext.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (isTv) 360.dp else 400.dp)
            .background(ViiColors.Canvas),
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(item.backdropUrl ?: item.posterUrl)
                .crossfade(ViiMotion.FastMs)
                .build(),
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to ViiColors.Canvas.copy(alpha = 0.25f),
                        0.55f to ViiColors.Canvas.copy(alpha = 0.72f),
                        1.0f to ViiColors.Canvas,
                    ),
                ),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(ViiSpacing.Xs),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(if (isTv) 0.65f else 1f)
                .padding(horizontal = if (isTv) 0.dp else ViiSpacing.Sm, vertical = ViiSpacing.Md),
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.displaySmall,
                color = ViiColors.Primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val metaLine = buildList {
                item.year?.let { add(it.toString()) }
                addAll(item.genres.take(3))
            }.joinToString(" · ")
            if (metaLine.isNotBlank()) {
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.labelMedium,
                    color = ViiColors.Secondary,
                    maxLines = 1,
                )
            }
            if (item.synopsis.isNotBlank()) {
                Text(
                    text = item.synopsis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ViiColors.Secondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(ViiSpacing.Xs))
            Row(horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Sm)) {
                Button(
                    onClick = onPlay,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ViiColors.Primary,
                        contentColor = ViiColors.Canvas,
                    ),
                    shape = RoundedCornerShape(ViiSpacing.ButtonRadius),
                    modifier = Modifier.height(ViiSpacing.MinPhoneTouchTarget),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Play", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onToggleMyList,
                    shape = RoundedCornerShape(ViiSpacing.ButtonRadius),
                    modifier = Modifier.height(ViiSpacing.MinPhoneTouchTarget),
                ) {
                    Icon(
                        imageVector = if (inMyList) Icons.Default.Check else Icons.Default.Add,
                        contentDescription = null,
                        tint = ViiColors.Primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (inMyList) "In My List" else "Add to My List",
                        color = ViiColors.Primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                if (!isTv) {
                    OutlinedButton(
                        onClick = onOpenDetails,
                        shape = RoundedCornerShape(ViiSpacing.ButtonRadius),
                        modifier = Modifier.height(ViiSpacing.MinPhoneTouchTarget),
                    ) {
                        Text("Details", color = ViiColors.Secondary)
                    }
                }
            }
        }
    }
}

/**
 * 2:3 Poster card with 10dp corners.
 * On TV: scales to 1.08 with a 3dp #F0D9E4 focus ring and reveals its title.
 * On Phone: tap opens details, long-press triggers quick action sheet.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ViiPosterCard(
    item: MediaItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onFocused: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTv.current
    val reducedMotion = LocalReducedMotion.current
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isTv && isFocused) ViiMotion.TvFocusScale else 1f,
        animationSpec = tween(if (reducedMotion) 0 else ViiMotion.FastMs),
        label = "poster_focus_scale",
    )
    val cardWidth = if (isTv) 168.dp else 128.dp
    val shape = RoundedCornerShape(ViiSpacing.PosterRadius)

    Column(
        verticalArrangement = Arrangement.spacedBy(ViiSpacing.Xs),
        modifier = modifier
            .width(cardWidth)
            .scale(scale)
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (state.isFocused) onFocused()
            }
            .focusable()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .background(ViiColors.Surface)
                .then(
                    if (isTv && isFocused) {
                        Modifier.border(ViiSpacing.TvFocusRingWidth, ViiColors.Primary, shape)
                    } else {
                        Modifier
                    },
                ),
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(item.posterUrl ?: item.backdropUrl)
                    .crossfade(ViiMotion.FastMs)
                    .build(),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (!isTv || isFocused) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = ViiColors.Primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 16:9 Continue Watching card with thin #C1A0AC progress bar and episode indicator.
 */
@Composable
fun ViiContinueWatchingCard(
    card: ContinueWatchingCard,
    onClick: () -> Unit,
    onFocused: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTv.current
    val reducedMotion = LocalReducedMotion.current
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isTv && isFocused) ViiMotion.TvFocusScale else 1f,
        animationSpec = tween(if (reducedMotion) 0 else ViiMotion.FastMs),
        label = "cw_focus_scale",
    )
    val shape = RoundedCornerShape(ViiSpacing.PosterRadius)

    Column(
        verticalArrangement = Arrangement.spacedBy(ViiSpacing.Xs),
        modifier = modifier
            .width(if (isTv) 288.dp else 224.dp)
            .scale(scale)
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (state.isFocused) onFocused()
            }
            .focusable()
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(shape)
                .background(ViiColors.Surface)
                .then(
                    if (isTv && isFocused) {
                        Modifier.border(ViiSpacing.TvFocusRingWidth, ViiColors.Primary, shape)
                    } else {
                        Modifier
                    },
                ),
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(card.backdropUrl)
                    .crossfade(ViiMotion.FastMs)
                    .build(),
                contentDescription = card.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // Thin #C1A0AC progress bar pinned to bottom edge
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(ViiColors.Canvas.copy(alpha = 0.7f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(card.progressFraction)
                        .height(4.dp)
                        .background(ViiColors.Secondary),
                )
            }
        }
        Text(
            text = card.title,
            style = MaterialTheme.typography.titleMedium,
            color = ViiColors.Primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "S${card.seasonNumber} · E${card.episodeNumber}",
            style = MaterialTheme.typography.labelMedium,
            color = ViiColors.Secondary,
        )
    }
}
