package app.vii.player.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

val LocalIsTv = staticCompositionLocalOf { false }
val LocalReducedMotion = staticCompositionLocalOf { false }

private val ViiDarkColorScheme = darkColorScheme(
    primary = ViiColors.Primary,
    onPrimary = ViiColors.Canvas,
    primaryContainer = ViiColors.Surface,
    onPrimaryContainer = ViiColors.Primary,
    secondary = ViiColors.Secondary,
    onSecondary = ViiColors.Canvas,
    secondaryContainer = ViiColors.Surface,
    onSecondaryContainer = ViiColors.Primary,
    tertiary = ViiColors.Secondary,
    onTertiary = ViiColors.Canvas,
    background = ViiColors.Canvas,
    onBackground = ViiColors.Primary,
    surface = ViiColors.Canvas,
    onSurface = ViiColors.Primary,
    surfaceVariant = ViiColors.Surface,
    onSurfaceVariant = ViiColors.Secondary,
    outline = ViiColors.Muted,
    outlineVariant = ViiColors.Muted,
    // Keep error surfaces inside the strict 5-token palette (no red).
    error = ViiColors.Primary,
    onError = ViiColors.Canvas,
    errorContainer = ViiColors.Surface,
    onErrorContainer = ViiColors.Primary,
)

fun Context.isAndroidTvDevice(): Boolean {
    val uiMode = resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
    return uiMode == Configuration.UI_MODE_TYPE_TELEVISION ||
        packageManager.hasSystemFeature("android.software.leanback")
}

fun Context.prefersReducedMotion(): Boolean {
    val scale = runCatching {
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }.getOrDefault(1f)
    return scale == 0f
}

@Composable
fun ViiTheme(
    isTv: Boolean = LocalContext.current.isAndroidTvDevice(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) { context.prefersReducedMotion() }
    val typography = if (isTv) ViiTvTypography else ViiPhoneTypography

    CompositionLocalProvider(
        LocalIsTv provides isTv,
        LocalReducedMotion provides reducedMotion,
    ) {
        MaterialTheme(
            colorScheme = ViiDarkColorScheme,
            typography = typography,
            content = content,
        )
    }
}
