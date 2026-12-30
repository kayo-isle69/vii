# vii

Open-source (**GPL-3.0**) anime and live-action movies/series player for **Android Phone** and **Android TV / Google TV**.

## Highlights

- **Zero-setup playback out of the box:** Pre-enabled legal/open catalogs (Internet Archive public-domain library, Blender/Creative Commons open films) plus a built-in Jellyfin / Emby / Local Storage connector.
- **Open pluggable providers:** Supports the **Stremio Addon Protocol v3** and the **`vii` HTTP JSON Provider Spec**, with a 1-click Vercel **`vii-provider-sdk`** template in [`cloud/sdk-template/`](./cloud/sdk-template/).
- **24/7 on-demand reliability:** Smart Auto-Play + silent multi-provider failover ranked by live health, latency, resolution, and Sub/Dub preference, backed by an embedded loopback Ktor local HTTP adapter.
- **Built-in Media3 / ExoPlayer:** HLS, MPEG-DASH, MP4/MKV, in-app **ASS/SSA** styled anime subtitles, timing offset & styling controls, Skip Intro/Outro (AniSkip + IntroDB), auto-next countdown, PiP, Phone gestures, TV D-pad controls, and Phone offline downloads (`DownloadManager`).
- **Effortless Phone <-> TV sync:** Local multi-profile Room storage, per-profile AniList & Trakt sync, and 1-tap LAN QR / 6-digit Phone-to-TV pairing (plus optional 1-click Vercel cloud package in [`cloud/`](./cloud/)).
- **Calm, dark-first design:** Lantern-lit cherry-blossom 5-token palette (`#16131F`, `#4A3F4B`, `#F0D9E4`, `#C1A0AC`, `#806C79`), bundled **Fraunces** & **Manrope** typography, and purpose-built Android TV D-pad ergonomics.

## Repository Layout

- `app/` — Native Kotlin + Jetpack Compose Android Phone & Android TV application (Min SDK 26).
- `cloud/` — Optional 1-click Vercel TypeScript/Hono serverless sync & health-check companion + `sdk-template/`.
- `docs/` — Open Provider Specification & Architecture guide.
- `DESIGN.md` — Shared visual design system tokens.
- `.github/workflows/` — Automated Android CI (unit tests, lint, universal + ABI-split APK builds) and `cloud/` CI.

## License

Licensed under the [GNU General Public License v3.0](./LICENSE).
