# Phase 1 — Core Media3 Player and Synced Summaries Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add built-in local single-file audiobook playback (`MediaLibraryService`), playback-synced spoiler-safe summaries with an unlink toggle, Playable vs Summary-only relink flow, and audio-guided flag review in Chapter Injector.

**Architecture:** Keep ABCD single-module (`:app`), put pure playback/sync/review math in Android-free Kotlin files for fast JVM tests, run playback in `PlaybackService` (`MediaLibraryService`) backed by Room (`book_files` and `listening_events`), and connect Compose UI (`MiniPlayerBar`, `PlayerScreen`, `BookScreen`, `ChapterInjectorScreen`) through `PlaybackController` and `AbcdAppViewModel`.

**Tech Stack:** Kotlin `2.2.10`, AGP `9.5.3` (built-in Kotlin, no `org.jetbrains.kotlin.android` or `kapt`), Jetpack Compose Material 3 `1.4.0`, Room `2.8.5` + KSP `2.3.16`, Jetpack Media3 `1.6.1` (`media3-exoplayer`, `media3-session`, `media3-common`), FFmpegKit `8.1.7`, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-29-audiobook-player-hardcover-design.md`

## Global Constraints

- Single Android module (`:app`), package `com.cheezari.chaptercompanion`, `minSdk 24`, `compileSdk 37`, `targetSdk 37`.
- Keep full R8 shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`), `arm64-v8a` release APKs, and `.debug` side-by-side suffix (`ABCD Debug`).
- Never log API keys, Hardcover tokens, book titles, authors, file paths, SAF URIs, or summary text.
- Omit device-specific `BookFile` SAF URIs and all secrets from JSON library backups and Android cloud backups.
- Never delete summaries, bookmarks, `highestUnlockedChapter`, listening history, or Hardcover links when an audio file moves or disappears.
- Never overwrite source audio files in place during Chapter Injector export; keep `-c copy` lossless muxing (`-map 0:a` fallback only when cover art blocks muxing).
- Never show chapter titles or summaries past `highestUnlockedChapter` unless explicitly unlocked.
- Start every new code comment with one reason marker: `platform:`, `order:`, `format:`, `guard:`, `perf:`, `compat:`, `mirror:`, `ux:`, `a11y:`, or `product:`. Verify with `python3 scripts/check_comment_reasons.py --staged`.
- Commit messages: one imperative line under 60 characters in Simplified Technical English; never commit to `main`.

## Review Focus

- SAF provider refuses `takePersistableUriPermission` -> warns listener and does not save a broken `PLAYABLE` URI (Task 1 & Task 6).
- Linked audio file moves or disappears -> transitions book to `SUMMARY_ONLY` with missing-file hint while keeping summaries, `highestUnlockedChapter`, listening history, and Hardcover link intact (Task 1 & Task 6).
- Rewinding playback to an earlier chapter while `syncSummariesWithPlayback == true` -> `highestUnlockedChapter` never decreases (Task 2).
- Resuming after a short pause (< 30s) vs long pause (>= 30s) -> auto-rewind triggers only on long pauses and clamps at `0L` (Task 2).
- R8 release build with Media3 + `LoudnessEnhancer` on unsupported devices -> `LoudnessEnhancer` fails gracefully without crashing playback and `:app:assembleRelease` passes (Task 4 & Task 8).

---

## File Structure

