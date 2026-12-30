package app.vii.player.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Strict 5-token palette for vii ("lantern-lit Japanese street at night under cherry blossoms").
 * Never introduce other accent colors (red included).
 */
object ViiColors {
    /** Primary app canvas background and text on primary Play buttons. */
    val Canvas = Color(0xFF16131F)

    /** Cards, bottom sheets, TV navigation rail, inactive chips. */
    val Surface = Color(0xFF4A3F4B)

    /** Titles, primary text, main Play button fill, and TV 3dp focus ring. */
    val Primary = Color(0xFFF0D9E4)

    /** Secondary text, metadata, active tab indicators, progress bars, seek bar. */
    val Secondary = Color(0xFFC1A0AC)

    /** Dividers, disabled states, and decorative details ONLY (never small text). */
    val Muted = Color(0xFF806C79)
}

/** Shared 8dp grid spacing and shape radii across Phone and Android TV. */
object ViiSpacing {
    val Xs: Dp = 8.dp
    val Sm: Dp = 16.dp
    val Md: Dp = 24.dp
    val Lg: Dp = 32.dp
    val Xl: Dp = 48.dp

    val TvSafeHorizontal: Dp = 48.dp
    val TvSafeVertical: Dp = 27.dp

    val PosterRadius: Dp = 10.dp
    val CardRadius: Dp = 12.dp
    val ButtonRadius: Dp = 8.dp
    val SheetRadius: Dp = 16.dp
    val TvFocusRingWidth: Dp = 3.dp
    val MinPhoneTouchTarget: Dp = 48.dp
}

/** Shared motion timing bounds (150–200ms) and TV focus constants. */
object ViiMotion {
    const val FastMs: Int = 150
    const val StandardMs: Int = 200
    const val TvFocusScale: Float = 1.08f
    const val TvHeroDebounceMs: Long = 350L
}
