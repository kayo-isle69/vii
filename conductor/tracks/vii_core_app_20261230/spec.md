# Specification: vii Core Platform (Track 1)

## Overview

Build the complete, verifiable v1 foundation of **`vii`** (GPL-3.0): a native Kotlin + Jetpack Compose Android Phone and Android TV / Google TV streaming application with zero-setup built-in open providers, pluggable Stremio v3 / `vii` HTTP addons, an embedded Ktor local proxy + 24/7 failover engine, full in-app Media3/ExoPlayer playback with ASS/SSA subtitles and offline Phone downloads, multi-profile Room storage, LAN QR Phone-to-TV sync, an optional 1-click Vercel TypeScript/Hono cloud & `vii-provider-sdk` package, and GitHub Actions APK CI.

## Functional Requirements

1. **Design System (`ViiTheme`) & Typography**
   - Strict 5-color palette: `#16131F` (canvas / on-accent), `#4A3F4B` (surface), `#F0D9E4` (primary ink / Play CTA / 3dp TV focus ring), `#C1A0AC` (secondary ink / active tabs / progress & seek bars), `#806C79` (dividers / disabled / decorative only). Zero other accents (no red).
   - Bundled **Fraunces** (titles/headings) and **Manrope** (body/UI) fonts with distinct Phone and 3-meter TV typography scales, 8dp spacing grid, left-aligned content, 10dp poster radius.
   - Subtle **sakura petal** vector used exclusively in loading indicators and empty states (no constant background motion). Zero live blur or heavy shadows; 150–200ms animations respecting reduced motion.
   - Dedicated loading skeletons, offline, error, and empty states that explain what happened and the next action.

2. **Unified Metadata & Discovery**
   - Top two-way switch: **Anime** (AniList GraphQL, keyless) and **Movies & Series** (Cinemeta keyless default, upgradable to full TMDB v3 via Settings token or CI BuildConfig secret).
   - Unified cross-ID mapping (`Fribb/anime-lists` + Room cache) mapping AniList <-> MAL <-> IMDB <-> TMDB.
   - Home screen: Full-width hero backdrop fading into `#16131F` (title, year, genres, 2-line synopsis, Play + Add to My List), Continue Watching rail (16:9 cards, thin `#C1A0AC` progress bar, episode #), Trending, New Episodes, My List, and Genre rails (2:3 posters, 10dp corners).
   - Details screen: Backdrop, Play/Resume, synopsis, season selector, episode list with thumbnails & watched indicator, Similar Titles rail.
   - Search screen: Debounced search, recent searches, Anime/Movie/Series type & genre filters, native TV voice input.

3. **Phone & Android TV Ergonomics**
   - **Phone:** Bottom nav (Home, Search, My List, Settings), portrait layouts, >=48dp touch targets, long-press `#4A3F4B` bottom sheet for quick actions.
   - **Smart TV:** Collapsed left rail expanding on focus (same 4 items), 48dp horizontal / 27dp vertical overscan safe margins, D-pad native focus (`1.08x` scale + `3dp #F0D9E4` ring + title reveal), debounced hero update on focus, per-row focus memory, exact Back focus restoration.

4. **Open Provider Engine, Embedded Proxy & 24/7 Failover**
   - **Pre-enabled Legal/Open Providers:** Internet Archive (`archive.org`), Blender/Creative Commons open films catalog, built-in Jellyfin / Emby / Local Storage connector.
   - **Pluggable External Addons:** Stremio Addon Protocol v3 (`manifest.json`, `/catalog`, `/meta`, `/stream`, `/subtitles`) + `vii` HTTP JSON Provider Spec; 1-tap addon install & toggle.
   - **Embedded Loopback Ktor Proxy (`127.0.0.1`):** Session-authenticated loopback proxy supporting custom `Referer`/`Origin`/`User-Agent` headers, HLS `.m3u8` manifest rewriting, strict SSRF protection blocking private/link-local/metadata IP ranges (except explicit user-configured local Jellyfin/Emby hosts), and HTTP/HTTPS-only URL scheme validation.
   - **24/7 Smart Auto-Play + Silent Failover:** Ranks candidate streams by live health score (exponential moving average of success/latency), resolution, and remembered Sub/Dub preference; silently fails over on HTTP error, timeout, or playback stall; exposes quick **Switch Source** drawer in player.

5. **Built-in Media3 / ExoPlayer & Viewing Features (All In-APK)**
   - Plays HLS (`.m3u8`), MPEG-DASH (`.mpd`) with custom headers, and progressive MP4/MKV.
   - Minimal dark gradient overlay, `#C1A0AC` seek bar, `-10s` / `+10s`, Next Episode + auto-next countdown, Skip Intro/Outro (AniSkip + IntroDB), playback speed (`0.5x`–`2.0x`), aspect ratio/zoom modes, audio track switcher, Picture-in-Picture (PiP), Phone touch gestures (brightness, volume, double-tap seek), full TV D-pad control.
   - Built-in **ASS/SSA** subtitle parser & styled Compose overlay + external subtitle addons + manual `.srt`/`.ass` picker + subtitle timing delay (`+/- ms`), size, font, and color customization.
   - **Offline Downloads (Phone):** Media3 `DownloadManager` + foreground `DownloadService` (HLS/DASH/MP4, pause/resume, quality picker, Wi-Fi-only toggle, bundled subtitles, optional auto-delete after watching).

6. **Multi-Profile, Trackers, LAN QR Sync & Updater**
   - Room DB local profiles (name, monochrome avatar, optional salted SHA-256 PIN) with independent Continue Watching, My List, playback preferences, and AniList/Trakt OAuth tokens; shared Addons & App Settings.
   - **LAN Phone-to-TV Sync:** Opt-in ephemeral Ktor LAN endpoint paired via 6-digit code / QR payload with constant-time token verification to beam addons, profiles, and watch history from Phone to TV.
   - In-app GitHub Releases update checker (non-intrusive banner in Settings).

7. **Optional 1-Click Vercel Cloud (`cloud/`), `vii-provider-sdk`, Docs & CI**
   - `cloud/`: TypeScript + Hono serverless app ready for 1-click Vercel deployment (health check, optional cross-network sync store, safe SSRF-guarded remote proxy, strict `secureHeaders()` + rate limiting) + runnable Vitest suite.
   - `cloud/sdk-template/`: Minimal `vii-provider-sdk` Vercel starter template.
   - `docs/`: Open Provider & Addon Spec (`provider-spec.md`) and Architecture guide.
   - `.github/workflows/ci.yml`: Automated Android unit tests, lint, universal + ABI-split APK builds, and `cloud/` TypeScript + Vitest verification.

## Out of Scope for Track 1

- Showcase Landing Page (`web/` — deferred to Track 2 after app testing, per user instructions).
- Founder Suite Pitch Plan & 3x3 Social Launch Posts (`docs/marketing/` — Track 2 / Launch phase).
- Hardcoded piracy scrapers or torrent/P2P engines (explicitly excluded).

## Acceptance Criteria

- All Kotlin/Compose Android source files, Gradle Kotlin DSL config, version catalog, manifests, bundled font setup, and unit tests are complete, cleanly structured, and verified against Context7 APIs and GitHub Actions CI config.
- `cloud/` (Hono + `vii-provider-sdk`) compiles with `tsc --noEmit` and passes 100% of Vitest unit/integration tests locally.
- Security & Sharp Edges review confirms zero hardcoded secrets, strict SSRF/URL validation on local & cloud proxies, constant-time pairing/PIN validation, and clean GPL-3.0 licensing.