| File | Action | Responsibility |
|---|---|---|
| `app/src/main/java/com/cheezari/chaptercompanion/AbcdDatabase.kt` | Modify | Add `book_files` and `listening_events` DAO methods and `files` relation on `BookWithDetails`. |
| `app/src/main/java/com/cheezari/chaptercompanion/LibraryStore.kt` | Modify | Add transient `audioFileUri: String? = null` on `SavedBookRecord` (omitted from `toJson()` backups). |
| `app/src/main/java/com/cheezari/chaptercompanion/LibraryRepository.kt` | Modify | Add `linkBookAudioFile`, `markBookAudioMissing`, `recordListeningEvent`, `getListeningEventsForBook`, `updatePlaybackProgress`. |
| `app/src/main/java/com/cheezari/chaptercompanion/PlaybackLogic.kt` | Create | Pure playback math: chapter lookup, monotonic summary sync, auto-rewind, seek bounds, event/trigger enums. |
| `app/src/main/java/com/cheezari/chaptercompanion/AppSettings.kt` | Modify | Add global player settings (`skipSilence`, `volumeBoostDb`, `jumpSeconds`, `autoRewindSeconds`). |
| `app/src/main/java/com/cheezari/chaptercompanion/SettingsScreen.kt` | Modify | Expose global player settings in the Listening & Summaries island. |
| `gradle/libs.versions.toml` | Modify | Add Media3 `1.6.1` (`media3-exoplayer`, `media3-session`, `media3-common`). |
| `app/build.gradle.kts` | Modify | Add Media3 dependencies. |
| `app/src/main/AndroidManifest.xml` | Modify | Add `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PLAYBACK` permissions and `PlaybackService` declaration. |
| `app/proguard-rules.pro` | Modify | Add keep rules for Media3 classes if required by R8. |
| `app/src/main/java/com/cheezari/chaptercompanion/PlaybackService.kt` | Create | `MediaLibraryService` wrapping `ExoPlayer`, `Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING`, audio focus, noisy receiver, `LoudnessEnhancer`, and position/history persistence. |
| `app/src/main/java/com/cheezari/chaptercompanion/PlaybackController.kt` | Create | Client wrapper exposing `StateFlow<PlaybackUiState>` and playback actions to ViewModel/UI. |
| `app/src/main/java/com/cheezari/chaptercompanion/PlayerScreen.kt` | Create | Full player screen, `MiniPlayerBar`, chapter list sheet, and listening history undo sheet. |
| `app/src/main/java/com/cheezari/chaptercompanion/AbcdAppViewModel.kt` | Modify | Add `AppScreen.Player`, playback controller wiring, relink flow, sync toggle, and attach-after-export dialog state. |
| `app/src/main/java/com/cheezari/chaptercompanion/MainActivity.kt` | Modify | Wire `PlayerScreen`, `MiniPlayerBar`, and persistable SAF permission checks. |
| `app/src/main/java/com/cheezari/chaptercompanion/LibraryScreen.kt` | Modify | Show Playable vs Summary-only badge and missing-file hint; wire Play/Relink actions. |
| `app/src/main/java/com/cheezari/chaptercompanion/BookScreen.kt` | Modify | Add Play/Link/Relink controls, **Sync summaries with playback** toggle, and match-chapter prompt. |
| `app/src/main/java/com/cheezari/chaptercompanion/SpoilerSafeSummaryViewer.kt` | Modify | Gate locked chapters using `highestUnlockedChapter`. |
| `app/src/main/java/com/cheezari/chaptercompanion/ChapterInjectorReview.kt` | Create | Pure flag-review state and transitions for audio-guided Chapter Injector review. |
| `app/src/main/java/com/cheezari/chaptercompanion/ChapterInjectorScreen.kt` | Modify | Render interactive flag timeline, review counter, pre-roll jump, approve/reject, and attach-after-export prompt. |
| `.agents/skills/architecture/SKILL.md` | Modify | Document new source files and boundaries. |
| `app/src/test/java/com/cheezari/chaptercompanion/LibraryMigrationTest.kt` | Modify | Tests for `audioFileUri` backup exclusion and `BookWithDetails` file mapping. |
| `app/src/test/java/com/cheezari/chaptercompanion/PlaybackLogicTest.kt` | Create | Tests for chapter lookup, monotonic sync, auto-rewind, and seek targets. |
| `app/src/test/java/com/cheezari/chaptercompanion/AppSettingsTest.kt` | Modify | Tests for player settings defaults and clamping. |
| `app/src/test/java/com/cheezari/chaptercompanion/AbcdAppViewModelTest.kt` | Modify | Tests for relink state, missing-file fallback, and sync toggle. |
| `app/src/test/java/com/cheezari/chaptercompanion/SpoilerSafeSummaryViewerTest.kt` | Modify | Tests for `highestUnlockedChapter` gating. |
| `app/src/test/java/com/cheezari/chaptercompanion/ChapterInjectorReviewTest.kt` | Create | Tests for flag approve/reject/nudge/add/rename and auto-advance. |

---

### Task 1: BookFile and ListeningEvent persistence + portable backup exclusion

**Files:**
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/AbcdDatabase.kt`
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/LibraryStore.kt`
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/LibraryRepository.kt`
- Test: `app/src/test/java/com/cheezari/chaptercompanion/LibraryMigrationTest.kt`

**Interfaces:**
- Consumes: Existing `BookEntity`, `BookFileEntity`, `ListeningEventEntity`, `BookWithDetails`, `SavedBookRecord`, `LibraryDao`, `LibraryRepository`.
- Produces:
  - `SavedBookRecord.audioFileUri: String? = null` (excluded from `toJson()`).
  - `LibraryDao`: `getFilesForBook(bookId: String): List<BookFileEntity>`, `replaceFilesForBook(bookId: String, files: List<BookFileEntity>)`, `insertListeningEvent(event: ListeningEventEntity)`, `getListeningEventsForBook(bookId: String, limit: Int): List<ListeningEventEntity>`, `updatePlaybackState(bookId: String, currentPositionMs: Long, lastListenedChapter: Int, highestUnlockedChapter: Int, updatedAtMillis: Long)`, `updateAudioState(bookId: String, audioState: String, updatedAtMillis: Long)`.
  - `LibraryRepository`: `suspend fun linkBookAudioFile(bookId: String, uri: String, durationMs: Long, updatedAtMillis: Long)`, `suspend fun markBookAudioMissing(bookId: String, updatedAtMillis: Long)`, `suspend fun recordListeningEvent(event: ListeningEventEntity)`, `suspend fun getListeningEventsForBook(bookId: String, limit: Int = 50): List<ListeningEventEntity>`, `suspend fun updatePlaybackProgress(bookId: String, currentPositionMs: Long, lastListenedChapter: Int, highestUnlockedChapter: Int, updatedAtMillis: Long)`.

- [ ] **Step 1: Write the failing tests in `LibraryMigrationTest.kt`**

```kotlin
@Test
fun toJsonExcludesDeviceSpecificAudioFileUri() {
    val record = SavedBookRecord(
        id = "book-1",
        title = "Dune",
        author = "Frank Herbert",
        audioState = AUDIO_STATE_PLAYABLE,
        audioFileUri = "content://com.android.externalstorage.documents/document/primary%3AAudiobooks%2Fdune.m4b"
    )
    val json = record.toJson()
    assertFalse(json.has("audioFileUri"))
    assertEquals(AUDIO_STATE_PLAYABLE, json.getString("audioState"))
}

