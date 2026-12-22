# Spotifly

Native Android (Kotlin) music streaming app inspired by Spotify — no WebView, no 30-second previews.

## Features
- **Full-track streaming**: JioSaavn unofficial API as the primary catalog (latest Hindi/Punjabi/English songs in up to 320 kbps) with automatic fallback across mirrors and to the open-source Audius API.
- **Spotify-style UI**: dark Material 3 interface, category chips, search, liked songs library, mini player, full-screen now-playing screen, background playback notification.
- **Media3 playback**: background playback, lock-screen/notification controls, queue, shuffle, repeat (all/one/off), seek bar, buffering indicator.
- **Search**: songs, artists, playlists with debounced search and caching.
- **Import playlists**: paste a JioSaavn playlist/album link to import its full track list, or type a playlist/artist name to load matching songs.
- **Liked songs**: heart tracks from the player; favorites are stored locally.
- **CI**: GitHub Actions runs unit tests, Android lint, builds debug + signed release APKs, uploads artifacts, and publishes APKs to GitHub Releases on version tags.

## Music APIs
- Primary: [jiosaavnsearch-up](https://github.com/KoshikKumar17/jiosaavnsearch-up) / [jiosaavn-api](https://github.com/sumitkolhe/jiosaavn-api) public endpoints (`/api/search/songs`, `/api/playlists`, `/api/albums`).
- Fallback: [Audius](https://github.com/AudiusProject/audius-protocol) public API (`api.audius.co`).
- These are unofficial/public endpoints for personal and educational use; availability and catalogs can change.

## Build
Push a tag like `v1.2.0` to trigger CI, tests, and a GitHub Release with installable APKs.

Local build:
```bash
gradle testDebugUnitTest
gradle assembleDebug
```
