# vii — Founder Pitch & Launch Plan

## 1. One-Line Positioning
**vii** is an open-source (GPL-3.0) Android Phone and Android TV streaming player that works immediately out of the box with open catalogs, renders styled anime ASS/SSA subtitles in-app, and silently fails over across providers without requiring a separate home server.

## 2. The Problem (Jobs-to-Be-Done)
Viewers who watch both anime and live-action movies across their phone and living-room Smart TV face four recurring frustrations:
1. **Fragmented apps:** Anime tools rarely handle live-action series cleanly, while generic media players break on styled `.ass` anime typesetting, multi-audio dubs, and cour numbering.
2. **Broken streams mid-episode:** Single-provider players stall or throw errors when a host goes down instead of switching automatically.
3. **Painful Smart TV setup:** Typing long addon URLs, Jellyfin addresses, and settings with a TV D-pad remote is miserable.
4. **Heavy or bloated interfaces:** Many Android TV apps are stretched phone layouts that lag on budget Google TV and Fire TV sticks.

## 3. The Solution (Product Pillars)
- **Zero-setup first launch + open ecosystem:** Ships pre-enabled with Open Cinema (Creative Commons) and Internet Archive public-domain catalogs plus a built-in Jellyfin/Emby connector, while speaking both **Stremio Addon Protocol v3** and the anime-aware **`vii-v1`** HTTP spec.
- **24/7 on-demand resilience inside one APK:** An embedded loopback Ktor adapter + health/latency-ranked `FailoverEngine` switches dead streams silently with zero separate server app to maintain.
- **Native Phone + 3-meter TV ergonomics:** Built in Kotlin + Jetpack Compose with a strict five-token lantern-lit palette (`#16131F`, `#4A3F4B`, `#F0D9E4`, `#C1A0AC`, `#806C79`), Fraunces + Manrope typography, `1.08x` / `3dp` TV focus ring, per-row focus memory, and 1-tap Wi-Fi Phone-to-TV pairing.
- **Complete built-in Media3 player:** In-app ASS/SSA subtitle renderer + sync offset controls, AniSkip & IntroDB intro skipping, auto-next countdown, PiP, phone gestures, and Wi-Fi-only offline phone downloads.

## 4. Target Audience & Go-To-Market Channels
- **Primary early adopters:** Android TV / Google TV / Nvidia Shield / Fire TV owners, anime viewers using AniList, and self-hosters running Jellyfin/Emby or Stremio HTTP addons.
- **Distribution channels:**
  1. **GitHub Releases + Open-Source Communities:** `r/AndroidTV`, `r/selfhosted`, `r/fossdroid`, `r/anime`, Hacker News ("Show HN"), and Lemmy.
  2. **Visual Carousel Launches (Instagram & Facebook):** Three focused 3-page posts demonstrating the calm TV UI, Phone-to-TV 6-digit sync, and in-app ASS subtitles + silent failover.
  3. **Developer Ecosystem (`vii-provider-sdk`):** 1-click Vercel template in `cloud/sdk-template/` encouraging community-built open providers.

## 5. Sustainability & Open-Source Governance
- **License:** GNU GPL v3.0 — ensures all forks and community improvements remain open.
- **Zero forced monetization:** Free APK, no ads, no tracking, no account wall.
- **Optional sustainability paths:** GitHub Sponsors / Ko-fi donations from power users and self-hosters who appreciate ad-free TV craft, plus optional hosted sync vault infrastructure if demand grows.

## 6. 30-Day Launch Milestones
- **Week 1:** Ship `v0.1.0` universal Phone + Android TV APK on GitHub Releases and launch the live showcase site with direct APK download and feedback form.
- **Week 2:** Publish the 3 launch carousels across Instagram and Facebook; gather real TV hardware feedback (Shield, Chromecast with Google TV, Mi Box, Fire TV).
- **Week 3:** Release `v0.2.0` incorporating top TV D-pad, subtitle font, and provider-directory ergonomics requested by early testers.
- **Week 4:** Publish `vii-provider-sdk` walkthrough and community provider showcase.
