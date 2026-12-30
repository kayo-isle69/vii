package app.vii.player.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.vii.player.ui.theme.LocalIsTv
import app.vii.player.ui.theme.LocalReducedMotion
import app.vii.player.ui.theme.ViiColors
import app.vii.player.ui.theme.ViiMotion
import app.vii.player.ui.theme.ViiSpacing

enum class ViiDestination(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Default.Home),
    SEARCH("Search", Icons.Default.Search),
    MY_LIST("My List", Icons.Default.Bookmark),
    SETTINGS("Settings", Icons.Default.Settings),
}

/**
 * Dual navigation shell:
 * - Phone: bottom navigation bar with Home, Search, My List, Settings.
 * - Android TV: collapsed left rail expanding on focus + 48dp horizontal / 27dp vertical safe margins.
 */
@Composable
fun ViiAppShell(
    current: ViiDestination,
    onSelect: (ViiDestination) -> Unit,
    content: @Composable () -> Unit,
) {
    val isTv = LocalIsTv.current
    if (isTv) {
        TvNavigationShell(current = current, onSelect = onSelect, content = content)
    } else {
        Scaffold(
            containerColor = ViiColors.Canvas,
            bottomBar = {
                NavigationBar(containerColor = ViiColors.Surface) {
                    ViiDestination.entries.forEach { dest ->
                        val selected = dest == current
                        NavigationBarItem(
                            selected = selected,
                            onClick = { onSelect(dest) },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label, style = MaterialTheme.typography.labelMedium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ViiColors.Primary,
                                selectedTextColor = ViiColors.Primary,
                                indicatorColor = ViiColors.Canvas,
                                unselectedIconColor = ViiColors.Secondary,
                                unselectedTextColor = ViiColors.Secondary,
                            ),
                        )
                    }
                }
            },
        ) { innerPadding ->
            Box(Modifier.fillMaxSize().padding(innerPadding).background(ViiColors.Canvas)) {
                content()
            }
        }
    }
}

@Composable
private fun TvNavigationShell(
    current: ViiDestination,
    onSelect: (ViiDestination) -> Unit,
    content: @Composable () -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    var railHasFocus by remember { mutableStateOf(false) }
    val railWidth by animateDpAsState(
        targetValue = if (railHasFocus) 224.dp else 72.dp,
        animationSpec = tween(if (reducedMotion) 0 else ViiMotion.StandardMs),
        label = "tv_rail_width",
    )

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(ViiColors.Canvas)
            .padding(
                horizontal = ViiSpacing.TvSafeHorizontal,
                vertical = ViiSpacing.TvSafeVertical,
            ),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(ViiSpacing.Sm),
            modifier = Modifier
                .width(railWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(ViiSpacing.CardRadius))
                .background(ViiColors.Surface)
                .onFocusChanged { railHasFocus = it.hasFocus }
                .padding(ViiSpacing.Xs),
        ) {
            Text(
                text = "vii",
                style = MaterialTheme.typography.headlineMedium,
                color = ViiColors.Primary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = ViiSpacing.Sm),
            )
            ViiDestination.entries.forEach { dest ->
                val selected = dest == current
                var itemFocused by remember { mutableStateOf(false) }
                val shape = RoundedCornerShape(ViiSpacing.ButtonRadius)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ViiSpacing.Sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(shape)
                        .background(if (selected) ViiColors.Canvas else ViiColors.Surface)
                        .then(
                            if (itemFocused) Modifier.border(ViiSpacing.TvFocusRingWidth, ViiColors.Primary, shape)
                            else Modifier,
                        )
                        .onFocusChanged { itemFocused = it.isFocused }
                        .focusable()
                        .clickable { onSelect(dest) }
                        .padding(horizontal = 14.dp),
                ) {
                    Icon(
                        imageVector = dest.icon,
                        contentDescription = dest.label,
                        tint = if (selected || itemFocused) ViiColors.Primary else ViiColors.Secondary,
                        modifier = Modifier.size(24.dp),
                    )
                    if (railHasFocus) {
                        Text(
                            text = dest.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected || itemFocused) ViiColors.Primary else ViiColors.Secondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(ViiSpacing.Md))
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            content()
        }
    }
}
