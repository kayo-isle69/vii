# Product Guidelines: vii

## 1. Visual Identity & Atmosphere ("Lantern-Lit Night Under Cherry Blossoms")

`vii` is calm, dark-first, and deliberate. Posters and video are always the brightest elements on screen; chrome stays quiet and restrained.

### Strict 5-Color Token System (No Other Accent Colors — Red Included)

| Token | Hex | Allowed Usage |
|---|---|---|
| `canvas` | `#16131F` | App background, primary Play button label text (`#16131F` on `#F0D9E4`) |
| `surface` | `#4A3F4B` | Cards, bottom sheets, TV navigation rail, inactive chips |
| `inkPrimary` / `accent` | `#F0D9E4` | Titles, primary text, main Play button fill, TV focus ring (`3dp`) |
| `inkSecondary` | `#C1A0AC` | Secondary text, metadata, active tab indicators, progress bars, seek bar |
| `hairline` / `muted` | `#806C79` | Dividers, disabled states, decorative details ONLY — **never** for small body/metadata text |

- Never introduce additional chromatic accents (no red error banners, no neon badges, no rainbow tags). Communicate state through copy, crisp borders, and surface contrast using the 5 tokens above.

### Typography (Bundled In-App)
- **Display / Headings:** **Fraunces** (show titles, hero titles, section headings).
- **UI / Body / Metadata:** **Manrope** (navigation, buttons, descriptions, episodes, subtitles UI, settings).
- Scale type sizes larger on Android TV for effortless legibility at **3 meters** viewing distance.
- Maximum two font families across both the Android app and the showcase landing page.

### Spacing, Grid & Alignment
- Strict **8dp grid** across Phone and TV (`8dp`, `16dp`, `24dp`, `32dp`, `48dp`).
- **Left-align** hero blocks, section headings, card titles, and copy.
- Share all color, typography, shape, and spacing tokens from a single `ViiTheme` source of truth so Phone and TV stay 100% consistent.

### Signature Detail & Motion Discipline
- **Sakura Petal Motif:** Subtle single sakura petal used **only** in the loading indicator and empty states — zero constant background animation.
- **Performance Budget (Low-End TV Ready):**
  - Lazy-load and cache images strictly at their displayed dimensions (Coil).
  - **Zero** live blur (`RenderEffect`/`BlurMaskFilter`) and **zero** heavy shadows.
  - Animations strictly **150ms–200ms**, respecting Android's `ANIMATOR_DURATION_SCALE` / reduced motion.

## 2. Android Phone & Smart TV UX Standards

### Home & Discovery Structure (Crunchyroll + Netflix Synthesis)
- **Top Two-Way Mode Switch:** `"Anime"` and `"Movies & Series"`, each with its own curated home feed and filters.
- **Hero Stage:** Full-width backdrop fading cleanly into `#16131F` at the bottom, displaying title, year, genres, a 2-line synopsis, primary **Play** button (`#F0D9E4` fill / `#16131F` text), and secondary **Add to My List** action.
- **Content Rails:**
  1. **Continue Watching:** 16:9 landscape cards with thin `#C1A0AC` progress bar and episode label.
  2. **Trending**, **New Episodes**, **My List**, and **Genre** rows: 2:3 vertical posters with **10dp** rounded corners.

### Phone Ergonomics
- Portrait-first layouts with a 4-item Bottom Navigation Bar: **Home**, **Search**, **My List**, **Settings**.
- Minimum **48dp** touch targets everywhere.
- Long-press on any card opens a `#4A3F4B` modal bottom sheet for quick actions (Play, Add/Remove My List, Download, Switch Profile/Mark Watched).

### Android TV / Google TV Ergonomics
- **Collapsed Left Rail** (Home, Search, My List, Settings) that expands smoothly on focus.
- **Overscan Safe Margins:** `48dp` horizontal (left/right), `27dp` vertical (top/bottom).
- Purpose-built D-pad layout — never a stretched phone UI.
- **Unmistakable Focus:** Focused card scales to **1.08x** with a **3dp `#F0D9E4` focus ring** and reveals its title.
- **Hero Preview Sync:** Hero backdrop/metadata updates to the currently focused item after a short debounce (~350ms).
- **Focus Memory:** Remember last focused item per row, and **Back** always returns to the exact prior focus position.
- **Voice Search:** Native Android TV voice search input integrated into the Search screen.

### Details, Search & Built-in ExoPlayer UX
- **Details Screen:** Backdrop, Play / Resume CTA, synopsis, season selector, episode list with thumbnails and watched indicator, and Similar Titles rail.
- **Search Screen:** Fast debounced search, recent searches, Anime/Movie/Series type & genre filters, and TV voice input.
- **ExoPlayer Overlay:** Minimal dark scrim behind controls, `#C1A0AC` seek bar, `-10s` / `+10s` skip, Next Episode, Skip Intro/Outro pill (when timing data exists), Switch Source drawer, Audio & Subtitle selector, Subtitle styling (delay, size, font, color), playback speed, aspect ratio/zoom, PiP, full D-pad & phone gesture control.

### States & Copy Voice
- Every screen ships real **Loading Skeletons**, **Offline**, **Error**, and **Empty** states.
- Voice is plain, direct, and helpful: say **what happened** and **what to do next** (no vague apologies, no lorem ipsum, no emoji icons).

## 3. Showcase Landing Page Standards (Phase 5 — Mandatory Checklist)

When building the `vii` web showcase after app testing, every single item below is a non-negotiable release gate:

- **Visual Craft (Linear Spacing + `vii` Tokens):**
  - Copy Linear's spacing rhythm (8px grid, generous `96px` section breaks, doubled whitespace, hairline borders instead of nested boxes-inside-boxes).
  - One accent color (`#F0D9E4`), **no gradients**, max two fonts (**Fraunces** + **Manrope**), clear type scale, larger comfortable body text (`>=17–18px`), high-contrast text (never washed-out grey), tinted shadows (subtle `#16131F`-tinted depth), fewer cards, real empty states, no emojis as icons, human-crafted polish.
  - Left-aligned hero, headline strictly **under 6 words**, **one clear CTA** (only one primary button per screen), real product visuals/screenshots (zero stock photos), zero placeholder/lorem ipsum copy, zero unused nav items.
- **Navigation, Forms & UX:**
  - Clickable logo (returns home), clickable email (`mailto:`) and phone (`tel:`) links where present, mobile menu, fully mobile-optimized with **zero horizontal scroll / overflow**, custom **404** page, all links (including footer) and buttons verified working.
  - Contact/feedback forms include client + server validation, clear success messages, clear error messages, and spam protection (honeypot + rate limiting / Turnstile-free server check).
- **Legal, Security, SEO & Performance:**
  - Dedicated **Privacy Policy** and **Terms & Conditions** pages, **Cookie Consent** banner, current copyright year (`2026`), secrets kept strictly off the frontend, HTTPS forced (`HSTS` + redirect), compressed images with descriptive `alt` text, custom **favicon** and **social preview (OG) image**, accurate meta titles & meta descriptions, `sitemap.xml` & `robots.txt`, WCAG AA/AAA color contrast verified, page load speed checked, privacy-respecting analytics configured.