@Test
fun toSavedBookRecordMapsFirstBookFileUriAndPreservesStateWhenMissing() {
    val book = SavedBookRecord(
        id = "book-2",
        title = "Foundation",
        author = "Isaac Asimov",
        audioState = AUDIO_STATE_PLAYABLE,
        savedSummaryText = "Chapter 1: The Psychohistorians",
        highestUnlockedChapter = 3
    ).toBookEntity()
    val file = BookFileEntity("book-2_file_0", "book-2", "content://uri/f.mp3", 0, 60_000L)
    val linked = toSavedBookRecord(book, emptyList(), emptyList(), listOf(file))
    assertEquals("content://uri/f.mp3", linked.audioFileUri)
    val missing = toSavedBookRecord(book.copy(audioState = AUDIO_STATE_SUMMARY_ONLY), emptyList(), emptyList(), emptyList())
    assertNull(missing.audioFileUri)
    assertEquals("Chapter 1: The Psychohistorians", missing.savedSummaryText)
    assertEquals(3, missing.highestUnlockedChapter)
}
```

- [ ] **Step 2: Run tests to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests com.cheezari.chaptercompanion.LibraryMigrationTest`
Expected: FAIL (missing `audioFileUri` parameter and `files` parameter on `toSavedBookRecord`).

- [ ] **Step 3: Update `AbcdDatabase.kt`, `LibraryStore.kt`, and `LibraryRepository.kt`**

- Add `audioFileUri: String? = null` to `SavedBookRecord`; do **not** serialize it in `toJson()` (comment with `product:`).
- Add `@Relation(parentColumn = "id", entityColumn = "bookId") val files: List<BookFileEntity> = emptyList()` to `BookWithDetails`.
- Add `files: List<BookFileEntity> = emptyList()` default parameter to `toSavedBookRecord(...)` and populate `audioFileUri` from `files.minByOrNull { it.orderIndex }?.uri`.
- Add the DAO methods listed under **Interfaces** in `AbcdDatabase.kt` (use `@Upsert` or explicit delete+insert inside a transaction so foreign-key `ON DELETE CASCADE` never fires).
- Implement the 5 `LibraryRepository` methods on `Dispatchers.IO`. `markBookAudioMissing` sets `audioState = AUDIO_STATE_SUMMARY_ONLY` without touching `book_chapters`, `listening_events`, `hardcover_links`, `savedSummaryText`, or `highestUnlockedChapter`.

- [ ] **Step 4: Run tests to verify pass**

Run: `./gradlew :app:testDebugUnitTest --tests com.cheezari.chaptercompanion.LibraryMigrationTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/cheezari/chaptercompanion/AbcdDatabase.kt \
        app/src/main/java/com/cheezari/chaptercompanion/LibraryStore.kt \
        app/src/main/java/com/cheezari/chaptercompanion/LibraryRepository.kt \
        app/src/test/java/com/cheezari/chaptercompanion/LibraryMigrationTest.kt
git commit -m "Add BookFile and ListeningEvent repository APIs"
```

---

### Task 2: Pure playback math, auto-rewind, and monotonic summary sync

**Files:**
- Create: `app/src/main/java/com/cheezari/chaptercompanion/PlaybackLogic.kt`
- Test: `app/src/test/java/com/cheezari/chaptercompanion/PlaybackLogicTest.kt`

