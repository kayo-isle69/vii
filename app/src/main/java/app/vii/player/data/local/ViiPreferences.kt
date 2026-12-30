package app.vii.player.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.vii.player.BuildConfig
import app.vii.player.data.model.AudioPreference
import app.vii.player.data.model.MediaUniverse
import app.vii.player.data.model.SubtitleStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.viiDataStore by preferencesDataStore(name = "vii_settings")

data class AppSettings(
    val activeProfileId: String = "default",
    val activeUniverse: MediaUniverse = MediaUniverse.ANIME,
    val tmdbToken: String = BuildConfig.DEFAULT_TMDB_TOKEN,
    val cloudSyncUrl: String = "",
    val wifiOnlyDownloads: Boolean = true,
    val autoDeleteWatchedDownloads: Boolean = false,
    val autoPlayNextEpisode: Boolean = true,
    val preferredAudio: AudioPreference = AudioPreference.SUB,
    val preferredQualityHeight: Int = 1080,
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
)

class ViiPreferences(private val context: Context) {
    private object Keys {
        val ACTIVE_PROFILE_ID = stringPreferencesKey("active_profile_id")
        val ACTIVE_UNIVERSE = stringPreferencesKey("active_universe")
        val TMDB_TOKEN = stringPreferencesKey("tmdb_token")
        val CLOUD_SYNC_URL = stringPreferencesKey("cloud_sync_url")
        val WIFI_ONLY_DOWNLOADS = booleanPreferencesKey("wifi_only_downloads")
        val AUTO_DELETE_WATCHED = booleanPreferencesKey("auto_delete_watched")
        val AUTO_PLAY_NEXT = booleanPreferencesKey("auto_play_next")
        val PREFERRED_AUDIO = stringPreferencesKey("preferred_audio")
        val PREFERRED_QUALITY = intPreferencesKey("preferred_quality")
        val SUB_FONT_SIZE = floatPreferencesKey("sub_font_size")
        val SUB_DELAY_MS = longPreferencesKey("sub_delay_ms")
        val SUB_COLOR_ARGB = longPreferencesKey("sub_color_argb")
        val SUB_BG_OPACITY = floatPreferencesKey("sub_bg_opacity")
        val SUB_USE_SERIF = booleanPreferencesKey("sub_use_serif")
    }

    val settings: Flow<AppSettings> = context.viiDataStore.data.map { prefs ->
        AppSettings(
            activeProfileId = prefs[Keys.ACTIVE_PROFILE_ID] ?: "default",
            activeUniverse = runCatching {
                MediaUniverse.valueOf(prefs[Keys.ACTIVE_UNIVERSE] ?: MediaUniverse.ANIME.name)
            }.getOrDefault(MediaUniverse.ANIME),
            tmdbToken = prefs[Keys.TMDB_TOKEN]?.ifBlank { BuildConfig.DEFAULT_TMDB_TOKEN }
                ?: BuildConfig.DEFAULT_TMDB_TOKEN,
            cloudSyncUrl = prefs[Keys.CLOUD_SYNC_URL] ?: "",
            wifiOnlyDownloads = prefs[Keys.WIFI_ONLY_DOWNLOADS] ?: true,
            autoDeleteWatchedDownloads = prefs[Keys.AUTO_DELETE_WATCHED] ?: false,
            autoPlayNextEpisode = prefs[Keys.AUTO_PLAY_NEXT] ?: true,
            preferredAudio = runCatching {
                AudioPreference.valueOf(prefs[Keys.PREFERRED_AUDIO] ?: AudioPreference.SUB.name)
            }.getOrDefault(AudioPreference.SUB),
            preferredQualityHeight = prefs[Keys.PREFERRED_QUALITY] ?: 1080,
            subtitleStyle = SubtitleStyle(
                fontSizeSp = prefs[Keys.SUB_FONT_SIZE] ?: 20f,
                delayMs = prefs[Keys.SUB_DELAY_MS] ?: 0L,
                textColorArgb = prefs[Keys.SUB_COLOR_ARGB] ?: 0xFFF0D9E4,
                backgroundOpacity = prefs[Keys.SUB_BG_OPACITY] ?: 0.55f,
                useSerifFont = prefs[Keys.SUB_USE_SERIF] ?: false,
            ),
        )
    }

    suspend fun setActiveProfile(profileId: String) {
        context.viiDataStore.edit { it[Keys.ACTIVE_PROFILE_ID] = profileId }
    }

    suspend fun setActiveUniverse(universe: MediaUniverse) {
        context.viiDataStore.edit { it[Keys.ACTIVE_UNIVERSE] = universe.name }
    }

    suspend fun setTmdbToken(token: String) {
        context.viiDataStore.edit { it[Keys.TMDB_TOKEN] = token.trim() }
    }

    suspend fun setCloudSyncUrl(url: String) {
        context.viiDataStore.edit { it[Keys.CLOUD_SYNC_URL] = url.trim() }
    }

    suspend fun setDownloadOptions(wifiOnly: Boolean, autoDeleteWatched: Boolean) {
        context.viiDataStore.edit {
            it[Keys.WIFI_ONLY_DOWNLOADS] = wifiOnly
            it[Keys.AUTO_DELETE_WATCHED] = autoDeleteWatched
        }
    }

    suspend fun setPlaybackPreferences(audio: AudioPreference, qualityHeight: Int, autoPlayNext: Boolean) {
        context.viiDataStore.edit {
            it[Keys.PREFERRED_AUDIO] = audio.name
            it[Keys.PREFERRED_QUALITY] = qualityHeight
            it[Keys.AUTO_PLAY_NEXT] = autoPlayNext
        }
    }

    suspend fun setSubtitleStyle(style: SubtitleStyle) {
        context.viiDataStore.edit {
            it[Keys.SUB_FONT_SIZE] = style.fontSizeSp
            it[Keys.SUB_DELAY_MS] = style.delayMs
            it[Keys.SUB_COLOR_ARGB] = style.textColorArgb
            it[Keys.SUB_BG_OPACITY] = style.backgroundOpacity
            it[Keys.SUB_USE_SERIF] = style.useSerifFont
        }
    }
}
