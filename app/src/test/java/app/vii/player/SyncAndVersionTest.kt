package app.vii.player

import app.vii.player.sync.LanSyncCoordinator
import app.vii.player.sync.TrackerAndUpdateClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncAndVersionTest {

    @Test
    fun parsesValidQrPairingPayloadsAndRejectsInvalidOnes() {
        assertEquals(
            "192.168.1.42:41234" to "048291",
            LanSyncCoordinator.parseQrPayload("vii-pair://192.168.1.42:41234/048291"),
        )
        assertNull(LanSyncCoordinator.parseQrPayload("http://192.168.1.42:41234/048291"))
        assertNull(LanSyncCoordinator.parseQrPayload("vii-pair://192.168.1.42:41234/123"))
        assertNull(LanSyncCoordinator.parseQrPayload("vii-pair://192.168.1.42:41234/abcdef"))
    }

    @Test
    fun comparesSemanticVersionsCorrectly() {
        assertTrue(TrackerAndUpdateClient.isNewerSemver("v0.2.0", "0.1.0"))
        assertTrue(TrackerAndUpdateClient.isNewerSemver("1.0.0", "0.9.9"))
        assertFalse(TrackerAndUpdateClient.isNewerSemver("v0.1.0", "0.1.0"))
        assertFalse(TrackerAndUpdateClient.isNewerSemver("0.1.0", "0.2.0"))
    }
}
