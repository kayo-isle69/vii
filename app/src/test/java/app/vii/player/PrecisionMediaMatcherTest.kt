package app.vii.player

import app.vii.player.data.model.MediaItem
import app.vii.player.data.model.MediaType
import app.vii.player.data.provider.MatchCandidate
import app.vii.player.data.provider.PrecisionMediaMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PrecisionMediaMatcherTest {

    @Test
    fun matchesRomajiAliasWhileRejectingShortPowerPointOrWrongEpisodeCount() {
        val item = MediaItem(
            id = "anilist:101922",
            title = "Demon Slayer: Kimetsu no Yaiba",
            type = MediaType.ANIME,
            year = 2019,
            alternateTitles = listOf("Kimetsu no Yaiba"),
            expectedEpisodeCount = 26,
            expectedDurationSeconds = 24 * 60, // 1440s
        )

        val candidates = listOf(
            // Junk 25-second slideshow with matching name -> MUST BE REJECTED
            MatchCandidate(value = "slideshow", title = "Kimetsu no Yaiba", durationSeconds = 25),
            // Unrelated show with similar first word -> MUST BE REJECTED
            MatchCandidate(value = "wrong", title = "Demon King", durationSeconds = 1440, episodeCount = 12),
            // Exact Romaji alias with matching duration & episode count -> MUST WIN
            MatchCandidate(value = "real", title = "[EN] Kimetsu no Yaiba (2019) 1080p", year = 2019, durationSeconds = 1420, episodeCount = 26),
        )

        assertEquals("real", PrecisionMediaMatcher.findBestMatch(item, candidates))
    }

    @Test
    fun rejectsCreepyThreeMinuteVideoWhenExpectingFullMovie() {
        val movie = MediaItem(
            id = "imdb:tt123",
            title = "Night Express",
            type = MediaType.MOVIE,
            expectedDurationSeconds = 95 * 60,
        )
        val candidates = listOf(
            MatchCandidate(value = "creepy", title = "Night Express", durationSeconds = 180),
        )
        assertNull(PrecisionMediaMatcher.findBestMatch(movie, candidates))
    }
}
