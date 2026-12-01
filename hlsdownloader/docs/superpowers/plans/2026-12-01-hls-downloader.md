# HLS Downloader Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a simple Compose demo that plays a remote HLS URL, downloads it to app storage, and plays the local copy.

**Architecture:** OkHttp fetches the playlist and segments; a small rewriter turns segment URIs into local relative paths; Media3/ExoPlayer plays either the remote URL or the local `index.m3u8`. One Compose screen hosts the URL field, three actions, status, and player view.

**Tech Stack:** Kotlin, Jetpack Compose, Media3 ExoPlayer (HLS), OkHttp, Kotlin Coroutines / ViewModel

**Spec:** `docs/superpowers/specs/2026-12-01-hls-downloader-design.md`

## Global Constraints

- Package / namespace: `com.istudio.code`
- minSdk 24; keep the app simple and readable for learning
- Store under `context.filesDir/hls/<downloadId>/` only (no external storage)
- Default sample URL: `https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8`
- Non-goals from spec remain non-goals (no DRM, no remux, no DownloadService)

## Review Focus

- Master playlist with multiple variants → downloader picks one media playlist (first `#EXT-X-STREAM-INF` URI) and still produces a playable local copy
- Relative segment URIs in the media playlist → resolve against playlist base URL before download
- Absolute segment URIs → download unchanged; rewritten playlist uses local filenames only
- Missing / failed segment HTTP response → download fails with a clear status message; no partial “success”
- Play Local with no completed download → status explains nothing is available; player is not started

---

### Task 1: Dependencies, permissions, playlist rewriter

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`
- Modify: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/java/com/istudio/code/hls/PlaylistRewriter.kt`
- Test: `app/src/test/java/com/istudio/code/hls/PlaylistRewriterTest.kt`

**Interfaces:**
- Consumes: none
- Produces: `object PlaylistRewriter` with `fun rewrite(playlistBody: String, localSegmentNames: List<String>): String` — replaces each segment URI line (non-`#` lines) in order with the corresponding local filename; leaves tag lines unchanged

- [ ] **Step 1: Write the failing test**

```kotlin
@Test
fun rewrite_replacesSegmentUrisWithLocalNames_keepsTags() {
    val body = """
        #EXTM3U
        #EXTINF:10.0,
        https://cdn.example/seg0.ts
        #EXTINF:10.0,
        seg1.ts
        #EXT-X-ENDLIST
    """.trimIndent()
    val out = PlaylistRewriter.rewrite(body, listOf("000.ts", "001.ts"))
    assertTrue(out.contains("#EXTINF:10.0,"))
    assertTrue(out.contains("000.ts"))
    assertTrue(out.contains("001.ts"))
    assertFalse(out.contains("https://cdn.example/seg0.ts"))
    assertFalse(out.lines().filter { !it.startsWith("#") && it.isNotBlank() }.any { it == "seg1.ts" })
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests com.istudio.code.hls.PlaylistRewriterTest`
Expected: FAIL (class/method missing)

- [ ] **Step 3: Add Media3 + OkHttp + lifecycle-viewmodel deps; INTERNET permission; implement `PlaylistRewriter.rewrite`**

Versions via `libs.versions.toml`: Media3 `1.6.1` (or current stable), OkHttp `4.12.0`, `lifecycle-viewmodel-compose` matching existing lifecycle `2.11.0`.

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests com.istudio.code.hls.PlaylistRewriterTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add gradle/libs.versions.toml app/build.gradle.kts app/src/main/AndroidManifest.xml \
  app/src/main/java/com/istudio/code/hls/PlaylistRewriter.kt \
  app/src/test/java/com/istudio/code/hls/PlaylistRewriterTest.kt
git commit -m "feat: add HLS deps and playlist rewriter"
```

---

### Task 2: HLS downloader

**Files:**
- Create: `app/src/main/java/com/istudio/code/hls/HlsDownloader.kt`
- Test: `app/src/test/java/com/istudio/code/hls/HlsDownloaderTest.kt`

**Interfaces:**
- Consumes: `PlaylistRewriter.rewrite(playlistBody, localSegmentNames)`
- Produces:
  - `data class HlsDownloadResult(val localPlaylistFile: File, val segmentCount: Int)`
  - `class HlsDownloader(private val client: OkHttpClient = OkHttpClient())` with  
    `suspend fun download(playlistUrl: String, outputDir: File, onProgress: (downloaded: Int, total: Int) -> Unit = { _, _ -> }): HlsDownloadResult`  
    Behavior: GET `playlistUrl`; if body is a master (`#EXT-X-STREAM-INF` present), take the first variant URI, resolve against base, fetch that media playlist; collect segment URI lines; download each to `outputDir` as zero-padded `NNN.ts` (or keep original extension if present); write rewritten `index.m3u8` via `PlaylistRewriter`; throw on non-2xx or empty segments