**Interfaces:**
- Consumes: `FinalChapter` from `ChapterEngine.kt`.
- Produces:
  - `enum class ListeningEventType { PLAY, PAUSE, SEEK, CHAPTER_CHANGE, AUDIO_MISSING }`
  - `enum class ListeningTriggerSource { UI, NOTIFICATION, BLUETOOTH, HEADSET_UNPLUG, AUDIO_FOCUS, AUTO_REWIND, HISTORY_UNDO }`
  - `fun resolveChapterIndexForPosition(chapters: List<FinalChapter>, positionMs: Long): Int` (1-based; returns `1` when `chapters` is empty)
  - `fun computeSyncedUnlockChapter(currentHighestUnlocked: Int, playbackChapter: Int, syncEnabled: Boolean): Int`
  - `fun computeAutoRewindPositionMs(positionMs: Long, pausedDurationMs: Long, autoRewindSeconds: Int, minPauseThresholdMs: Long = 30_000L): Long`
  - `fun computeSeekTargetMs(positionMs: Long, deltaMs: Long, totalDurationMs: Long): Long`
  - `fun computePreviousChapterTargetMs(chapters: List<FinalChapter>, positionMs: Long, restartThresholdMs: Long = 3_000L): Long`
  - `fun computeNextChapterTargetMs(chapters: List<FinalChapter>, positionMs: Long, totalDurationMs: Long): Long`

- [ ] **Step 1: Write the failing tests in `PlaybackLogicTest.kt`**

```kotlin
@Test
fun rewindingPlaybackNeverDecreasesHighestUnlockedChapter() {
    assertEquals(5, computeSyncedUnlockChapter(currentHighestUnlocked = 5, playbackChapter = 2, syncEnabled = true))
    assertEquals(6, computeSyncedUnlockChapter(currentHighestUnlocked = 5, playbackChapter = 6, syncEnabled = true))
    assertEquals(5, computeSyncedUnlockChapter(currentHighestUnlocked = 5, playbackChapter = 8, syncEnabled = false))
}

@Test
fun autoRewindTriggersOnlyAfterLongPauseAndClampsAtZero() {
    assertEquals(45_000L, computeAutoRewindPositionMs(45_000L, pausedDurationMs = 15_000L, autoRewindSeconds = 3))
    assertEquals(42_000L, computeAutoRewindPositionMs(45_000L, pausedDurationMs = 30_000L, autoRewindSeconds = 3))
    assertEquals(0L, computeAutoRewindPositionMs(1_500L, pausedDurationMs = 60_000L, autoRewindSeconds = 3))
    assertEquals(45_000L, computeAutoRewindPositionMs(45_000L, pausedDurationMs = 60_000L, autoRewindSeconds = 0))
}

@Test
fun resolveChapterIndexAndPreviousNextTargetsHandleBoundaries() {
    val chapters = listOf(
        FinalChapter(0.0, "Prologue", 60.0),
        FinalChapter(60.0, "Chapter 1", 120.0),
        FinalChapter(180.0, "Chapter 2", 60.0)
    )
    assertEquals(1, resolveChapterIndexForPosition(chapters, 0L))
    assertEquals(2, resolveChapterIndexForPosition(chapters, 60_000L))
    assertEquals(3, resolveChapterIndexForPosition(chapters, 200_000L))
    assertEquals(60_000L, computePreviousChapterTargetMs(chapters, 70_000L))
    assertEquals(0L, computePreviousChapterTargetMs(chapters, 61_500L))
    assertEquals(180_000L, computeNextChapterTargetMs(chapters, 70_000L, 240_000L))
    assertEquals(240_000L, computeNextChapterTargetMs(chapters, 200_000L, 240_000L))
}
```

- [ ] **Step 2: Run tests to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests com.cheezari.chaptercompanion.PlaybackLogicTest`
Expected: FAIL (`PlaybackLogic` symbols not found).

- [ ] **Step 3: Implement `PlaybackLogic.kt`**

Pure Kotlin (zero Android imports). Keep `computeSyncedUnlockChapter` strictly monotonic (`maxOf(currentHighestUnlocked, playbackChapter)` when `syncEnabled` is true).

- [ ] **Step 4: Run tests to verify pass**

Run: `./gradlew :app:testDebugUnitTest --tests com.cheezari.chaptercompanion.PlaybackLogicTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/cheezari/chaptercompanion/PlaybackLogic.kt \
        app/src/test/java/com/cheezari/chaptercompanion/PlaybackLogicTest.kt
