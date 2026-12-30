package app.vii.player.data.provider

import app.vii.player.data.model.Episode
import app.vii.player.data.model.MediaItem
import app.vii.player.data.model.StreamSource
import app.vii.player.data.model.SubtitleTrack

/**
 * Open contract implemented by built-in legal/open catalogs, self-hosted connectors,
 * Stremio v3 addons, and custom vii HTTP providers.
 */
interface MediaProvider {
    val id: String
    val name: String
    val supportsCatalog: Boolean get() = false

    suspend fun getFeaturedCatalog(limit: Int = 16): List<MediaItem> = emptyList()

    suspend fun search(query: String, limit: Int = 16): List<MediaItem> = emptyList()

    suspend fun resolveStreams(item: MediaItem, episode: Episode?): List<StreamSource>

    suspend fun resolveSubtitles(item: MediaItem, episode: Episode?): List<SubtitleTrack> = emptyList()
}
