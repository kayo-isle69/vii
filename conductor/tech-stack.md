# Technology Stack: vii

## 1. Android Phone & Smart TV Application (`app/`)

- **Language:** Kotlin 2.1.x (Coroutines, Flow, Kotlinx Serialization)
- **Build System:** Gradle 8.11+ (Kotlin DSL `build.gradle.kts`, Version Catalog `gradle/libs.versions.toml`), compiled via GitHub Actions CI (`ubuntu-latest` with Android SDK 35 + JDK 21) into universal & ABI-split (`arm64-v8a`, `armeabi-v7a`) APKs.
- **Android Target:** `minSdk = 26` (Android 8.0 Oreo), `compileSdk = 35`, `targetSdk = 35`; dual `LAUNCHER` + `LEANBACK_LAUNCHER` manifest declarations with `android.software.leanback` (`required="false"`).
- **UI Framework:**
  - **Phone:** Jetpack Compose BOM + Material 3 (`androidx.compose.material3`) + Navigation Compose.
  - **Smart TV:** Compose for TV (`androidx.tv:tv-material`, `androidx.tv:tv-foundation`) sharing the exact same `ViiTheme` tokens, ViewModels, and domain layer.
  - **Typography:** Bundled TTF/OTF assets for **Fraunces** and **Manrope** in `res/font/`.
  - **Images:** Coil 3 (`coil-compose`, `coil-network-ktor3`) with display-size downsampling and disk/memory LRU cache.
- **Media Playback & Downloads (All In-APK):**
  - **AndroidX Media3 (`1.5.x`):** `media3-exoplayer`, `media3-exoplayer-hls`, `media3-exoplayer-dash`, `media3-datasource`, `media3-ui`, `media3-session` (MediaSession + PiP + background download `DownloadService`).
  - **Custom HTTP Headers:** `DefaultHttpDataSource.Factory` + embedded Ktor local proxy for HLS/DASH playlist header propagation & rewriting.
  - **Anime ASS/SSA Subtitles:** Built-in in-app ASS/SSA parser & Compose Canvas/Cue styled overlay renderer supporting font styling, alignment, colors, margins, and `+/- ms` timing offset (zero external player apps).
  - **Offline Downloads (Phone):** Media3 `DownloadManager` + foreground `DownloadService` + Room download metadata table (pause/resume, quality picker, Wi-Fi-only `Requirements`, bundled subtitles, optional auto-delete after watched).
- **Networking, Embedded Proxy & LAN Sync:**
  - **Ktor 3.x (CIO engine):**
    - `ktor-client-cio` + `ktor-client-content-negotiation` + `ktor-serialization-kotlinx-json` for metadata, providers, AniSkip/IntroDB, AniList/Trakt OAuth, and GitHub Releases update checks.
    - `ktor-server-cio` embedded inside the APK:
      1. Loopback-only (`127.0.0.1`) local stream proxy (ephemeral port, per-session bearer token, strict SSRF/private-IP guard on upstream targets, custom headers, HLS manifest rewriting).
      2. Opt-in LAN sync server (ephemeral 6-digit pairing code + QR payload via ZXing core, time-limited session token) to beam addons, profiles, and watch state from Phone to TV on the same Wi-Fi.
- **Local Persistence:**
  - **Room (SQLite)** with KSP: Profiles (name, avatar, salted/hashed optional PIN), WatchProgress (Continue Watching), MyList, AddonConfigs, ProviderHealthMetrics, DownloadRecords, SearchHistory, CrossIdCache.
  - **DataStore Preferences** (encrypted sensitive tokens via Android Keystore / Tink where applicable): TMDB key, AniList/Trakt OAuth tokens, playback defaults (sub/dub, quality, subtitle style, Wi-Fi-only downloads).
- **Metadata & Skip Providers:**
  - **AniList GraphQL API** (keyless anime metadata & OAuth sync)
  - **Cinemeta** (`v3-cinemeta.strem.io`, keyless default movies/series metadata)
  - **TMDB v3 API** (optional user token or CI build secret upgrade)
  - **Fribb/anime-lists** (cached JSON cross-ID map: AniList <-> MAL <-> IMDB <-> TMDB)
  - **AniSkip API** & **IntroDB** (intro/outro timestamps)
- **Built-in Open/Legal Providers:**
  - Internet Archive (`archive.org`) public-domain movies, series & classic anime
  - Blender / Creative Commons open films catalog
  - Built-in Jellyfin / Emby / Local Storage connector
  - Universal Stremio Addon Protocol v3 + `vii` HTTP JSON Provider client

## 2. Optional 1-Click Cloud & Provider SDK (`cloud/`)

- **Runtime & Framework:** TypeScript (strict mode) + **Hono 4.x** (`@hono/node-server` for local testing + `hono/vercel` adapter for 1-click Vercel deployment).
- **Capabilities:** Optional cross-network profile/addon sync endpoint, stateless remote addon health-check & stream-proxy helper (with strict SSRF allowlist & rate limiting), and a standalone `vii-provider-sdk` template for community providers.
- **Testing:** Vitest + Hono `app.request()` integration tests.

## 3. Showcase Landing Page (`web/` — Phase 5)

- **Stack:** TypeScript + modern static/SSR web framework (Next.js or Astro — selected at Phase 5 for fastest load speed & zero JS bloat) deployed with forced HTTPS, HSTS, strict CSP, `sitemap.xml`, `robots.txt`, compressed WebP/AVIF assets, and Playwright / Chrome DevTools visual QA.

## 4. Security, Quality & Verification Stack

- **Live API Verification:** Context7 MCP (`androidx.media`, `ktor`, `hono`, `compose`).
- **Lean Engineering:** Ponytail mode (minimum complete code, zero unnecessary wrappers, YAGNI discipline).
- **Automated Review & Security:** CodeRabbit (`coderabbit-review`, `coderabbit-secure`), Sharp Edges security audit (SSRF protection on local/cloud proxies, no secrets in frontend/APK defaults, constant-time PIN/pairing token checks, strict URL scheme validation), and GitHub Actions CI (`./gradlew testDebugUnitTest lintDebug assembleUniversalDebug` + `npm test`).
