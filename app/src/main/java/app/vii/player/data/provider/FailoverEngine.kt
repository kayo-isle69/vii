package app.vii.player.data.provider

import app.vii.player.data.local.ProviderHealthDao
import app.vii.player.data.local.ProviderHealthEntity
import app.vii.player.data.model.AudioPreference
import app.vii.player.data.model.StreamSource
import kotlin.math.abs

/**
 * 24/7 Smart Auto-Play & Silent Failover ranking engine.
 * Combines live provider health (success ratio, EMA latency, cooldown backoff)
 * with user preferences (Sub/Dub + target resolution) to pick the best source
 * and fail over seamlessly on error or stall.
 */
class FailoverEngine(private val healthDao: ProviderHealthDao? = null) {

    fun rankStreams(
        sources: List<StreamSource>,
        healthMap: Map<String, ProviderHealthEntity>,
        preferredAudio: AudioPreference,
        preferredQualityHeight: Int,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): List<StreamSource> = sources.sortedByDescending { source ->
        scoreStream(
            source = source,
            health = healthMap[source.providerId],
            preferredAudio = preferredAudio,
            preferredQualityHeight = preferredQualityHeight,
            nowEpochMs = nowEpochMs,
        )
    }

    internal fun scoreStream(
        source: StreamSource,
        health: ProviderHealthEntity?,
        preferredAudio: AudioPreference,
        preferredQualityHeight: Int,
        nowEpochMs: Long,
    ): Double {
        var score = 100.0

        if (health != null) {
            val total = health.successCount + health.failureCount
            val reliability = if (total > 0) {
                (health.successCount + 2.0) / (total + 2.0)
            } else {
                0.85
            }
            score += reliability * 45.0
            score -= (health.emaLatencyMs.coerceIn(0.0, 5000.0) / 100.0)

            // Active cooldown after repeated consecutive failures pushes provider to the bottom.
            if (health.cooldownUntilEpochMs > nowEpochMs) {
                score -= 120.0
            }
            score -= health.consecutiveFailures * 15.0
        } else {
            score += 35.0
        }

        // Audio preference match (Sub vs Dub)
        val audioMatches = when (preferredAudio) {
            AudioPreference.DUB -> source.isDub
            AudioPreference.SUB -> !source.isDub
            AudioPreference.ORIGINAL -> !source.isDub
        }
        if (audioMatches) score += 25.0

        // Prefer closest resolution to user's target without over-penalizing higher quality
        val qualityDelta = abs(source.qualityHeight - preferredQualityHeight)
        score -= (qualityDelta / 120.0).coerceAtMost(20.0)

        return score
    }

    suspend fun recordSuccess(providerId: String, latencyMs: Long, nowEpochMs: Long = System.currentTimeMillis()) {
        val dao = healthDao ?: return
        val current = dao.get(providerId) ?: ProviderHealthEntity(providerId = providerId)
        val nextEma = current.emaLatencyMs * 0.7 + latencyMs.coerceIn(10L, 10_000L) * 0.3
        dao.upsert(
            current.copy(
                successCount = current.successCount + 1,
                emaLatencyMs = nextEma,
                consecutiveFailures = 0,
                cooldownUntilEpochMs = 0L,
                lastCheckedEpochMs = nowEpochMs,
            ),
        )
    }

    suspend fun recordFailure(providerId: String, nowEpochMs: Long = System.currentTimeMillis()) {
        val dao = healthDao ?: return
        val current = dao.get(providerId) ?: ProviderHealthEntity(providerId = providerId)
        val consecutive = current.consecutiveFailures + 1
        // Exponential cooldown: 30s, 2m, 5m, capped at 15m after >= 2 consecutive errors.
        val cooldownMs = when {
            consecutive < 2 -> 0L
            consecutive == 2 -> 30_000L
            consecutive == 3 -> 120_000L
            consecutive == 4 -> 300_000L
            else -> 900_000L
        }
        dao.upsert(
            current.copy(
                failureCount = current.failureCount + 1,
                consecutiveFailures = consecutive,
                cooldownUntilEpochMs = if (cooldownMs > 0L) nowEpochMs + cooldownMs else 0L,
                lastCheckedEpochMs = nowEpochMs,
            ),
        )
    }

    fun nextFallback(ranked: List<StreamSource>, failedIds: Set<String>): StreamSource? =
        ranked.firstOrNull { it.id !in failedIds }
}
