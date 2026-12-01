# Multi-video HLS catalog with Room — Design

**Approved:** 2026-12-01 (partner: approve)

## Intent

Support more than one downloaded HLS video. Room stores catalog metadata that maps each video id to its local playlist path; segment files stay on disk.

## Goals

- Multiple offline videos, each under `filesDir/hls/<id>/`
- Room entity as the catalog (id, title, remoteUrl, localPlaylistPath, createdAt, status)
- UI: download creates a new catalog entry; list of saved videos; tap to Play Local for that id
- Keep Play Remote + Download on the existing URL field

## Non-goals

- HLS encryption / DRM key storage
- Cloud sync, sharing exports
- Background DownloadService
- Editing titles beyond a simple default from URL host/path

## Approaches considered

| Approach | Tradeoff | Decision |
|----------|----------|----------|
| A. Room catalog + per-id folders | Clear identity; Play Local = lookup path | **Chosen** |
| B. Filesystem scan only | No Room; fragile, no status/title | Rejected |
| C. Room stores encryption keys | Out of scope for demo | Rejected |

## Design

**Identity:** `String` UUID per download; folder `filesDir/hls/<id>/` with `index.m3u8`.

**Room fields:** `id`, `title`, `remoteUrl`, `localPlaylistPath`, `createdAtMillis`, `status` (`READY` | `FAILED` — downloading is UI-only or transient row optional; prefer insert READY only on success).

**Download:** generate id → download to staging → swap to `hls/<id>/` → insert Room row. Do not delete other videos’ folders.

**Play Local:** selected catalog id → `File(localPlaylistPath)` → ExoPlayer.

**Builder calls:** title default = last path segment of URL or host; KSP Room; in-memory Room for unit tests where needed.