git commit -m "Add pure playback math and monotonic summary sync"
```

---

### Task 3: Global player settings (`skipSilence`, `volumeBoostDb`, `jumpSeconds`, `autoRewindSeconds`)

**Files:**
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/AppSettings.kt`
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/SettingsScreen.kt`
- Test: `app/src/test/java/com/cheezari/chaptercompanion/AppSettingsTest.kt`

**Interfaces:**
- Consumes: `AppPreferencesState` in `AppSettings.kt`.
- Produces: New fields on `AppPreferencesState`:
  - `val skipSilenceEnabled: Boolean = false`
  - `val volumeBoostDb: Int = 0` (clamped `0..15`)
  - `val jumpSeconds: Int = 15` (allowed `15` or `30`, default `15`)
  - `val autoRewindSeconds: Int = 3` (clamped `0..10`)
  - Helper `fun clampVolumeBoostDb(raw: Int): Int = raw.coerceIn(0, 15)`
  - Helper `fun normalizeJumpSeconds(raw: Int): Int = if (raw == 30) 30 else 15`
  - Helper `fun clampAutoRewindSeconds(raw: Int): Int = raw.coerceIn(0, 10)`

- [ ] **Step 1: Write the failing tests in `AppSettingsTest.kt`**

Assert defaults (`false`, `0`, `15`, `3`) and clamping/normalization helpers (`clampVolumeBoostDb(20) == 15`, `normalizeJumpSeconds(45) == 15`, `normalizeJumpSeconds(30) == 30`, `clampAutoRewindSeconds(-2) == 0`).

- [ ] **Step 2: Run tests to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests com.cheezari.chaptercompanion.AppSettingsTest`
Expected: FAIL.

- [ ] **Step 3: Implement settings fields, load/save in `AppSettings.kt`, and UI controls in `SettingsScreen.kt`**

Add a Skip Silence switch, Volume Boost slider (`0`–`15 dB`), Jump Length chips (`15s` / `30s`), and Auto-rewind chips (`0s`, `3s`, `5s`, `10s`) inside the Listening section of `SettingsScreen.kt`.

- [ ] **Step 4: Run tests to verify pass**

Run: `./gradlew :app:testDebugUnitTest --tests com.cheezari.chaptercompanion.AppSettingsTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/cheezari/chaptercompanion/AppSettings.kt \
        app/src/main/java/com/cheezari/chaptercompanion/SettingsScreen.kt \
        app/src/test/java/com/cheezari/chaptercompanion/AppSettingsTest.kt
git commit -m "Add global player preferences to Settings"
```

---

### Task 4: Media3 dependencies, `PlaybackService` (`MediaLibraryService`), and `PlaybackController`

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: `app/proguard-rules.pro`
- Create: `app/src/main/java/com/cheezari/chaptercompanion/PlaybackService.kt`
- Create: `app/src/main/java/com/cheezari/chaptercompanion/PlaybackController.kt`

**Interfaces:**
- Consumes: `LibraryRepository`, `PlaybackLogic.kt`, `AppPreferencesState`.
- Produces:
  - `data class PlaybackUiState(val activeBookId: String? = null, val isPlaying: Boolean = false, val isBuffering: Boolean = false, val positionMs: Long = 0L, val durationMs: Long = 0L, val speed: Float = 1.0f, val errorMessage: String? = null, val missingAudioBookId: String? = null)`
  - `PlaybackService : MediaLibraryService` (exported, `foregroundServiceType="mediaPlayback"`, intent filter `androidx.media3.session.MediaLibraryService`).
  - `PlaybackController(context: Context)`: `val state: StateFlow<PlaybackUiState>`, `fun connect()`, `fun release()`, `fun loadAndPlay(book: SavedBookRecord, startPositionMs: Long, speed: Float, autoPlay: Boolean)`, `fun togglePlayPause()`, `fun pause()`, `fun seekTo(positionMs: Long, trigger: ListeningTriggerSource)`, `fun setSpeed(speed: Float)`, `fun applySettings(settings: AppPreferencesState)`, `fun clearError()`.

- [ ] **Step 1: Add Media3 `1.6.1` to `gradle/libs.versions.toml` and `app/build.gradle.kts`**

Add `media3 = "1.6.1"` and libraries `androidx-media3-exoplayer`, `androidx-media3-session`, `androidx-media3-common`.

- [ ] **Step 2: Update `app/src/main/AndroidManifest.xml` and `app/proguard-rules.pro`**

Add `android.permission.FOREGROUND_SERVICE` and `android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK`. Register `.PlaybackService` with `android:exported="true"` and `android:foregroundServiceType="mediaPlayback"`. Add minimal keep rules in `proguard-rules.pro` only for classes R8 strips.

- [ ] **Step 3: Implement `PlaybackService.kt`**

- Build `ExoPlayer` with:
  - `DefaultExtractorsFactory().setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING)` for accurate VBR MP3 seeking.
  - `AudioAttributes.Builder().setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).setUsage(C.USAGE_MEDIA).build()` with `handleAudioFocus = true`.
  - `setHandleAudioBecomingNoisy(true)`.
- Wrap `LoudnessEnhancer(audioSessionId)` in `try/catch (Throwable)` so unsupported devices degrade gracefully without crashing playback (comment with `compat:`).
- Expose `MediaLibrarySession` with a `MediaLibrarySession.Callback`.
- Persist `currentPositionMs`, `lastListenedChapter`, `highestUnlockedChapter` (via `computeSyncedUnlockChapter`), and `ListeningEventEntity` on play, pause, seek, and chapter change. Never log book titles, URIs, or file paths.
- Handle `PlaybackException` caused by missing/unreadable SAF URIs by calling `libraryRepository.markBookAudioMissing(...)` and emitting the `missingAudioBookId`.

