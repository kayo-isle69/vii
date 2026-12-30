package app.vii.player.data.local

import java.net.InetAddress
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Security primitives for PIN storage, pairing tokens, and URL/SSRF validation.
 */
object SecurityUtils {
    private val secureRandom = SecureRandom()
    private val allowedSchemes = setOf("https", "http")

    // Headers that callers/providers are never allowed to override on proxied requests.
    private val forbiddenProxyHeaders = setOf(
        "host",
        "authorization",
        "cookie",
        "proxy-authorization",
        "x-forwarded-for",
        "x-real-ip",
        "connection",
        "transfer-encoding",
        "content-length",
    )

    fun hashPin(pin: String): String {
        require(pin.length in 4..8 && pin.all { it.isDigit() }) {
            "PIN must be 4 to 8 digits"
        }
        val salt = ByteArray(16).also(secureRandom::nextBytes)
        val digest = derivePinHash(pin, salt)
        val enc = Base64.getEncoder()
        return "${enc.encodeToString(salt)}:${enc.encodeToString(digest)}"
    }

    fun verifyPin(pin: String, storedHash: String): Boolean {
        val parts = storedHash.split(":")
        if (parts.size != 2) return false
        val dec = Base64.getDecoder()
        val salt = runCatching { dec.decode(parts[0]) }.getOrNull() ?: return false
        val expected = runCatching { dec.decode(parts[1]) }.getOrNull() ?: return false
        val actual = derivePinHash(pin, salt)
        return MessageDigest.isEqual(actual, expected)
    }

    private fun derivePinHash(pin: String, salt: ByteArray): ByteArray {
        var current = MessageDigest.getInstance("SHA-256").run {
            update(salt)
            update(pin.toByteArray(Charsets.UTF_8))
            digest()
        }
        // Key stretching (10,000 rounds) keeps PIN checks fast on TV while resisting brute force.
        val md = MessageDigest.getInstance("SHA-256")
        repeat(10_000) {
            md.reset()
            md.update(salt)
            md.update(current)
            current = md.digest()
        }
        return current
    }

    fun generateSessionToken(byteLength: Int = 24): String {
        val bytes = ByteArray(byteLength).also(secureRandom::nextBytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun generatePairingCode(): String {
        val code = secureRandom.nextInt(1_000_000)
        return code.toString().padStart(6, '0')
    }

    fun constantTimeEquals(a: String?, b: String?): Boolean {
        if (a == null || b == null) return false
        return MessageDigest.isEqual(
            a.toByteArray(Charsets.UTF_8),
            b.toByteArray(Charsets.UTF_8),
        )
    }

    fun sanitizeProxyHeaders(raw: Map<String, String>): Map<String, String> =
        raw.entries
            .filter { (key, value) ->
                val lower = key.trim().lowercase()
                lower.isNotEmpty() &&
                    lower !in forbiddenProxyHeaders &&
                    !key.contains('\r') && !key.contains('\n') &&
                    !value.contains('\r') && !value.contains('\n')
            }
            .associate { (k, v) -> k.trim() to v.trim() }

    /**
     * Validates that a stream or addon URL uses HTTP/HTTPS and does not target
     * loopback, link-local, multicast, or private RFC1918 addresses unless
     * explicitly listed in [allowedPrivateHosts] (e.g., user-configured Jellyfin).
     */
    fun isSafeOutboundUrl(
        rawUrl: String,
        allowedPrivateHosts: Set<String> = emptySet(),
        requireHttps: Boolean = false,
    ): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (requireHttps && scheme != "https") return false
        if (scheme !in allowedSchemes) return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        if (host.isEmpty()) return false
        if (host in allowedPrivateHosts.map { it.lowercase() }) return true
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) return false

        val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull() ?: return false
        if (addresses.isEmpty()) return false
        return addresses.none { addr -> isRestrictedAddress(addr) }
    }

    internal fun isRestrictedAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress ||
            addr.isLoopbackAddress ||
            addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress ||
            addr.isMulticastAddress
        ) {
            return true
        }
        val bytes = addr.address
        // Carrier-grade NAT 100.64.0.0/10 and cloud metadata 169.254.0.0/16
        if (bytes.size == 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 100 && b1 in 64..127) return true
            if (b0 == 169 && b1 == 254) return true
            if (b0 == 0) return true
        }
        // IPv6 Unique Local fc00::/7
        if (bytes.size == 16) {
            val b0 = bytes[0].toInt() and 0xFF
            if ((b0 and 0xFE) == 0xFC) return true
        }
        return false
    }
}
