# Implementation Plan: vii Core Platform (Track 1)

## Phase 1: Repository Foundation, Android Scaffold & ViiTheme Design System
- [ ] Task: Create root GPL-3.0 LICENSE, .gitignore, README.md, and Gradle Kotlin DSL Android project scaffold (`settings.gradle.kts`, `gradle/libs.versions.toml`, `build.gradle.kts`, `app/build.gradle.kts`, `AndroidManifest.xml`, ProGuard rules)
- [ ] Task: Bundle Fraunces & Manrope font resources, monochrome sakura vector drawable, TV banner drawable, and implement shared `ViiTheme` tokens (colors, Phone & TV typography scales, 8dp spacing, radii, reduced-motion helper)
- [ ] Task: Implement Room database entities, DAOs, salted PIN hasher, and DataStore encrypted/typed preferences (`ViiDatabase`) + unit tests
- [ ] Task: Phase Verification & Checkpoint (Refer to workflow.md)

## Phase 2: Unified Metadata Brain, Pre-Enabled Open Providers & Pluggable Addon Engine
- [ ] Task: Implement metadata repositories (AniList GraphQL, Cinemeta default, optional TMDB v3 upgrade, Fribb cross-ID mapper, AniSkip & IntroDB skip-time client) + unit tests
- [ ] Task: Implement open provider contracts (Stremio Addon Protocol v3 + `vii` HTTP JSON spec), pre-enabled open providers (Internet Archive, Blender/CC open films), and Jellyfin/Emby/Local connector + unit tests
- [ ] Task: Implement embedded loopback Ktor local HTTP proxy (session auth, SSRF guard, custom headers, HLS `.m3u8` manifest rewriting) and 24/7 Smart Auto-Play + Silent Failover health ranker + unit tests
- [ ] Task: Phase Verification & Checkpoint (Refer to workflow.md)

## Phase 3: Built-in Media3 ExoPlayer, ASS/SSA Subtitles & Phone Offline Downloads
- [ ] Task: Implement built-in ASS/SSA & SRT subtitle parser, delay/styling engine, external Stremio subtitle resolver, and Compose Canvas styled subtitle overlay + unit tests
- [ ] Task: Implement Media3 ExoPlayer controller (`ContentFrame`, custom headers via local proxy, silent failover hook, auto-next countdown, Skip Intro/Outro, playback speed, zoom, audio/subtitle/source sheets, PiP, Phone gestures & TV D-pad controls)
- [ ] Task: Implement Phone Offline Downloads (`ViiDownloadService`, Media3 `DownloadManager`, Wi-Fi-only constraints, quality picker, subtitle bundling, optional auto-delete watched) + unit tests
- [ ] Task: Phase Verification & Checkpoint (Refer to workflow.md)

## Phase 4: Phone & Smart TV UI, Multi-Profile, Trackers & LAN QR Sync
- [ ] Task: Implement shared UI components (Sakura loading/empty states, skeletons, 16:9 Continue Watching cards, 2:3 10dp poster cards, Hero stage, Error/Offline states) and dual Phone BottomNav + TV Expandable Left Rail navigation shells
- [ ] Task: Implement Home (Anime / Movies & Series toggle, debounced TV hero sync, per-row focus memory & exact Back restoration), Details (seasons, episodes, similar), Search (filters, recents, TV voice input), My List, and Settings screens
- [ ] Task: Implement Multi-Profile manager (optional PIN), AniList/Trakt OAuth sync, LAN QR/6-digit Phone-to-TV sync (Ktor LAN server + constant-time pairing token), and GitHub Releases update checker + unit tests
- [ ] Task: Phase Verification & Checkpoint (Refer to workflow.md)

## Phase 5: Optional 1-Click Vercel Cloud (`cloud/`), `vii-provider-sdk`, Docs & GitHub Actions CI
- [ ] Task: Implement `cloud/` TypeScript/Hono serverless package (Vercel adapter, SSRF-guarded remote proxy, addon health probe, optional sync endpoint, `secureHeaders`, rate limiting) + comprehensive Vitest test suite (run & verify locally)
- [ ] Task: Implement `cloud/sdk-template/` (`vii-provider-sdk` 1-click Vercel provider starter) and `docs/provider-spec.md` + `docs/architecture.md`
- [ ] Task: Create `.github/workflows/ci.yml` (Android unit tests, lint, universal + ABI-split APK builds, Release publishing, and `cloud/` CI checks)
- [ ] Task: Run full Security / Sharp Edges audit & CodeRabbit review, fix any findings, and record final Track 1 checkpoint
