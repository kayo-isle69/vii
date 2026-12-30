# Product Definition: vii

## Vision

**vii** is a free, open-source (GPL-3.0) anime and live-action movies/series streaming application built natively for **Android Phone** and **Android TV / Google TV**, designed to feel like a lantern-lit Japanese street at night under cherry blossoms — calm, deliberate, and focused on posters and video.

It blends **Crunchyroll's** anime-first discovery (simulcast/new episodes, season/cour clarity, sub/dub memory, AniList sync, AniSkip) with **Netflix's** calm cinematic browsing and instant playback experience (full-bleed hero, 16:9 Continue Watching rail, instant Resume, auto-next countdown, multi-profile TV switcher), engineered for 24/7 on-demand reliability without requiring any external server setup.

## Target Users

- **Everyday Phone & Living-Room Viewers:** People who want one calm, fast, ad-free open-source app on both their Android phone and Android TV / Google TV box, with zero server setup.
- **Anime & Live-Action Enthusiasts:** Viewers who need clean AniList metadata, styled ASS/SSA anime subtitles, Skip Intro/Outro, and unified movie/series catalogs in one place.
- **Self-Hosters & Power Users:** People who want to connect Jellyfin/Emby/local media or plug in Stremio-compatible HTTP addons and custom `vii` JSON providers, syncing their entire setup from Phone to Smart TV in one tap.

## Core Capabilities

### 1. Zero-Setup Out-of-the-Box + Open Pluggable Providers
- Ships pre-enabled with working, legal, open-access providers (**Internet Archive** public-domain movies/series/classic anime, **Blender / Creative Commons** open films) and a built-in **Jellyfin / Emby / Local Storage** connector so playback works immediately on first launch.
- Full support for the **Stremio Addon Protocol v3** and the **`vii` HTTP JSON Provider Spec**, plus a **`vii-provider-sdk`** 1-click Vercel template so anyone can plug in or write their own external providers.
- Core repository ships zero hardcoded piracy scrapers or copyrighted streams.

### 2. 24/7 On-Demand Reliability & Failover Engine
- **Smart Auto-Play + Silent Failover:** Ranks candidate streams across all active providers by live health score, latency, resolution, and preferred audio/sub-vs-dub setting.
- Automatically fails over to the next healthy stream on HTTP error, timeout, or playback stall, with an in-player **Switch Source** drawer.
- **Embedded Local HTTP Proxy (Ktor CIO):** Runs directly inside the Android APK (`127.0.0.1`), injecting custom `Referer` / `Origin` / `User-Agent` headers, rewriting HLS/DASH manifests when needed, and keeping all logic self-contained with zero external server app.

### 3. Unified Metadata Brain (Zero-Config + Upgradable)
- **Anime:** Keyless **AniList GraphQL** metadata (seasons, cours, airing schedules, relations, genres).
- **Movies & Series:** Keyless **Cinemeta** default, seamlessly upgradable to full **TMDB** cast/trailers/recommendations when a user provides a free TMDB API Read Access Token in Settings (or via GitHub Actions build secrets).
- **Cross-ID Mapping:** Unified mapping across AniList, MAL, IMDB, and TMDB (`Fribb/anime-lists` + local Room cache).

### 4. Built-in Media3 / ExoPlayer Experience (All In-APK)
- Supports HLS (`.m3u8`), MPEG-DASH (`.mpd`) with custom headers, direct progressive MP4/MKV, external subtitle addons (Stremio subtitle protocol), and local `.srt`/`.ass` file loading.
- Built-in **ASS/SSA** anime subtitle styling renderer + subtitle customization (timing delay `+/- ms`, size, font, color).
- Auto-next episode countdown, **Skip Intro/Outro** (AniSkip + IntroDB), remembered Sub/Dub & quality preferences, playback speed, aspect ratio/zoom, audio track switcher, Picture-in-Picture (PiP), Phone touch gestures (brightness, volume, double-tap seek), and full TV D-pad controls.
- **Offline Downloads (Phone):** Media3 `DownloadManager` + `DownloadService` for HLS/DASH/MP4 with pause/resume, quality picker, Wi-Fi-only toggle, bundled subtitles, and optional auto-delete after watching.

### 5. Multi-Profile & Effortless Phone <-> Smart TV Sync
- Local Room DB profiles (name, monochrome avatar, optional PIN) with separate Continue Watching, My List, preferences, and optional per-profile **AniList / Trakt** OAuth sync; shared Addons and App Settings.
- **LAN Phone-to-TV Sync (QR / 6-digit pairing):** Add providers and configure settings on Phone, then beam the full configuration & profile state to your Smart TV over Wi-Fi in one tap.
- **Optional 1-Click Cloud (`cloud/`):** TypeScript/Hono serverless package ready for Vercel/Cloudflare deployment for cross-network sync and remote health checks.

## Delivery Roadmap

1. **Track 1 — Android Foundation, Design System & Metadata Core (`app/`):** Gradle Kotlin project, shared Phone+TV theme tokens, bundled Fraunces & Manrope fonts, Room DB, AniList + Cinemeta + TMDB + Fribb ID mapper, core Phone & TV navigation shells.
2. **Track 2 — Open Provider Engine, Embedded Ktor Proxy, 24/7 Failover & ExoPlayer (`app/`):** Pre-enabled open providers (Internet Archive, Blender/CC, Jellyfin/local), Stremio v3 + `vii` provider client, embedded Ktor local proxy, health-ranked failover engine, full in-app Media3 ExoPlayer + ASS/SSA subtitles + AniSkip/IntroDB.
3. **Track 3 — Smart TV Polish, Offline Downloads, Multi-Profile, LAN QR Sync & CI (`app/`, `.github/`):** Full TV D-pad focus choreography, voice search, Media3 Phone downloads, multi-profile + AniList/Trakt sync, LAN QR/6-digit sync, in-app GitHub Releases updater, GitHub Actions universal + ABI-split APK workflow.
4. **Track 4 — Optional 1-Click Vercel Cloud & `vii-provider-sdk` (`cloud/`, `docs/`):** TypeScript/Hono Vercel proxy/sync package, `vii-provider-sdk` template, full open provider specification.
5. **Track 5 — Showcase Landing Page (`web/`, after app testing):** Production web showcase adhering strictly to `DESIGN.md` (Linear spacing rhythm + `vii` tokens) and the complete 45-point security, SEO, legal, accessibility, and design checklist.
6. **Track 6 — Launch & Growth Kit (`docs/marketing/`):** Founder Suite pitch plan + 3 multi-page (3 slides each) launch posts for Facebook and Instagram with hooks and context.
