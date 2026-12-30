---
version: 1.0
name: vii-design-system
description: "Lantern-lit Japanese street at night under cherry blossoms. Dark-first, calm, five-token design system for the vii Android Phone & Android TV app and its Linear-spaced showcase landing page."

colors:
  canvas: "#16131F"
  surface: "#4A3F4B"
  ink-primary: "#F0D9E4"
  accent: "#F0D9E4"
  on-accent: "#16131F"
  ink-secondary: "#C1A0AC"
  hairline: "#806C79"

typography:
  display-font: "Fraunces"
  body-font: "Manrope"
  scale-phone:
    hero-title: { size: 32sp, weight: 600, lineHeight: 38sp, letterSpacing: -0.5sp }
    section-heading: { size: 22sp, weight: 600, lineHeight: 28sp, letterSpacing: -0.25sp }
    card-title: { size: 15sp, weight: 600, lineHeight: 20sp }
    body: { size: 16sp, weight: 400, lineHeight: 24sp }
    metadata: { size: 13sp, weight: 500, lineHeight: 18sp }
    button: { size: 15sp, weight: 600, lineHeight: 20sp }
  scale-tv:
    hero-title: { size: 48sp, weight: 600, lineHeight: 54sp, letterSpacing: -0.8sp }
    section-heading: { size: 28sp, weight: 600, lineHeight: 34sp, letterSpacing: -0.4sp }
    card-title: { size: 18sp, weight: 600, lineHeight: 24sp }
    body: { size: 20sp, weight: 400, lineHeight: 28sp }
    metadata: { size: 16sp, weight: 500, lineHeight: 22sp }
    button: { size: 18sp, weight: 600, lineHeight: 24sp }
  scale-web:
    hero-headline: { size: 64px, weight: 600, lineHeight: 1.06, letterSpacing: -2.0px }
    section-heading: { size: 40px, weight: 600, lineHeight: 1.12, letterSpacing: -1.0px }
    card-title: { size: 22px, weight: 600, lineHeight: 1.25, letterSpacing: -0.3px }
    body-lg: { size: 20px, weight: 400, lineHeight: 1.55 }
    body: { size: 18px, weight: 400, lineHeight: 1.60 }
    metadata: { size: 14px, weight: 500, lineHeight: 1.45 }

spacing:
  base: 8dp
  xs: 8dp
  sm: 16dp
  md: 24dp
  lg: 32dp
  xl: 48dp
  tv-safe-horizontal: 48dp
  tv-safe-vertical: 27dp
  web-section: 96px

radii:
  poster: 10dp
  card: 12dp
  button: 8dp
  chip: 8dp
  sheet: 16dp
  tv-focus-ring-width: 3dp

motion:
  fast-ms: 150
  standard-ms: 200
  tv-focus-scale: 1.08
  tv-hero-debounce-ms: 350
---

# vii Design System

## Core Palette (Strict 5 Tokens)

| Token | Value | Role |
|---|---|---|
| `canvas` | `#16131F` | Primary background; text on `#F0D9E4` primary Play/CTA buttons |
| `surface` | `#4A3F4B` | Cards, bottom sheets, navigation rail, inactive chips |
| `ink-primary` / `accent` | `#F0D9E4` | Titles, primary copy, main Play/CTA button fill, TV 3dp focus ring |
| `ink-secondary` | `#C1A0AC` | Secondary text, metadata, active tab indicators, progress bars, ExoPlayer seek bar |
| `hairline` | `#806C79` | Hairline borders, dividers, disabled states, decorative details ONLY (never small text) |

**Hard rules:**
- No other accent colors anywhere (no red, no orange, no green chrome).
- Posters and video frames provide the color and luminance; UI chrome stays serene.
- Subtle sakura petal appears **only** in loading indicators and empty states — zero constant background animation.
- Zero live blur, zero heavy drop shadows; animations stay in 150–200ms and honor reduced motion.

## Layout & Rhythm

- **Grid:** 8dp / 8px base rhythm everywhere, left-aligned content.
- **Phone:** Bottom nav (Home, Search, My List, Settings), >=48dp touch targets, portrait layout, long-press bottom sheet.
- **Smart TV:** Expandable left rail (same 4 items), 48dp side & 27dp top/bottom overscan safe margins, 1.08x focus scale + 3dp `#F0D9E4` ring + card title reveal, delayed hero sync, per-row focus memory, exact Back restoration.
- **Web Showcase (Phase 5):** Linear-inspired spacing (`96px` section breaks, doubled whitespace, `1px solid #806C79` hairline borders instead of nested boxes), no gradients, subtle `#16131F`-tinted shadows, headline under 6 words, left-aligned hero, one primary CTA per screen, real product visuals, no emoji icons.
