package app.vii.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.vii.player.data.model.Episode
import app.vii.player.data.model.MediaDetails
import app.vii.player.data.model.MediaItem
import app.vii.player.data.model.MediaType
import app.vii.player.ui.components.ViiEmptyState
import app.vii.player.ui.components.ViiPosterCard
import app.vii.player.ui.components.ViiSakuraLoader
import app.vii.player.ui.theme.LocalIsTv
import app.vii.player.ui.theme.ViiColors
import app.vii.player.ui.theme.ViiMotion
import app.vii.player.ui.theme.ViiSpacing
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade

@Composable
fun DetailsScreen(
    details: MediaDetails?,
    isLoading: Boolean,
    inMyList: Boolean,
    watchedEpisodeIds: Set<String>,
    resumeEpisode: Episode?,
    onBack: () -> Unit,
    onPlayEpisode: (MediaItem, Episode) -> Unit,
    onDownloadEpisode: (MediaItem, Episode) -> Unit,
    onToggleMyList: (MediaItem) -> Unit,
    onOpenSimilar: (MediaItem) -> Unit,
) {
    val isTv = LocalIsTv.current
    if (isLoading || details == null) {
        Box(Modifier.fillMaxSize().background(ViiColors.Canvas), contentAlignment = Alignment.Center) {
            ViiSakuraLoader("Loading title details")
        }
        return
    }

    var selectedSeason by remember(details.item.id) {
        mutableIntStateOf(resumeEpisode?.seasonNumber ?: details.seasons.firstOrNull() ?: 1)
    }
    val episodes = details.episodesBySeason[selectedSeason].orEmpty()
    val primaryEpisode = resumeEpisode ?: episodes.firstOrNull()

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(ViiSpacing.Md),
        contentPadding = PaddingValues(bottom = ViiSpacing.Xl),
        modifier = Modifier.fillMaxSize().background(ViiColors.Canvas),
    ) {
        item(key = "backdrop") {
            Box(Modifier.fillMaxWidth().height(if (isTv) 320.dp else 300.dp)) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(details.item.backdropUrl ?: details.item.posterUrl)
                        .crossfade(ViiMotion.FastMs)
                        .build(),
                    contentDescription = details.item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to ViiColors.Canvas.copy(alpha = 0.3f),
                            1f to ViiColors.Canvas,
                        ),
                    ),
                )
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.TopStart).padding(ViiSpacing.Sm).size(48.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = ViiColors.Primary)
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(ViiSpacing.Xs),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = if (isTv) 0.dp else ViiSpacing.Sm, vertical = ViiSpacing.Sm),
                ) {
                    Text(details.item.title, style = MaterialTheme.typography.displaySmall, color = ViiColors.Primary)
                    val meta = buildList {
                        details.item.year?.let { add(it.toString()) }
                        addAll(details.item.genres.take(3))
                        details.item.rating?.let { add("%.1f".format(it)) }
                    }.joinToString(" · ")
                    Text(meta, style = MaterialTheme.typography.labelMedium, color = ViiColors.Secondary)
                }
            }
        }

        item(key = "actions_synopsis") {
            Column(
                verticalArrangement = Arrangement.spacedBy(ViiSpacing.Sm),
                modifier = Modifier.padding(horizontal = if (isTv) 0.dp else ViiSpacing.Sm),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Sm)) {
                    if (primaryEpisode != null) {
                        Button(
                            onClick = { onPlayEpisode(details.item, primaryEpisode) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ViiColors.Primary,
                                contentColor = ViiColors.Canvas,
                            ),
                            shape = RoundedCornerShape(ViiSpacing.ButtonRadius),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (resumeEpisode != null) "Resume E${resumeEpisode.episodeNumber}" else "Play")
                        }
                    }
                    OutlinedButton(
                        onClick = { onToggleMyList(details.item) },
                        shape = RoundedCornerShape(ViiSpacing.ButtonRadius),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(
                            if (inMyList) Icons.Default.Check else Icons.Default.Add,
                            contentDescription = null,
                            tint = ViiColors.Primary,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (inMyList) "In My List" else "Add to My List", color = ViiColors.Primary)
                    }
                }
                if (details.item.synopsis.isNotBlank()) {
                    Text(details.item.synopsis, style = MaterialTheme.typography.bodyLarge, color = ViiColors.Secondary)
                }
            }
        }

        if (details.seasons.size > 1) {
            item(key = "seasons") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Xs),
                    contentPadding = PaddingValues(horizontal = if (isTv) 0.dp else ViiSpacing.Sm),
                ) {
                    items(details.seasons) { season ->
                        val active = season == selectedSeason
                        Text(
                            text = "Season $season",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) ViiColors.Primary else ViiColors.Secondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(ViiSpacing.ButtonRadius))
                                .background(if (active) ViiColors.Surface else ViiColors.Canvas)
                                .border(1.dp, if (active) ViiColors.Secondary else ViiColors.Muted, RoundedCornerShape(ViiSpacing.ButtonRadius))
                                .focusable()
                                .clickable { selectedSeason = season }
                                .padding(horizontal = ViiSpacing.Sm, vertical = 10.dp),
                        )
                    }
                }
            }
        }

        item(key = "ep_heading") {
            Text(
                text = "Episodes (${episodes.size})",
                style = MaterialTheme.typography.titleLarge,
                color = ViiColors.Primary,
                modifier = Modifier.padding(horizontal = if (isTv) 0.dp else ViiSpacing.Sm),
            )
        }

        items(episodes, key = { it.id }) { ep ->
            val watched = ep.id in watchedEpisodeIds
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isTv) 0.dp else ViiSpacing.Sm)
                    .clip(RoundedCornerShape(ViiSpacing.CardRadius))
                    .background(ViiColors.Surface)
                    .focusable()
                    .clickable { onPlayEpisode(details.item, ep) }
                    .padding(ViiSpacing.Xs),
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(ep.thumbnailUrl ?: details.item.backdropUrl)
                        .crossfade(ViiMotion.FastMs)
                        .build(),
                    contentDescription = ep.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(if (isTv) 180.dp else 136.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(ViiSpacing.ButtonRadius)),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "${ep.episodeNumber}. ${ep.title}",
                        style = MaterialTheme.typography.titleMedium,
                        color = ViiColors.Primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (ep.synopsis.isNotBlank()) {
                        Text(
                            text = ep.synopsis,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ViiColors.Secondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (watched) {
                        Text("Watched", style = MaterialTheme.typography.labelMedium, color = ViiColors.Secondary)
                    }
                }
                if (!isTv) {
                    IconButton(
                        onClick = { onDownloadEpisode(details.item, ep) },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Download episode", tint = ViiColors.Primary)
                    }
                }
            }
        }

        if (details.similar.isNotEmpty()) {
            item(key = "similar") {
                Column(verticalArrangement = Arrangement.spacedBy(ViiSpacing.Sm)) {
                    Text(
                        text = "Similar titles",
                        style = MaterialTheme.typography.titleLarge,
                        color = ViiColors.Primary,
                        modifier = Modifier.padding(horizontal = if (isTv) 0.dp else ViiSpacing.Sm),
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Sm),
                        contentPadding = PaddingValues(horizontal = if (isTv) 0.dp else ViiSpacing.Sm),
                    ) {
                        items(details.similar, key = { it.id }) { sim ->
                            ViiPosterCard(item = sim, onClick = { onOpenSimilar(sim) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SearchScreen(
    query: String,
    selectedType: MediaType?,
    selectedGenre: String?,
    recentSearches: List<String>,
    results: List<MediaItem>,
    isSearching: Boolean,
    onQueryChange: (String) -> Unit,
    onTypeChange: (MediaType?) -> Unit,
    onGenreChange: (String?) -> Unit,
    onVoiceSearch: () -> Unit,
    onOpenDetails: (MediaItem) -> Unit,
) {
    val isTv = LocalIsTv.current
    val genres = listOf("Action", "Drama", "Sci-Fi", "Fantasy", "Comedy", "Thriller")

    Column(
        verticalArrangement = Arrangement.spacedBy(ViiSpacing.Sm),
        modifier = Modifier
            .fillMaxSize()
            .background(ViiColors.Canvas)
            .padding(horizontal = if (isTv) 0.dp else ViiSpacing.Sm, vertical = ViiSpacing.Sm),
    ) {
        Text("Search", style = MaterialTheme.typography.headlineMedium, color = ViiColors.Primary)

        Row(
            horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Xs),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search anime, movies, or series", color = ViiColors.Secondary) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = ViiColors.Secondary) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = ViiColors.Primary,
                    unfocusedTextColor = ViiColors.Primary,
                    focusedBorderColor = ViiColors.Primary,
                    unfocusedBorderColor = ViiColors.Muted,
                    focusedContainerColor = ViiColors.Surface,
                    unfocusedContainerColor = ViiColors.Surface,
                ),
                modifier = Modifier.weight(1f),
            )
            if (isTv) {
                IconButton(
                    onClick = onVoiceSearch,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(ViiSpacing.ButtonRadius))
                        .background(ViiColors.Surface),
                ) {
                    Icon(Icons.Default.Mic, contentDescription = "Voice search", tint = ViiColors.Primary)
                }
            }
        }

        // Type & genre filter chips
        LazyRow(horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Xs)) {
            val typeOptions: List<Pair<String, MediaType?>> = listOf(
                "All" to null,
                "Anime" to MediaType.ANIME,
                "Movies" to MediaType.MOVIE,
                "Series" to MediaType.SERIES,
            )
            items(typeOptions) { (label, type) ->
                FilterChipPill(label = label, selected = selectedType == type) { onTypeChange(type) }
            }
            items(genres) { genre ->
                FilterChipPill(label = genre, selected = selectedGenre == genre) {
                    onGenreChange(if (selectedGenre == genre) null else genre)
                }
            }
        }

        if (query.isBlank() && recentSearches.isNotEmpty()) {
            Text("Recent searches", style = MaterialTheme.typography.titleMedium, color = ViiColors.Secondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Xs)) {
                items(recentSearches) { recent ->
                    FilterChipPill(label = recent, selected = false) { onQueryChange(recent) }
                }
            }
        }

        when {
            isSearching -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ViiSakuraLoader("Searching")
            }
            query.isNotBlank() && results.isEmpty() -> ViiEmptyState(
                title = "No matches for \"$query\"",
                body = "Try a different title, switch the type filter to All, or check your connected providers in Settings.",
            )
            results.isNotEmpty() -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = if (isTv) 176.dp else 128.dp),
                horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(ViiSpacing.Md),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(results, key = { it.id }) { item ->
                    ViiPosterCard(item = item, onClick = { onOpenDetails(item) })
                }
            }
        }
    }
}

@Composable
private fun FilterChipPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(ViiSpacing.ButtonRadius)
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) ViiColors.Canvas else ViiColors.Primary,
        modifier = Modifier
            .clip(shape)
            .background(if (selected) ViiColors.Primary else ViiColors.Surface)
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}
