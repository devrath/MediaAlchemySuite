# Multi-video Room Catalog Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Persist multiple HLS downloads in Room and play any one from its local folder.

**Architecture:** Each successful download gets a UUID folder under `filesDir/hls/<id>/`. A Room `VideoEntity` stores id, title, remoteUrl, localPlaylistPath, createdAt, status. ViewModel exposes the catalog list, download-to-new-id, and play-local-by-id; Compose shows the URL actions plus a selectable list of saved videos.

**Tech Stack:** Kotlin, Room (+ KSP), Jetpack Compose, existing HlsDownloader / Media3

**Spec:** `docs/superpowers/specs/2026-12-01-multi-video-room-design.md`

## Global Constraints

- Package: `com.istudio.code`
- Disk layout: `filesDir/hls/<id>/index.m3u8` (UUID string id)
- Room stores catalog metadata only — not segment bytes, not encryption keys
- Insert Room row only after successful download (status `READY`)
- Preserve existing Play Remote / Download / Play Local UX; Play Local uses **selected** catalog item
- Non-goals: DRM keys, background DownloadService, cloud sync

## Review Focus

- Second download must not delete or overwrite the first video’s folder or Room row
- Play Local with empty catalog / no selection → clear status; player not started
- Play Local for missing `index.m3u8` on disk (row stale) → clear failure status; no crash
- Failed download → no READY Room row; other videos unchanged
- Catalog list updates after successful download (Flow/observe)

---

### Task 1: Room entity, DAO, database

**Files:**
- Modify: `gradle/libs.versions.toml`, `app/build.gradle.kts`, root/`build.gradle.kts` or `settings` as needed for KSP plugin
- Create: `app/src/main/java/com/istudio/code/hls/data/VideoEntity.kt`
- Create: `app/src/main/java/com/istudio/code/hls/data/VideoDao.kt`
- Create: `app/src/main/java/com/istudio/code/hls/data/HlsDatabase.kt`
- Test: `app/src/androidTest/java/com/istudio/code/hls/data/VideoDaoTest.kt` **or** JVM test with Room in-memory if instrumentation is heavy — prefer `androidTest` with in-memory Room; if project unit-test preference, use `Room.inMemoryDatabaseBuilder` requires Robolectric — **Ruling for executor:** use `androidx.room:room-testing` + instrumented test OR plain DAO interface + fake for ViewModel tests and a small instrumented DAO test. Prefer: **unit-test a thin `VideoRepository` with a fake DAO** in Task 2, and **instrumented DAO test** only if easy; for Task 1 deliver **entity/dao/db compile + unit test of entity field defaults via repository fake later**. Minimal Task 1 test: compile-time + `VideoDao` contract tested through an in-memory database in `androidTest`.

**Simpler Task 1 test path (chosen):** Create `VideoRepository` in Task 1 with interface over DAO; unit-test repository with fake in-memory list implementing the same interface; Room wiring is production impl. Actually keep Task 1 as Room types + Dao; test with androidTest in-memory.

**Interfaces:**
- Consumes: none
- Produces:
  - `enum class VideoStatus { READY, FAILED }`
  - `@Entity data class VideoEntity(val id: String, val title: String, val remoteUrl: String, val localPlaylistPath: String, val createdAtMillis: Long, val status: VideoStatus)`
  - `interface VideoDao` with `fun observeAll(): Flow<List<VideoEntity>>`, `suspend fun insert(entity: VideoEntity)`, `suspend fun getById(id: String): VideoEntity?`, `suspend fun deleteById(id: String)`
  - `abstract class HlsDatabase : RoomDatabase()` with `abstract fun videoDao(): VideoDao`

- [ ] **Step 1: Write failing androidTest or skip to repository fake — write `VideoDaoTest` that inserts and observes**

