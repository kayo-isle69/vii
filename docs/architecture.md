# vii Architecture Overview

## 1. High-Level System Design

`vii` is designed to work **100% standalone inside a single Android APK** (Phone + Android TV / Google TV), with zero external server installation required:

```
┌─────────────────────────────────────────────────────────────────────────┐
│                           vii Android APK                               │
│  ┌──────────────────────┐   ┌────────────────────────────────────────┐  │
│  │ Phone UI (Material 3)│   │ Smart TV UI (Compose TV / D-pad Rail) │  │
│  └──────────┬───────────┘   └───────────────────┬────────────────────┘  │
│             └─────────────────┬─────────────────┘                       │
│                               ▼                                         │
│                      ViiViewModel + ViiTheme                            │
│        ┌──────────────────────┼──────────────────────┐                  │
│        ▼                      ▼                      ▼                  │
│ Metadata Brain       Provider & Failover      Built-in Media3 Player    │
│ • AniList GraphQL    • Open Cinema / Archive  • ContentFrame (ExoPlayer)│
│ • Cinemeta / TMDB    • Jellyfin / Emby        • AssSubtitleEngine       │
│ • Fribb Cross-ID     • Stremio v3 / vii-v1    • AniSkip / IntroDB       │
│                      • FailoverEngine (EMA)   • DownloadManager (Phone) │
│                               │                                         │
│        ┌──────────────────────┴──────────────────────┐                  │
│        ▼                                             ▼                  │
│ LocalStreamProxy (127.0.0.1)                 LanSyncCoordinator         │
│ • Session token + SSRF guard                 • 6-digit / QR Wi-Fi pair  │
│ • HLS .m3u8 manifest rewrite                 • Constant-time verify     │
│        └──────────────────────┬──────────────────────┘                  │
│                               ▼                                         │
│               Room SQLite (ViiDatabase) + DataStore                     │
└─────────────────────────────────────────────────────────────────────────┘
                                │ (Optional)
                                ▼
             cloud/ (1-Click Vercel Hono Serverless Companion)
             • /api/health  • /api/probe (SSRF-guarded)  • /api/sync
```

## 2. Security Boundaries

1. **No Hardcoded Secrets:** `BuildConfig.DEFAULT_TMDB_TOKEN` defaults to `""` and is only optionally injected via CI Secrets or Settings.
2. **Cleartext Traffic Policy:** `network_security_config.xml` enforces HTTPS by default for public traffic and restricts cleartext to `127.0.0.1` / `localhost`.
3. **SSRF Defense:** Both `SecurityUtils.isSafeOutboundUrl` (Android) and `isSafePublicUrl` (`cloud/`) block loopback, RFC1918, link-local, CGNAT, and cloud metadata (`169.254.169.254`) ranges; user-registered Jellyfin servers require explicit configuration.
4. **Authentication Primitives:** Profile PINs use unique 16-byte random salts + 10,000-round SHA-256 stretching + constant-time `MessageDigest.isEqual`. LAN pairing codes use 6-digit `SecureRandom` values with a 5-minute TTL and constant-time comparison.
5. **Cloud Hardening:** Hono `secureHeaders()`, per-IP rate limiting, 256 KB payload cap, `redirect: "error"` on outbound probes, and `crypto.timingSafeEqual` on sync tokens.
