package app.vii.player.data.provider

import app.vii.player.data.model.MediaItem
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class MatchCandidate<T>(
    val value: T,
    val title: String,
    val year: Int? = null,
    val durationSeconds: Int? = null,
    val episodeCount: Int? = null,
)

/**
 * High-precision cross-provider matcher.
 * Matches across all official title aliases (English, Romaji, Native, Synonyms),
 * and enforces strict duration, episode-count, and similarity gates so short slideshows
 * or unrelated titles are never mistakenly played.
 */
object PrecisionMediaMatcher {
    private val noiseRegex = Regex(
        """(\[[^\]]*]|\([^)]*\)|\b(2160p|1080p|720p|480p|4k|uhd|fhd|hd|sd|bluray|webrip|web-dl|x264|x265|hevc|sub|dub|multi|raw)\b)""",
        RegexOption.IGNORE_CASE,
    )

    fun normalize(raw: String): String =
        noiseRegex.replace(raw.lowercase(), " ")
            .replace(Regex("""[^a-z0-9\p{L}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    fun similarity(aRaw: String, bRaw: String): Double {
        val a = normalize(aRaw)
        val b = normalize(bRaw)
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0

        val editSim = 1.0 - (levenshtein(a, b).toDouble() / max(a.length, b.length).toDouble())
        val tokensA = a.split(" ").filter { it.isNotEmpty() }.toSet()
        val tokensB = b.split(" ").filter { it.isNotEmpty() }.toSet()
        val union = (tokensA + tokensB).size
        val jaccard = if (union > 0) (tokensA intersect tokensB).size.toDouble() / union.toDouble() else 0.0
        return (editSim * 0.55) + (jaccard * 0.45)
    }

    fun isDurationAcceptable(
        expectedSeconds: Int?,
        candidateSeconds: Int?,
        minValidClipSeconds: Int = 180,
    ): Boolean {
        if (candidateSeconds == null || candidateSeconds <= 0) return true
        // Reject tiny PowerPoint slideshows / teasers when expecting a real episode or movie.
        if (candidateSeconds < minValidClipSeconds && (expectedSeconds == null || expectedSeconds >= 300)) {
            return false
        }
        if (expectedSeconds == null || expectedSeconds <= 0) return true
        val allowedDelta = max(expectedSeconds * 0.25, 240.0)
        return abs(candidateSeconds - expectedSeconds) <= allowedDelta
    }

    fun isEpisodeCountAcceptable(expectedCount: Int?, candidateCount: Int?): Boolean {
        if (expectedCount == null || expectedCount <= 0 || candidateCount == null || candidateCount <= 0) {
            return true
        }
        val allowedDelta = max(2, (expectedCount * 0.15).toInt())
        return abs(candidateCount - expectedCount) <= allowedDelta
    }

    fun <T> findBestMatch(
        item: MediaItem,
        candidates: List<MatchCandidate<T>>,
        minScore: Double = 0.82,
    ): T? {
        val targetTitles = (listOf(item.title) + item.alternateTitles).distinct().filter { it.isNotBlank() }
        var bestValue: T? = null
        var bestScore = 0.0

        for (candidate in candidates) {
            if (!isDurationAcceptable(item.expectedDurationSeconds, candidate.durationSeconds)) continue
            if (!isEpisodeCountAcceptable(item.expectedEpisodeCount, candidate.episodeCount)) continue

            val titleScore = targetTitles.maxOfOrNull { similarity(it, candidate.title) } ?: 0.0
            if (titleScore < minScore) continue

            var total = titleScore
            if (item.year != null && candidate.year != null) {
                if (abs(item.year - candidate.year) <= 1) total += 0.06 else total -= 0.08
            }
            if (item.expectedEpisodeCount != null && candidate.episodeCount != null &&
                item.expectedEpisodeCount == candidate.episodeCount
            ) {
                total += 0.08
            }
            if (item.expectedDurationSeconds != null && candidate.durationSeconds != null &&
                abs(item.expectedDurationSeconds - candidate.durationSeconds) <= 90
            ) {
                total += 0.08
            }

            if (total > bestScore) {
                bestScore = total
                bestValue = candidate.value
            }
        }
        return bestValue
    }

    private fun levenshtein(s: String, t: String): Int {
        if (s == t) return 0
        if (s.isEmpty()) return t.length
        if (t.isEmpty()) return s.length
        var prev = IntArray(t.length + 1) { it }
        var curr = IntArray(t.length + 1)
        for (i in s.indices) {
            curr[0] = i + 1
            for (j in t.indices) {
                val cost = if (s[i] == t[j]) 0 else 1
                curr[j + 1] = min(min(curr[j] + 1, prev[j + 1] + 1), prev[j] + cost)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[t.length]
    }
}