- [ ] **Step 1: Write failing tests for master vs media resolution and relative URI joining**

```kotlin
@Test
fun download_mediaPlaylist_writesIndexAndSegments() { /* MockWebServer: media m3u8 + 2 segments → index.m3u8 + 2 files */ }

@Test
fun download_masterPlaylist_picksFirstVariant() { /* MockWebServer: master → variant → segments */ }

@Test
fun download_failedSegment_throws() { /* segment 404 → exception; no success result */ }
```

Use OkHttp `MockWebServer` (test dependency).

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests com.istudio.code.hls.HlsDownloaderTest`
Expected: FAIL

- [ ] **Step 3: Implement `HlsDownloader.download`**

Resolve relative URIs with `HttpUrl.resolve`. Call `onProgress` after each successful segment.

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests com.istudio.code.hls.HlsDownloaderTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/istudio/code/hls/HlsDownloader.kt \
  app/src/test/java/com/istudio/code/hls/HlsDownloaderTest.kt app/build.gradle.kts gradle/libs.versions.toml
git commit -m "feat: add HLS segment downloader"
```

---

### Task 3: ViewModel + Compose UI with remote/local play and download

**Files:**
- Create: `app/src/main/java/com/istudio/code/hls/HlsViewModel.kt`
- Create: `app/src/main/java/com/istudio/code/hls/HlsPlayerScreen.kt`
- Modify: `app/src/main/java/com/istudio/code/MainActivity.kt`
- Test: `app/src/test/java/com/istudio/code/hls/HlsViewModelTest.kt`

**Interfaces:**
- Consumes: `HlsDownloader.download`, Media3 `ExoPlayer`
- Produces:
  - `data class HlsUiState(val url: String, val status: String, val isDownloading: Boolean, val hasLocalCopy: Boolean, val playSource: PlaySource?)`
  - `enum class PlaySource { Remote, Local }`
  - `class HlsViewModel(...): ViewModel` with `uiState: StateFlow<HlsUiState>`, `fun updateUrl(String)`, `fun playRemote()`, `fun playLocal()`, `fun download()`, `fun onPlayerReady(ExoPlayer)`, `fun clearPlayRequest()`  
    Default `url` = Mux sample from spec. Local dir = `filesDir/hls/default`. `playLocal()` sets status and does not set `playSource` when `index.m3u8` missing. `download()` updates progress into `status` (`Downloading 3/10…`).

- [ ] **Step 1: Write failing ViewModel tests**

```kotlin
@Test
fun playLocal_withoutDownload_setsStatusAndNoPlaySource()

@Test
fun download_success_setsHasLocalCopy()
```

Use a fake/suspend downloader or temp dir + MockWebServer; inject `HlsDownloader` and a `File` base dir via constructor for tests.

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests com.istudio.code.hls.HlsViewModelTest`
Expected: FAIL

- [ ] **Step 3: Implement ViewModel + `HlsPlayerScreen` + wire `MainActivity`**

Screen: `OutlinedTextField` for URL; buttons Play Remote / Download / Play Local; `AndroidView` with `PlayerView`; collect `playSource` to set `MediaItem` from remote URL or `File(localDir, "index.m3u8").toUri()` then `clearPlayRequest()`. Release player in `DisposableEffect`.

- [ ] **Step 4: Run unit tests**

Run: `./gradlew :app:testDebugUnitTest --tests com.istudio.code.hls.*`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/istudio/code/hls/HlsViewModel.kt \
  app/src/main/java/com/istudio/code/hls/HlsPlayerScreen.kt \
  app/src/main/java/com/istudio/code/MainActivity.kt \
  app/src/test/java/com/istudio/code/hls/HlsViewModelTest.kt
git commit -m "feat: add HLS play remote, download, and play local UI"
```

---

## Self-review notes

- Spec goals (remote play, download, local play, default URL, app storage) mapped to Tasks 1–3
- Review Focus cases covered by Task 2 master/relative/failure tests and Task 3 play-local-without-download test
