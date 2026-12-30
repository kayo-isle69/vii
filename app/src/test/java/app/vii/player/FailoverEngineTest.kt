package app.vii.player

import app.vii.player.data.local.ProviderHealthEntity
import app.vii.player.data.model.AudioPreference
import app.vii.player.data.model.StreamSource
import app.vii.player.data.provider.FailoverEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FailoverEngineTest {

    private val engine = FailoverEngine(healthDao = null)

    @Test
    fun healthyPreferredSubStreamBeatsCooledDownProvider() {
        val now = 1_000_000L
        val broken = StreamSource(
            id = "s1",
            providerId = "p-broken",
            providerName = "Broken",
            title = "1080p SUB",
            url = "https://example.com/1.m3u8",
            qualityHeight = 1080,
            isDub = false,
        )
        val healthySub = StreamSource(
            id = "s2",
            providerId = "p-healthy",
            providerName = "Healthy",
            title = "1080p SUB",
            url = "https://example.com/2.m3u8",
            qualityHeight = 1080,
            isDub = false,
        )
        val healthyDub = StreamSource(
            id = "s3",
            providerId = "p-healthy",
            providerName = "Healthy",
            title = "1080p DUB",
            url = "https://example.com/3.m3u8",
            qualityHeight = 1080,
            isDub = true,
        )

        val health = mapOf(
            "p-broken" to ProviderHealthEntity(
                providerId = "p-broken",
                successCount = 1,
                failureCount = 5,
                emaLatencyMs = 1500.0,
                consecutiveFailures = 3,
                cooldownUntilEpochMs = now + 60_000L,
            ),
            "p-healthy" to ProviderHealthEntity(
                providerId = "p-healthy",
                successCount = 20,
                failureCount = 0,
                emaLatencyMs = 180.0,
            ),
        )

        val ranked = engine.rankStreams(
            sources = listOf(broken, healthyDub, healthySub),
            healthMap = health,
            preferredAudio = AudioPreference.SUB,
            preferredQualityHeight = 1080,
            nowEpochMs = now,
        )

        assertEquals(listOf("s2", "s3", "s1"), ranked.map { it.id })
        assertEquals("s3", engine.nextFallback(ranked, failedIds = setOf("s2"))?.id)
        assertNull(engine.nextFallback(ranked, failedIds = setOf("s1", "s2", "s3")))
    }
}
