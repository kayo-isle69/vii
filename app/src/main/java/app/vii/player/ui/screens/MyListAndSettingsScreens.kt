package app.vii.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.vii.player.data.local.AddonEntity
import app.vii.player.data.local.AppSettings
import app.vii.player.data.local.DownloadRecordEntity
import app.vii.player.data.local.ProfileEntity
import app.vii.player.data.model.AudioPreference
import app.vii.player.data.model.MediaItem
import app.vii.player.sync.AppReleaseInfo
import app.vii.player.sync.PairingSession
import app.vii.player.ui.components.ViiEmptyState
import app.vii.player.ui.components.ViiPosterCard
import app.vii.player.ui.theme.LocalIsTv
import app.vii.player.ui.theme.ViiColors
import app.vii.player.ui.theme.ViiSpacing

@Composable
fun MyListScreen(
    items: List<MediaItem>,
    downloads: List<DownloadRecordEntity>,
    onOpenDetails: (MediaItem) -> Unit,
    onPlayDownload: (DownloadRecordEntity) -> Unit,
    onRemoveDownload: (String) -> Unit,
    onBrowseHome: () -> Unit,
) {
    val isTv = LocalIsTv.current
    Column(
        verticalArrangement = Arrangement.spacedBy(ViiSpacing.Md),
        modifier = Modifier
            .fillMaxSize()
            .background(ViiColors.Canvas)
            .padding(horizontal = if (isTv) 0.dp else ViiSpacing.Sm, vertical = ViiSpacing.Sm),
    ) {
        Text("My List", style = MaterialTheme.typography.headlineMedium, color = ViiColors.Primary)

        if (!isTv && downloads.isNotEmpty()) {
            Text("Saved offline", style = MaterialTheme.typography.titleLarge, color = ViiColors.Primary)
            downloads.take(5).forEach { dl ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ViiSpacing.CardRadius))
                        .background(ViiColors.Surface)
                        .padding(ViiSpacing.Sm),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(dl.title, style = MaterialTheme.typography.titleMedium, color = ViiColors.Primary)
                        Text("${dl.episodeLabel} · ${dl.qualityHeight}p · ${dl.state} (${dl.progressPercent}%)", style = MaterialTheme.typography.labelMedium, color = ViiColors.Secondary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Xs)) {
                        if (dl.state == "COMPLETED") {
                            Button(
                                onClick = { onPlayDownload(dl) },
                                colors = ButtonDefaults.buttonColors(containerColor = ViiColors.Primary, contentColor = ViiColors.Canvas),
                            ) {
                                Text("Play")
                            }
                        }
                        OutlinedButton(onClick = { onRemoveDownload(dl.downloadId) }) {
                            Text("Remove", color = ViiColors.Secondary)
                        }
                    }
                }
            }
        }

        if (items.isEmpty()) {
            ViiEmptyState(
                title = "Your list is empty",
                body = "Save anime, movies, or series from Home or Details to find them quickly on Phone and TV.",
                actionLabel = "Browse catalog",
                onAction = onBrowseHome,
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = if (isTv) 176.dp else 128.dp),
                horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(ViiSpacing.Md),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(items, key = { it.id }) { item ->
                    ViiPosterCard(item = item, onClick = { onOpenDetails(item) })
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    profiles: List<ProfileEntity>,
    addons: List<AddonEntity>,
    pairingSession: PairingSession?,
    latestRelease: AppReleaseInfo?,
    statusMessage: String?,
    onSelectProfile: (profileId: String, pinAttempt: String?) -> Unit,
    onCreateProfile: (name: String, pin: String) -> Unit,
    onInstallAddonUrl: (String) -> Unit,
    onAddJellyfin: (name: String, url: String, apiKey: String) -> Unit,
    onAddM3uPlaylist: (name: String, url: String, acceptedLegalTerms: Boolean) -> Unit,
    onAddXtreamIptv: (name: String, serverUrl: String, username: String, password: String, acceptedLegalTerms: Boolean) -> Unit,
    onToggleAddon: (id: String, enabled: Boolean) -> Unit,
    onDeleteAddon: (id: String) -> Unit,
    onStartTvReceiver: () -> Unit,
    onStopTvReceiver: () -> Unit,
    onBeamToTv: (hostPort: String, code: String) -> Unit,
    onSaveTmdbToken: (String) -> Unit,
    onSaveCloudUrl: (String) -> Unit,
    onUpdatePlaybackPrefs: (AudioPreference, Int, Boolean) -> Unit,
    onUpdateDownloadPrefs: (Boolean, Boolean) -> Unit,
    onCheckUpdates: () -> Unit,
) {
    val isTv = LocalIsTv.current
    var addonUrlInput by remember { mutableStateOf("") }
    var jellyfinUrl by remember { mutableStateOf("") }
    var jellyfinKey by remember { mutableStateOf("") }
    var m3uName by remember { mutableStateOf("") }
    var m3uUrl by remember { mutableStateOf("") }
    var xtreamServer by remember { mutableStateOf("") }
    var xtreamUser by remember { mutableStateOf("") }
    var xtreamPass by remember { mutableStateOf("") }
    var m3uLegalAccepted by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }
    var newProfilePin by remember { mutableStateOf("") }
    var pendingPinProfile by remember { mutableStateOf<ProfileEntity?>(null) }
    var pinUnlockInput by remember { mutableStateOf("") }
    var tvHostInput by remember { mutableStateOf("") }
    var tvCodeInput by remember { mutableStateOf("") }
    var tmdbInput by remember(settings.tmdbToken) { mutableStateOf(settings.tmdbToken) }
    var cloudInput by remember(settings.cloudSyncUrl) { mutableStateOf(settings.cloudSyncUrl) }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(ViiSpacing.Md),
        contentPadding = PaddingValues(
            horizontal = if (isTv) 0.dp else ViiSpacing.Sm,
            vertical = ViiSpacing.Sm,
        ),
        modifier = Modifier.fillMaxSize().background(ViiColors.Canvas),
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, color = ViiColors.Primary)
        }

        if (!statusMessage.isNullOrBlank()) {
            item {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ViiColors.Primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ViiSpacing.ButtonRadius))
                        .background(ViiColors.Surface)
                        .border(1.dp, ViiColors.Secondary, RoundedCornerShape(ViiSpacing.ButtonRadius))
                        .padding(ViiSpacing.Sm),
                )
            }
        }

        // 1. Profiles
        item {
            SettingsCard("Profiles") {
                profiles.forEach { profile ->
                    val active = profile.id == settings.activeProfileId
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(ViiSpacing.ButtonRadius))
                            .background(if (active) ViiColors.Canvas else ViiColors.Surface)
                            .clickable {
                                if (profile.pinHash != null && !active) {
                                    pendingPinProfile = profile
                                    pinUnlockInput = ""
                                } else {
                                    onSelectProfile(profile.id, null)
                                }
                            }
                            .padding(12.dp),
                    ) {
                        Text(
                            text = profile.name + if (profile.pinHash != null) " (PIN)" else "",
                            style = MaterialTheme.typography.titleMedium,
                            color = ViiColors.Primary,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (active) "Active" else "Switch",
                            style = MaterialTheme.typography.labelMedium,
                            color = ViiColors.Secondary,
                        )
                    }
                }
                val lockedProfile = pendingPinProfile
                if (lockedProfile != null) {
                    Spacer(Modifier.height(ViiSpacing.Xs))
                    Text("Enter PIN for ${lockedProfile.name}", style = MaterialTheme.typography.titleMedium, color = ViiColors.Primary)
                    ViiInputField(pinUnlockInput, { pinUnlockInput = it }, "Profile PIN")
                    Row(horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Xs)) {
                        Button(
                            onClick = {
                                onSelectProfile(lockedProfile.id, pinUnlockInput)
                                pendingPinProfile = null
                                pinUnlockInput = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ViiColors.Primary, contentColor = ViiColors.Canvas),
                        ) {
                            Text("Unlock")
                        }
                        OutlinedButton(onClick = { pendingPinProfile = null }) {
                            Text("Cancel", color = ViiColors.Secondary)
                        }
                    }
                }
                Spacer(Modifier.height(ViiSpacing.Xs))
                ViiInputField(newProfileName, { newProfileName = it }, "New profile name")
                ViiInputField(newProfilePin, { newProfilePin = it }, "Optional 4-digit PIN")
                Button(
                    onClick = {
                        if (newProfileName.isNotBlank()) {
                            onCreateProfile(newProfileName.trim(), newProfilePin.trim())
                            newProfileName = ""
                            newProfilePin = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ViiColors.Primary, contentColor = ViiColors.Canvas),
                ) {
                    Text("Add profile")
                }
            }
        }

        // 2. Open Providers & External Addons
        item {
            SettingsCard("Providers & addons") {
                Text(
                    "Open Cinema and Internet Archive work out of the box. Add any Stremio v3 or vii HTTP addon URL below, or connect your Jellyfin server.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ViiColors.Secondary,
                )
                addons.forEach { addon ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(addon.name, style = MaterialTheme.typography.titleMedium, color = ViiColors.Primary)
                            Text(addon.kind, style = MaterialTheme.typography.labelMedium, color = ViiColors.Secondary)
                        }
                        Switch(
                            checked = addon.enabled,
                            onCheckedChange = { onToggleAddon(addon.id, it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ViiColors.Canvas,
                                checkedTrackColor = ViiColors.Primary,
                                uncheckedTrackColor = ViiColors.Canvas,
                            ),
                        )
                        if (addon.kind != "BUILTIN") {
                            OutlinedButton(onClick = { onDeleteAddon(addon.id) }) {
                                Text("Remove", color = ViiColors.Secondary)
                            }
                        }
                    }
                }
                HorizontalDivider(color = ViiColors.Muted)
                ViiInputField(addonUrlInput, { addonUrlInput = it }, "HTTPS addon manifest.json URL")
                Button(
                    onClick = {
                        if (addonUrlInput.isNotBlank()) {
                            onInstallAddonUrl(addonUrlInput)
                            addonUrlInput = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ViiColors.Primary, contentColor = ViiColors.Canvas),
                ) {
                    Text("Install addon")
                }
                HorizontalDivider(color = ViiColors.Muted)
                ViiInputField(jellyfinUrl, { jellyfinUrl = it }, "Jellyfin server URL (e.g. http://192.168.1.5:8096)")
                ViiInputField(jellyfinKey, { jellyfinKey = it }, "Jellyfin API key")
                OutlinedButton(
                    onClick = {
                        if (jellyfinUrl.isNotBlank()) {
                            onAddJellyfin("My Jellyfin", jellyfinUrl, jellyfinKey)
                            jellyfinUrl = ""
                            jellyfinKey = ""
                        }
                    },
                ) {
                    Text("Connect Jellyfin", color = ViiColors.Primary)
                }
                HorizontalDivider(color = ViiColors.Muted)
                Text("M3U / IPTV playlist", style = MaterialTheme.typography.titleMedium, color = ViiColors.Primary)
                Column(
                    verticalArrangement = Arrangement.spacedBy(ViiSpacing.Xs),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ViiSpacing.ButtonRadius))
                        .background(ViiColors.Canvas)
                        .border(1.dp, ViiColors.Primary, RoundedCornerShape(ViiSpacing.ButtonRadius))
                        .padding(12.dp),
                ) {
                    Text(
                        text = "Legal notice & anti-piracy policy",
                        style = MaterialTheme.typography.titleMedium,
                        color = ViiColors.Primary,
                    )
                    Text(
                        text = "Only add M3U/IPTV playlists that you are legally authorized to stream (free-to-air broadcasts, personal servers, or your own paid IPTV subscription). Using unauthorized or pirated feeds violates vii's Terms & Conditions and will result in termination of your app access once account enforcement launches.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ViiColors.Secondary,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { m3uLegalAccepted = !m3uLegalAccepted }
                            .padding(vertical = 4.dp),
                    ) {
                        Checkbox(
                            checked = m3uLegalAccepted,
                            onCheckedChange = { m3uLegalAccepted = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = ViiColors.Primary,
                                checkmarkColor = ViiColors.Canvas,
                                uncheckedColor = ViiColors.Secondary,
                            ),
                        )
                        Text(
                            text = "I confirm I am authorized to stream this playlist and understand unauthorized piracy leads to termination.",
                            style = MaterialTheme.typography.labelMedium,
                            color = ViiColors.Primary,
                        )
                    }
                }
                ViiInputField(m3uName, { m3uName = it }, "Playlist label (e.g. Home IPTV)")
                ViiInputField(m3uUrl, { m3uUrl = it }, "M3U / M3U8 playlist URL")
                Button(
                    onClick = {
                        if (m3uUrl.isNotBlank()) {
                            onAddM3uPlaylist(m3uName, m3uUrl, m3uLegalAccepted)
                            if (m3uLegalAccepted) {
                                m3uName = ""
                                m3uUrl = ""
                            }
                        }
                    },
                    enabled = m3uLegalAccepted && m3uUrl.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ViiColors.Primary,
                        contentColor = ViiColors.Canvas,
                        disabledContainerColor = ViiColors.Canvas,
                        disabledContentColor = ViiColors.Muted,
                    ),
                ) {
                    Text("Connect M3U URL")
                }
                HorizontalDivider(color = ViiColors.Muted)
                Text("Or Xtream Codes login (paid IPTV)", style = MaterialTheme.typography.labelMedium, color = ViiColors.Secondary)
                ViiInputField(xtreamServer, { xtreamServer = it }, "Server URL (e.g. http://provider.example:8080)")
                ViiInputField(xtreamUser, { xtreamUser = it }, "Username")
                ViiInputField(xtreamPass, { xtreamPass = it }, "Password")
                Button(
                    onClick = {
                        onAddXtreamIptv(m3uName, xtreamServer, xtreamUser, xtreamPass, m3uLegalAccepted)
                    },
                    enabled = m3uLegalAccepted && xtreamServer.isNotBlank() && xtreamUser.isNotBlank() && xtreamPass.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ViiColors.Primary,
                        contentColor = ViiColors.Canvas,
                        disabledContainerColor = ViiColors.Canvas,
                        disabledContentColor = ViiColors.Muted,
                    ),
                ) {
                    Text("Connect Xtream IPTV")
                }
            }
        }

        // 3. Phone <-> Smart TV LAN Pairing Sync
        item {
            SettingsCard("Phone & TV LAN sync") {
                if (isTv) {
                    if (pairingSession == null) {
                        Text("Start a temporary 5-minute pairing session to receive providers and profiles from your phone over Wi-Fi.", style = MaterialTheme.typography.bodyMedium, color = ViiColors.Secondary)
                        Button(
                            onClick = onStartTvReceiver,
                            colors = ButtonDefaults.buttonColors(containerColor = ViiColors.Primary, contentColor = ViiColors.Canvas),
                        ) {
                            Text("Show pairing code")
                        }
                    } else {
                        Text("TV Address: ${pairingSession.host}:${pairingSession.port}", style = MaterialTheme.typography.titleMedium, color = ViiColors.Primary)
                        Text("6-Digit Code: ${pairingSession.code}", style = MaterialTheme.typography.headlineMedium, color = ViiColors.Primary)
                        Text("QR Payload: ${pairingSession.qrPayload}", style = MaterialTheme.typography.labelMedium, color = ViiColors.Secondary)
                        OutlinedButton(onClick = onStopTvReceiver) {
                            Text("Stop pairing", color = ViiColors.Secondary)
                        }
                    }
                } else {
                    Text("Beam your installed providers, profiles, and watch history to your Smart TV on the same Wi-Fi.", style = MaterialTheme.typography.bodyMedium, color = ViiColors.Secondary)
                    ViiInputField(tvHostInput, { tvHostInput = it }, "TV address (host:port)")
                    ViiInputField(tvCodeInput, { tvCodeInput = it }, "6-digit TV code")
                    Button(
                        onClick = { onBeamToTv(tvHostInput, tvCodeInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = ViiColors.Primary, contentColor = ViiColors.Canvas),
                    ) {
                        Text("Sync to TV")
                    }
                }
            }
        }

        // 4. Playback & Downloads
        item {
            SettingsCard("Playback & downloads") {
                Row(horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Xs)) {
                    AudioPreference.entries.forEach { pref ->
                        val active = settings.preferredAudio == pref
                        OutlinedButton(
                            onClick = { onUpdatePlaybackPrefs(pref, settings.preferredQualityHeight, settings.autoPlayNextEpisode) },
                        ) {
                            Text(pref.name, color = if (active) ViiColors.Primary else ViiColors.Secondary)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Auto-play next episode", style = MaterialTheme.typography.bodyLarge, color = ViiColors.Primary, modifier = Modifier.weight(1f))
                    Switch(
                        checked = settings.autoPlayNextEpisode,
                        onCheckedChange = { onUpdatePlaybackPrefs(settings.preferredAudio, settings.preferredQualityHeight, it) },
                    )
                }
                if (!isTv) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Download on Wi-Fi only", style = MaterialTheme.typography.bodyLarge, color = ViiColors.Primary, modifier = Modifier.weight(1f))
                        Switch(
                            checked = settings.wifiOnlyDownloads,
                            onCheckedChange = { onUpdateDownloadPrefs(it, settings.autoDeleteWatchedDownloads) },
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Auto-delete watched downloads", style = MaterialTheme.typography.bodyLarge, color = ViiColors.Primary, modifier = Modifier.weight(1f))
                        Switch(
                            checked = settings.autoDeleteWatchedDownloads,
                            onCheckedChange = { onUpdateDownloadPrefs(settings.wifiOnlyDownloads, it) },
                        )
                    }
                }
            }
        }

        // 5. Optional Metadata & Cloud Sync + Releases Updater
        item {
            SettingsCard("Metadata, optional cloud & updates") {
                ViiInputField(tmdbInput, { tmdbInput = it }, "Optional TMDB API Read Access Token")
                OutlinedButton(onClick = { onSaveTmdbToken(tmdbInput) }) {
                    Text("Save TMDB token", color = ViiColors.Primary)
                }
                ViiInputField(cloudInput, { cloudInput = it }, "Optional Vercel cloud sync URL")
                OutlinedButton(onClick = { onSaveCloudUrl(cloudInput) }) {
                    Text("Save cloud URL", color = ViiColors.Primary)
                }
                HorizontalDivider(color = ViiColors.Muted)
                if (latestRelease != null && latestRelease.isNewer) {
                    Text("Update available: ${latestRelease.tagName}", style = MaterialTheme.typography.titleMedium, color = ViiColors.Primary)
                    Text(latestRelease.releaseUrl, style = MaterialTheme.typography.labelMedium, color = ViiColors.Secondary)
                }
                OutlinedButton(onClick = onCheckUpdates) {
                    Text("Check GitHub Releases", color = ViiColors.Primary)
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(ViiSpacing.Xs),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ViiSpacing.CardRadius))
            .background(ViiColors.Surface)
            .border(1.dp, ViiColors.Muted, RoundedCornerShape(ViiSpacing.CardRadius))
            .padding(ViiSpacing.Sm),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = ViiColors.Primary)
        content()
    }
}

@Composable
private fun ViiInputField(value: String, onValueChange: (String) -> Unit, placeholder: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, color = ViiColors.Secondary) },
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = ViiColors.Primary,
            unfocusedTextColor = ViiColors.Primary,
            focusedBorderColor = ViiColors.Primary,
            unfocusedBorderColor = ViiColors.Muted,
            focusedContainerColor = ViiColors.Canvas,
            unfocusedContainerColor = ViiColors.Canvas,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