```kotlin
@Test
fun insert_and_observeAll_returnsEntity() = runBlocking {
  val db = Room.inMemoryDatabaseBuilder(context, HlsDatabase::class.java).build()
  val entity = VideoEntity(id = "a", title = "t", remoteUrl = "https://x", localPlaylistPath = "/p/index.m3u8", createdAtMillis = 1L, status = VideoStatus.READY)
  db.videoDao().insert(entity)
  val list = db.videoDao().observeAll().first()
  assertEquals(1, list.size)
  assertEquals("a", list[0].id)
}
```

- [ ] **Step 2: Run test — expect FAIL (missing types)**

- [ ] **Step 3: Add Room + KSP deps (Room 2.7.x or current stable); implement Entity, Dao, Database**

- [ ] **Step 4: Run test — expect PASS**

- [ ] **Step 5: Commit** `feat: add Room video catalog schema`

---

### Task 2: Multi-video download + ViewModel catalog

**Files:**
- Create: `app/src/main/java/com/istudio/code/hls/data/VideoRepository.kt` (optional thin wrapper)
- Modify: `app/src/main/java/com/istudio/code/hls/HlsViewModel.kt`
- Modify: `app/src/test/java/com/istudio/code/hls/HlsViewModelTest.kt`
- Create helper: path `File(filesDir, "hls/$id")`

**Interfaces:**
- Consumes: `HlsDownloader.download`, `VideoDao`
- Produces: updated `HlsUiState` with `videos: List<VideoEntity>`, `selectedVideoId: String?`, `localPlaylistPath: String?` for play;  
  `fun selectVideo(id: String)`, `fun download()` creates `UUID`, downloads to staging then `hls/<id>/`, inserts READY entity;  
  `fun playLocal()` uses selected id’s path (or status if none/missing file);  
  remove single-slot `localDir`-only behavior

- [ ] **Step 1: Failing tests**

```kotlin
@Test
fun download_twice_keepsTwoCatalogEntries()

@Test
fun playLocal_withoutSelection_setsStatusAndNoPlaySource()

@Test
fun playLocal_missingFile_setsStatusAndNoPlaySource()
```

Use fake Dao + temp filesDir + MockWebServer.

- [ ] **Step 2: Run — expect FAIL**

- [ ] **Step 3: Implement ViewModel multi-id download + selection**

- [ ] **Step 4: Run `HlsViewModelTest` + existing hls tests — PASS**

- [ ] **Step 5: Commit** `feat: download multiple HLS videos into Room catalog`

---

### Task 3: Compose list UI for saved videos

**Files:**
- Modify: `app/src/main/java/com/istudio/code/hls/HlsPlayerScreen.kt`
- Modify: `app/src/main/java/com/istudio/code/MainActivity.kt` if Application/DB wiring needed
- Create: `app/src/main/java/com/istudio/code/HlsApp.kt` (optional) or build DB in factory from context

**Interfaces:**
- Consumes: `HlsViewModel.uiState.videos`, `selectVideo`, `playLocal`
- Produces: LazyColumn/list of videos; tap selects; Play Local plays selection; show title + short url

- [ ] **Step 1: No separate UI unit test required if ViewModel covered — manual check via compile**

For TDD discipline: add a small pure function test if extracting `fun defaultTitle(url: String): String` 

```kotlin
@Test
fun defaultTitle_usesLastPathSegment()
```

- [ ] **Step 2: FAIL then implement `defaultTitle` + wire DB in `HlsViewModel.factory(context)` using `HlsDatabase.getInstance(context)`**

- [ ] **Step 3: Update `HlsPlayerScreen` list + local play path from selected entity**

- [ ] **Step 4: `./gradlew :app:testDebugUnitTest --tests com.istudio.code.hls.*` PASS; assembleDebug**

- [ ] **Step 5: Commit** `feat: show saved HLS videos list for local play`

---

## Self-review

- Spec goals (multi video, Room catalog fields, play by id) → Tasks 1–3
- Review Focus covered by Task 2 tests (two downloads, no selection, missing file, failed download via existing patterns)