- [ ] **Step 4: Implement `PlaybackController.kt`**

Connect asynchronously via `MediaController.Builder(context, SessionToken(...))`. Poll position every `500 ms` only while `isPlaying == true`. Forward commands and custom session extras (book ID, speed, skip silence, volume boost, auto-rewind, jump seconds).

- [ ] **Step 5: Verify compile and unit tests**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 6: Commit**

```bash
git add gradle/libs.versions.toml app/build.gradle.kts \
        app/src/main/AndroidManifest.xml app/proguard-rules.pro \
        app/src/main/java/com/cheezari/chaptercompanion/PlaybackService.kt \
        app/src/main/java/com/cheezari/chaptercompanion/PlaybackController.kt
git commit -m "Add Media3 PlaybackService and PlaybackController"
```

---

### Task 5: `MiniPlayerBar`, `PlayerScreen`, and Listening History undo sheet

**Files:**
- Create: `app/src/main/java/com/cheezari/chaptercompanion/PlayerScreen.kt`
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/AbcdAppViewModel.kt`
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/MainActivity.kt`

**Interfaces:**
- Consumes: `PlaybackUiState`, `PlaybackController`, `PlaybackLogic.kt`, `ListeningEventEntity`, `CoverTheme`, `ListeningSpeedSheet`.
- Produces:
  - `AppScreen.Player(val bookId: String)` (with `encodeAppScreen` / `decodeAppScreen` support in `AbcdAppViewModel.kt`).
  - `@Composable fun MiniPlayerBar(book: SavedBookRecord, playback: PlaybackUiState, onOpenPlayer: () -> Unit, onTogglePlayPause: () -> Unit, modifier: Modifier = Modifier)`
  - `@Composable fun PlayerScreen(book: SavedBookRecord, playback: PlaybackUiState, settings: AppPreferencesState, listeningHistory: List<ListeningEventEntity>, matchCoverAccent: Boolean, onBack: () -> Unit, onTogglePlayPause: () -> Unit, onSeekTo: (Long, ListeningTriggerSource) -> Unit, onSpeedChanged: (Float) -> Unit, onOpenSummaries: () -> Unit, modifier: Modifier = Modifier)`

- [ ] **Step 1: Add `AppScreen.Player` encoding/decoding test in `AbcdAppViewModelTest.kt`**

Verify `encodeAppScreen(AppScreen.Player("b1"))` round-trips through `decodeAppScreen`.

- [ ] **Step 2: Run test to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests com.cheezari.chaptercompanion.AbcdAppViewModelTest`
Expected: FAIL.

- [ ] **Step 3: Implement `PlayerScreen.kt` (including `MiniPlayerBar` and sheets)**

- Cover-tinted Material 3 layout using `CoverTheme`.
- Show current chapter title **only** when `currentChapter <= book.highestUnlockedChapter`; otherwise show `"Chapter $currentChapter"`.
- Scrubber, elapsed/remaining speed-adjusted times, previous/next chapter, `±settings.jumpSeconds`, play/pause, speed sheet trigger, **Chapters** sheet (locked chapters past `highestUnlockedChapter` show generic `"Chapter N"`), and **History** sheet (lists recent `ListeningEventEntity` entries with one-tap **Undo to here** calling `onSeekTo(event.fromPositionMs, ListeningTriggerSource.HISTORY_UNDO)`).
- `MiniPlayerBar` displays cover thumbnail, book title, play/pause button, and thin progress bar.

- [ ] **Step 4: Wire `AppScreen.Player`, `MiniPlayerBar`, and `PlaybackController` into `AbcdAppViewModel.kt` and `MainActivity.kt`**

Show `MiniPlayerBar` above the bottom inset on `Library` and `Book` screens whenever `playback.activeBookId != null`.

- [ ] **Step 5: Run tests and debug build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/cheezari/chaptercompanion/PlayerScreen.kt \
        app/src/main/java/com/cheezari/chaptercompanion/AbcdAppViewModel.kt \
        app/src/main/java/com/cheezari/chaptercompanion/MainActivity.kt \
        app/src/test/java/com/cheezari/chaptercompanion/AbcdAppViewModelTest.kt
git commit -m "Add PlayerScreen, MiniPlayerBar, and history undo"
```

---

### Task 6: Playable vs Summary-only states, relink flow, and Sync/Unlink summary toggle

