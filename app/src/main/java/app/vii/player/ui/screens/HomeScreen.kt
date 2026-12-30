package app.vii.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.vii.player.data.model.ContinueWatchingCard
import app.vii.player.data.model.MediaItem
import app.vii.player.data.model.MediaUniverse
import app.vii.player.ui.components.ViiContinueWatchingCard
import app.vii.player.ui.components.ViiEmptyState
import app.vii.player.ui.components.ViiErrorState
import app.vii.player.ui.components.ViiHeroStage
import app.vii.player.ui.components.ViiPosterCard
import app.vii.player.ui.components.ViiRowSkeleton
import app.vii.player.ui.theme.LocalIsTv
import app.vii.player.ui.theme.ViiColors
import app.vii.player.ui.theme.ViiMotion
import app.vii.player.ui.theme.ViiSpacing
import kotlinx.coroutines.delay

data class ContentRail(
    val id: String,
    val title: String,
    val items: List<MediaItem>,
)

data class HomeUiState(
    val universe: MediaUniverse = MediaUniverse.ANIME,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val heroItem: MediaItem? = null,
    val continueWatching: List<ContinueWatchingCard> = emptyList(),
    val rails: List<ContentRail> = emptyList(),
    val myListIds: Set<String> = emptySet(),
    val hasIptvEnabled: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onSelectUniverse: (MediaUniverse) -> Unit,
    onOpenDetails: (MediaItem) -> Unit,
    onPlayItem: (MediaItem) -> Unit,
    onResumeCard: (ContinueWatchingCard) -> Unit,
    onToggleMyList: (MediaItem) -> Unit,
    onRefresh: () -> Unit,
) {
    val isTv = LocalIsTv.current
    var pendingHero by remember(state.universe) { mutableStateOf<MediaItem?>(null) }
    var displayedHero by remember(state.heroItem, state.universe) { mutableStateOf(state.heroItem) }
    var quickActionItem by remember { mutableStateOf<MediaItem?>(null) }

    // Remember last focused index per rail for TV Back / row focus continuity.
    val rowFocusMemory = remember { mutableStateMapOf<String, Int>() }

    // Debounced TV hero update when moving focus across poster cards.
    LaunchedEffect(pendingHero) {
        val candidate = pendingHero ?: return@LaunchedEffect
        delay(ViiMotion.TvHeroDebounceMs)
        displayedHero = candidate
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(ViiSpacing.Md),
        contentPadding = PaddingValues(bottom = ViiSpacing.Xl),
        modifier = Modifier
            .fillMaxSize()
            .background(ViiColors.Canvas),
    ) {
        // Top universe switch ("Anime" / "Movies & Series" / "IPTV" when connected)
        item(key = "universe_switch") {
            UniverseSwitchBar(
                active = state.universe,
                showIptv = state.hasIptvEnabled,
                onSelect = onSelectUniverse,
                modifier = Modifier.padding(
                    horizontal = if (isTv) 0.dp else ViiSpacing.Sm,
                    vertical = ViiSpacing.Xs,
                ),
            )
        }

        if (state.isLoading) {
            item(key = "skeleton_trending") { ViiRowSkeleton("Trending") }
            item(key = "skeleton_new") { ViiRowSkeleton("New episodes") }
            return@LazyColumn
        }

        if (state.errorMessage != null) {
            item(key = "error") {
                ViiErrorState(
                    title = "Could not load catalog",
                    detail = state.errorMessage,
                    actionLabel = "Retry",
                    onRetry = onRefresh,
                    modifier = Modifier.padding(horizontal = if (isTv) 0.dp else ViiSpacing.Sm),
                )
            }
            return@LazyColumn
        }

        val hero = displayedHero ?: state.heroItem
        if (hero != null) {
            item(key = "hero_${hero.id}") {
                ViiHeroStage(
                    item = hero,
                    inMyList = hero.id in state.myListIds,
                    onPlay = { onPlayItem(hero) },
                    onToggleMyList = { onToggleMyList(hero) },
                    onOpenDetails = { onOpenDetails(hero) },
                )
            }
        }

        if (state.continueWatching.isNotEmpty()) {
            item(key = "continue_watching") {
                Column(verticalArrangement = Arrangement.spacedBy(ViiSpacing.Sm)) {
                    Text(
                        text = "Continue watching",
                        style = MaterialTheme.typography.titleLarge,
                        color = ViiColors.Primary,
                        modifier = Modifier.padding(horizontal = if (isTv) 0.dp else ViiSpacing.Sm),
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Sm),
                        contentPadding = PaddingValues(horizontal = if (isTv) 0.dp else ViiSpacing.Sm),
                    ) {
                        items(state.continueWatching, key = { it.mediaId }) { card ->
                            ViiContinueWatchingCard(
                                card = card,
                                onClick = { onResumeCard(card) },
                            )
                        }
                    }
                }
            }
        }

        if (state.rails.isEmpty()) {
            item(key = "empty_rails") {
                ViiEmptyState(
                    title = "Nothing in this feed yet",
                    body = "Switch between Anime and Movies & Series, or connect additional providers in Settings.",
                    actionLabel = "Refresh",
                    onAction = onRefresh,
                    modifier = Modifier.padding(horizontal = if (isTv) 0.dp else ViiSpacing.Sm),
                )
            }
        } else {
            items(state.rails, key = { it.id }) { rail ->
                val listState = rememberLazyListState(
                    initialFirstVisibleItemIndex = rowFocusMemory[rail.id] ?: 0,
                )
                Column(verticalArrangement = Arrangement.spacedBy(ViiSpacing.Sm)) {
                    Text(
                        text = rail.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = ViiColors.Primary,
                        modifier = Modifier.padding(horizontal = if (isTv) 0.dp else ViiSpacing.Sm),
                    )
                    LazyRow(
                        state = listState,
                        horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Sm),
                        contentPadding = PaddingValues(horizontal = if (isTv) 0.dp else ViiSpacing.Sm),
                    ) {
                        items(rail.items.size, key = { idx -> "${rail.id}:${rail.items[idx].id}" }) { idx ->
                            val item = rail.items[idx]
                            ViiPosterCard(
                                item = item,
                                onClick = {
                                    // Live IPTV channels play immediately in 1 tap; IPTV Movies & Multi-season Series open Details!
                                    if ("Live" in item.genres) onPlayItem(item) else onOpenDetails(item)
                                },
                                onLongClick = { if (!isTv) quickActionItem = item },
                                onFocused = {
                                    rowFocusMemory[rail.id] = idx
                                    if (isTv) pendingHero = item
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    // Phone long-press quick action bottom sheet (#4A3F4B surface)
    val selectedForSheet = quickActionItem
    if (!isTv && selectedForSheet != null) {
        ModalBottomSheet(
            onDismissRequest = { quickActionItem = null },
            containerColor = ViiColors.Surface,
            contentColor = ViiColors.Primary,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(ViiSpacing.Xs),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ViiSpacing.Md, vertical = ViiSpacing.Sm),
            ) {
                Text(selectedForSheet.title, style = MaterialTheme.typography.titleLarge, color = ViiColors.Primary)
                Spacer(Modifier.height(ViiSpacing.Xs))
                SheetActionRow("Play now") {
                    quickActionItem = null
                    onPlayItem(selectedForSheet)
                }
                SheetActionRow(
                    if (selectedForSheet.id in state.myListIds) "Remove from My List" else "Add to My List",
                ) {
                    quickActionItem = null
                    onToggleMyList(selectedForSheet)
                }
                SheetActionRow("View details") {
                    quickActionItem = null
                    onOpenDetails(selectedForSheet)
                }
                Spacer(Modifier.height(ViiSpacing.Md))
            }
        }
    }
}

@Composable
private fun UniverseSwitchBar(
    active: MediaUniverse,
    showIptv: Boolean,
    onSelect: (MediaUniverse) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Xs),
        modifier = modifier,
    ) {
        UniverseChip(
            label = "Anime",
            selected = active == MediaUniverse.ANIME,
            onClick = { onSelect(MediaUniverse.ANIME) },
        )
        UniverseChip(
            label = "Movies & Series",
            selected = active == MediaUniverse.MOVIES_SERIES,
            onClick = { onSelect(MediaUniverse.MOVIES_SERIES) },
        )
        if (showIptv) {
            UniverseChip(
                label = "IPTV",
                selected = active == MediaUniverse.IPTV,
                onClick = { onSelect(MediaUniverse.IPTV) },
            )
        }
    }
}

@Composable
private fun UniverseChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(ViiSpacing.ButtonRadius)
    Column(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) ViiColors.Surface else ViiColors.Canvas)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) ViiColors.Secondary else ViiColors.Muted,
                shape = shape,
            )
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = ViiSpacing.Sm, vertical = 12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) ViiColors.Primary else ViiColors.Secondary,
        )
    }
}

@Composable
private fun SheetActionRow(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodyLarge,
        color = ViiColors.Primary,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ViiSpacing.ButtonRadius))
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = ViiSpacing.Xs),
    )
}
