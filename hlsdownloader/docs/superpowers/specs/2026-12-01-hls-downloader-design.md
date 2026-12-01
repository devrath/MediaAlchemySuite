# HLS Downloader — Design

**Approved:** 2026-12-01 (partner: proceed)

## Intent

Learning/demo Android app to stream a remote HLS URL, download it for offline use, and play the local copy.

## Goals

- Editable remote HLS URL with a sensible public sample as default
- **Play remote** via Media3/ExoPlayer
- **Download** the media playlist and segments into app-private storage, with basic progress/status
- **Play local** from a rewritten local playlist when a download exists

## Non-goals

- DRM / encrypted HLS
- Multi-variant adaptive download UI
- Background download service / kill-resilient resume
- Remux to a single `.mp4`
- Sharing exported files outside the app

## Constraints

- Existing Jetpack Compose app (`com.istudio.code`), minSdk 24
- Keep the implementation simple and readable for learning
- Store under app files dir (no external storage permission)

## Approaches considered

| Approach | Tradeoff | Decision |
|----------|----------|----------|
| A. DIY download + Media3 | Clear for learning; enough for offline VOD | **Chosen** |
| B. Media3 Download API | More correct offline stack; heavier boilerplate | Rejected for demo clarity |
| C. Remux to `.mp4` | Nice for export; overkill | Rejected |

## Design

**UI:** URL field, Play Remote, Download, Play Local, player surface, status text.

**Download:** Resolve media playlist (if master, pick first/highest-bitrate variant simply), save segments, rewrite `.m3u8` to local relative paths under `filesDir/hls/<id>/`.

**Playback:** One Media3 `ExoPlayer` instance — remote HTTP(S) URL or local `file://` playlist.

**Builder calls:** Default sample URL = Mux test stream `https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8`.