**Files:**
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/AbcdAppViewModel.kt`
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/LibraryScreen.kt`
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/BookScreen.kt`
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/SpoilerSafeSummaryViewer.kt`
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/MainActivity.kt`
- Test: `app/src/test/java/com/cheezari/chaptercompanion/AbcdAppViewModelTest.kt`
- Test: `app/src/test/java/com/cheezari/chaptercompanion/SpoilerSafeSummaryViewerTest.kt`

**Interfaces:**
- Consumes: `LibraryRepository.linkBookAudioFile`, `LibraryRepository.markBookAudioMissing`, `SavedBookRecord.syncSummariesWithPlayback`, `SavedBookRecord.highestUnlockedChapter`.
- Produces:
  - `fun resolveRelinkPermissionResult(persistableGranted: Boolean): String?` (returns warning message when refused, `null` when granted).
  - `AbcdAppViewModel`: `handleLinkAudioFilePicked(bookId: String, uri: Uri, persistableGranted: Boolean)`, `setSyncSummariesWithPlayback(bookId: String, enabled: Boolean)`, `matchSummaryBookmarkToPlayback(bookId: String)`.
  - `BookScreen`: **Play** button (when `PLAYABLE`), **Link file** / **Relink file** button (when `SUMMARY_ONLY`), **Sync summaries with playback** toggle (does **not** auto-advance `highestUnlockedChapter` when re-enabled; shows one-tap **Match current chapter** prompt if playback is ahead).

- [ ] **Step 1: Write the failing tests**

In `AbcdAppViewModelTest.kt`, assert `resolveRelinkPermissionResult(false)` returns a non-null warning telling the listener to pick a local file, and `resolveRelinkPermissionResult(true)` returns `null`.
In `SpoilerSafeSummaryViewerTest.kt`, assert locked chapter check uses `highestUnlockedChapter` rather than rewound `lastListenedChapter`.

- [ ] **Step 2: Run tests to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests com.cheezari.chaptercompanion.AbcdAppViewModelTest --tests com.cheezari.chaptercompanion.SpoilerSafeSummaryViewerTest`
Expected: FAIL.

- [ ] **Step 3: Implement relink flow, missing-file hint, and Sync/Unlink toggle**

- In `MainActivity.kt`, call `contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)` inside `try/catch (SecurityException)` and pass `persistableGranted` to `AbcdAppViewModel.handleLinkAudioFilePicked(...)`.
- In `LibraryScreen.kt`, display a subtle `Summary only` / `File missing` indicator when `audioState == AUDIO_STATE_SUMMARY_ONLY` (differentiate previously-linked books via `sourceFileName.isNotBlank()`).
- In `BookScreen.kt`, render **Play**, **Link file** / **Relink file**, **Sync summaries with playback** toggle, and the one-tap **Match Chapter N** prompt.
- In `SpoilerSafeSummaryViewer.kt`, gate locked titles/summaries strictly by `highestUnlockedChapter`.

- [ ] **Step 4: Run tests to verify pass**

Run: `./gradlew :app:testDebugUnitTest --tests com.cheezari.chaptercompanion.AbcdAppViewModelTest --tests com.cheezari.chaptercompanion.SpoilerSafeSummaryViewerTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/cheezari/chaptercompanion/AbcdAppViewModel.kt \
        app/src/main/java/com/cheezari/chaptercompanion/LibraryScreen.kt \
        app/src/main/java/com/cheezari/chaptercompanion/BookScreen.kt \
        app/src/main/java/com/cheezari/chaptercompanion/SpoilerSafeSummaryViewer.kt \
        app/src/main/java/com/cheezari/chaptercompanion/MainActivity.kt \
        app/src/test/java/com/cheezari/chaptercompanion/AbcdAppViewModelTest.kt \
        app/src/test/java/com/cheezari/chaptercompanion/SpoilerSafeSummaryViewerTest.kt
git commit -m "Add Playable relink flow and summary sync toggle"
```

---

### Task 7: Audio-guided flag review in Chapter Injector and attach-after-export

**Files:**
- Create: `app/src/main/java/com/cheezari/chaptercompanion/ChapterInjectorReview.kt`
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/ChapterInjectorScreen.kt`
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/AbcdAppViewModel.kt`
- Test: `app/src/test/java/com/cheezari/chaptercompanion/ChapterInjectorReviewTest.kt`

**Interfaces:**
- Consumes: `SilencePause`, `FinalChapter`, `PlaybackController`, `LibraryRepository.linkBookAudioFile`.
- Produces:
  - `enum class FlagReviewStatus { UNREVIEWED, APPROVED, REJECTED }`
  - `data class ChapterFlagItem(val id: Long, val startSeconds: Double, val title: String, val status: FlagReviewStatus = FlagReviewStatus.UNREVIEWED)`
  - `data class ChapterFlagReviewState(val flags: List<ChapterFlagItem>, val activeIndex: Int = 0)`
  - Pure functions: `fromSilencePauses(pauses: List<SilencePause>): ChapterFlagReviewState`, `approveActiveFlag(state: ChapterFlagReviewState): ChapterFlagReviewState`, `rejectActiveFlag(state: ChapterFlagReviewState): ChapterFlagReviewState`, `nudgeActiveFlag(state: ChapterFlagReviewState, deltaSeconds: Double, maxSeconds: Double?): ChapterFlagReviewState`, `addFlagAt(state: ChapterFlagReviewState, id: Long, seconds: Double, title: String): ChapterFlagReviewState`, `renameActiveFlag(state: ChapterFlagReviewState, title: String): ChapterFlagReviewState`, `toSelectedSilencePauses(state: ChapterFlagReviewState): List<SilencePause>`, `computePreRollPositionMs(flagStartSeconds: Double, preRollSeconds: Double = 2.0): Long`.

