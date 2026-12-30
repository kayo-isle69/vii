package app.vii.player

import app.vii.player.data.local.SecurityUtils
import java.net.InetAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityUtilsTest {

    @Test
    fun pinHashingUsesUniqueSaltAndVerifiesCorrectly() {
        val hashA = SecurityUtils.hashPin("4829")
        val hashB = SecurityUtils.hashPin("4829")
        assertNotEquals(hashA, hashB)
        assertTrue(SecurityUtils.verifyPin("4829", hashA))
        assertFalse(SecurityUtils.verifyPin("0000", hashA))
        assertFalse(SecurityUtils.verifyPin("4829", "malformed"))
    }

    @Test
    fun pairingCodeIsAlwaysSixDigits() {
        repeat(50) {
            val code = SecurityUtils.generatePairingCode()
            assertEquals(6, code.length)
            assertTrue(code.all { it.isDigit() })
        }
    }

    @Test
    fun sanitizeProxyHeadersDropsSensitiveAndCrlfHeaders() {
        val cleaned = SecurityUtils.sanitizeProxyHeaders(
            mapOf(
                "Authorization" to "Bearer secret",
                "Cookie" to "sid=123",
                "Host" to "evil.example",
                "User-Agent" to "vii/0.1",
                "X-Bad\r\nHeader" to "nope",
                "Accept" to "*/*",
            ),
        )
        assertEquals(mapOf("User-Agent" to "vii/0.1", "Accept" to "*/*"), cleaned)
    }

    @Test
    fun restrictedIpRangesAreBlockedBySsrfGuard() {
        assertTrue(SecurityUtils.isRestrictedAddress(InetAddress.getByName("127.0.0.1")))
        assertTrue(SecurityUtils.isRestrictedAddress(InetAddress.getByName("10.0.0.5")))
        assertTrue(SecurityUtils.isRestrictedAddress(InetAddress.getByName("192.168.1.10")))
        assertTrue(SecurityUtils.isRestrictedAddress(InetAddress.getByName("169.254.169.254")))
        assertTrue(SecurityUtils.isRestrictedAddress(InetAddress.getByName("100.64.0.1")))
        assertFalse(SecurityUtils.isRestrictedAddress(InetAddress.getByName("1.1.1.1")))
    }

    @Test
    fun nonHttpSchemesAreRejected() {
        assertFalse(SecurityUtils.isSafeOutboundUrl("file:///etc/passwd"))
        assertFalse(SecurityUtils.isSafeOutboundUrl("javascript:alert(1)"))
        assertFalse(SecurityUtils.isSafeOutboundUrl("http://localhost:8080/secret"))
    }
}
