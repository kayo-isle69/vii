# vii Open Provider & Addon Specification (`vii-v1` + Stremio v3)

`vii` keeps its open-source core clean, legal, and extensible by supporting two open HTTP provider contracts out of the box, alongside pre-enabled open catalogs (Open Cinema Creative Commons & Internet Archive) and a built-in Jellyfin/Emby connector.

## 1. Supported Protocols

### A. Stremio Addon Protocol v3
Any standard Stremio HTTP addon exposing:
- `GET /manifest.json`
- `GET /stream/{type}/{id}.json` (`movie` or `series`, using `tt1234567` or `tt1234567:season:episode`)
- `GET /subtitles/{type}/{id}.json`

### B. `vii` HTTP JSON Provider Spec (`vii-v1`)
A lightweight, anime-friendly alternative that passes AniList, IMDB, season, and episode parameters directly:

#### `GET /manifest.json`
```json
{
  "id": "org.example.myprovider",
  "name": "My Open Provider",
  "version": "1.0.0",
  "protocol": "vii-v1",
  "description": "Serves licensed or self-hosted HLS/MP4 streams."
}
```

#### `GET /resolve`
Query parameters sent by `vii`:
- `id`: Canonical `vii` media ID
- `title`: Display title
- `type`: `anime` | `movie` | `series`
- `anilistId` (optional): AniList integer ID
- `imdbId` (optional): IMDB `tt...` ID
- `season` (optional): Season number (1-indexed)
- `episode` (optional): Episode number (1-indexed)

Response JSON:
```json
{
  "streams": [
    {
      "label": "1080p HLS (SUB)",
      "url": "https://cdn.example.org/stream/master.m3u8",
      "qualityHeight": 1080,
      "audioLanguage": "ja",
      "isDub": false,
      "headers": {
        "User-Agent": "vii/0.1"
      },
      "subtitles": [
        {
          "id": "en-ass",
          "label": "English (ASS)",
          "language": "en",
          "url": "https://cdn.example.org/sub/en.ass",
          "format": "ASS"
        }
      ],
      "mimeType": "application/x-mpegURL"
    }
  ]
}
```

## 2. Security & Reliability Guarantees

- **HTTPS-only external manifests:** `vii` rejects non-HTTPS or private-network manifest URLs to prevent SSRF (self-hosted Jellyfin servers are explicitly registered under the `JELLYFIN` connector).
- **Header sanitization:** Sensitive headers (`Authorization`, `Cookie`, `Host`, `X-Forwarded-For`, CRLF sequences) are stripped before forwarding.
- **24/7 Failover:** `FailoverEngine` tracks per-provider success ratio, EMA latency, and exponential cooldown backoff so dead sources automatically rotate behind healthy ones.