- [ ] **Step 1: Write the failing tests in `ChapterInjectorReviewTest.kt`**

```kotlin
@Test
fun approveAndRejectAdvanceToNextUnreviewedFlag() {
    val initial = ChapterFlagReviewState(
        flags = listOf(
            ChapterFlagItem(1L, 10.0, "Chapter 1"),
            ChapterFlagItem(2L, 30.0, "Chapter 2"),
            ChapterFlagItem(3L, 60.0, "Chapter 3")
        ),
        activeIndex = 0
    )
    val afterApprove = approveActiveFlag(initial)
    assertEquals(FlagReviewStatus.APPROVED, afterApprove.flags[0].status)
    assertEquals(1, afterApprove.activeIndex)

    val afterReject = rejectActiveFlag(afterApprove)
    assertEquals(FlagReviewStatus.REJECTED, afterReject.flags[1].status)
    assertEquals(2, afterReject.activeIndex)
}

@Test
fun nudgeClampsAndPreRollClampsAtZero() {
    val initial = ChapterFlagReviewState(listOf(ChapterFlagItem(1L, 1.0, "Intro")), 0)
    assertEquals(0.0, nudgeActiveFlag(initial, -5.0, 120.0).flags[0].startSeconds, 0.001)
    assertEquals(120.0, nudgeActiveFlag(initial, 500.0, 120.0).flags[0].startSeconds, 0.001)
    assertEquals(0L, computePreRollPositionMs(1.0, preRollSeconds = 2.0))
    assertEquals(8_000L, computePreRollPositionMs(10.0, preRollSeconds = 2.0))
}
```

- [ ] **Step 2: Run tests to verify failure**

Run: `./gradlew :app:testDebugUnitTest --tests com.cheezari.chaptercompanion.ChapterInjectorReviewTest`
Expected: FAIL.

- [ ] **Step 3: Implement `ChapterInjectorReview.kt` and update `ChapterInjectorScreen.kt` + `AbcdAppViewModel.kt`**

- Add interactive flag markers on the staged-audio progress bar, `Flag X of Y` counter, **Prev Flag** / **Next Flag** (seeking to `computePreRollPositionMs`), **Approve** / **Reject** (auto-advancing), `-1s` / `+1s` nudge, **Add break here**, and an optional list-view toggle.
- After SAF export succeeds for a linked book (`targetBookId != null`), show an **Attach exported file to book?** dialog. Attaching links the new SAF URI and reloads chapters while keeping `currentPositionMs`, `savedSummaryText`, `highestUnlockedChapter`, listening history, and Hardcover link intact. Do **not** auto-advance `highestUnlockedChapter`.

- [ ] **Step 4: Run tests and debug build**

Run: `./gradlew :app:testDebugUnitTest --tests com.cheezari.chaptercompanion.ChapterInjectorReviewTest && ./gradlew :app:assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/cheezari/chaptercompanion/ChapterInjectorReview.kt \
        app/src/main/java/com/cheezari/chaptercompanion/ChapterInjectorScreen.kt \
        app/src/main/java/com/cheezari/chaptercompanion/AbcdAppViewModel.kt \
        app/src/test/java/com/cheezari/chaptercompanion/ChapterInjectorReviewTest.kt
git commit -m "Add audio-guided flag review to Chapter Injector"
```

---

### Task 8: Release R8 verification, architecture doc sync, and final checks

**Files:**
- Modify: `.agents/skills/architecture/SKILL.md`

- [ ] **Step 1: Update `.agents/skills/architecture/SKILL.md`**

Add rows for `PlaybackLogic.kt`, `PlaybackService.kt`, `PlaybackController.kt`, `PlayerScreen.kt`, and `ChapterInjectorReview.kt`.

- [ ] **Step 2: Run full test, lint, debug, and release R8 builds**

Run: `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease`
Expected: `BUILD SUCCESSFUL` with zero lint errors and release R8 APK built cleanly.

- [ ] **Step 3: Check comment reason markers**

Run: `python3 scripts/check_comment_reasons.py --staged`
Expected: exit code 0 (all new comments start with a valid marker).

- [ ] **Step 4: Commit**

```bash
git add .agents/skills/architecture/SKILL.md
git commit -m "Document Phase 1 player architecture files"
```
