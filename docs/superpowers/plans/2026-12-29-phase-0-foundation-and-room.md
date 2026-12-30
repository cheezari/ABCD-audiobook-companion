# Phase 0 — Foundation, Safety Fixes, and Room Migration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Complete Phase 0 safety fixes (`B1`–`B7`), extract state and orchestration from `MainActivity.kt` (`L1`), and migrate live library storage to Room (`P0`) with safe first-launch JSON migration.

**Architecture:** Keep ABCD as one Android module (`:app`) and keep pure logic free of Android dependencies for fast JVM unit tests. Add Room (`AbcdDatabase` + `LibraryRepository`) for live persistence while keeping v1-compatible JSON backup export and import. Move screen navigation, pending picker targets, and Chapter Injector staging into `AbcdAppViewModel` backed by `SavedStateHandle`.

**Tech Stack:** Kotlin `2.2.10`, AGP `9.5.3` (built-in Kotlin, no `org.jetbrains.kotlin.android` or `kapt`), Jetpack Compose Material 3 `1.4.0`, Room `2.8.5` with KSP `2.3.16`, AndroidX Lifecycle ViewModel + SavedState `2.8.7`, OkHttp `4.12.0`, FFmpegKit `8.1.7`, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-29-audiobook-player-hardcover-design.md`

## Global Constraints

- Single Android module (`:app`), package `com.cheezari.chaptercompanion`, `minSdk 24`, `compileSdk 37`, `targetSdk 37`.
- AGP `9.5.3` uses built-in Kotlin: never add `org.jetbrains.kotlin.android` or `kapt`. Use KSP `2.3.16` with Room `2.8.5`.
- Keep full R8 shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`), `arm64-v8a` release APKs, and `.debug` side-by-side suffix (`ABCD Debug`).
- Never log API keys, Hardcover tokens, book titles, authors, file paths, SAF URIs, or summary text.
- Exclude secrets from Android cloud backups (`backup_rules.xml`, `data_extraction_rules.xml`) and JSON library exports.
- Keep `-c copy` lossless muxing (`-map 0:a` fallback only when cover art breaks muxing). Never overwrite source audio files in place.
- Never show chapter titles or summaries past `highestUnlockedChapter` unless explicitly unlocked.
- Keep `savedSummaryText` on `BookEntity` (not `BookChapterEntity`).
- Start every new code comment with one reason marker: `platform:`, `order:`, `format:`, `guard:`, `perf:`, `compat:`, `mirror:`, `ux:`, `a11y:`, or `product:`. Verify with `python3 scripts/check_comment_reasons.py --staged`.
- Commit messages must be one imperative line under 60 characters in Simplified Technical English. Never commit to `main`.

## Review Focus

- Corrupted `abcd_library_books.json` during first Room migration copies to `abcd_library_books.corrupt.<timestamp>.json`, never overwrites the source file, shows an error, and leaves Room intact (Task 6).
- Multi-part summary with restarted numbering (`"Part 2 / Chapter 1"`) and body line starting with `"Part of the crew mutinies"` locks sequentially by position and keeps the body line inside prose (Task 4).
- Cut-off OpenRouter response (`finish_reason == "length"`) or empty content during refresh throws `IncompleteSummaryException` and leaves the saved summary untouched (Task 3).
- FFmpeg log and error text containing book title, author, SAF `content://` URI, or `/data/user/0/...` path is redacted before display or clipboard copy (Task 1).
- Screen rotation or Activity kill while SAF picker is open restores screen, `pendingProbeBookId`, and staged injector file without deleting staged audio (Task 7).

---

## File Structure

| File | Action | Responsibility |
|---|---|---|
| `app/src/main/java/com/cheezari/chaptercompanion/AppSettings.kt` | Modify | Diagnostic text redaction (`B4`) and backup-excluded secrets prefs migration (`B5`). |
| `app/src/main/res/xml/backup_rules.xml` | Modify | Exclude `abcd_secrets.xml` from legacy Android backups (`B5`). |
| `app/src/main/res/xml/data_extraction_rules.xml` | Modify | Exclude `abcd_secrets.xml` from cloud backup and device transfer (`B5`). |
| `app/src/main/java/com/cheezari/chaptercompanion/OpenRouterClient.kt` | Modify | Reject empty and `finish_reason == "length"` responses (`B2`). |
| `app/src/main/java/com/cheezari/chaptercompanion/BookScreen.kt` | Modify | Confirm before refreshing an existing saved summary (`B2`). |
| `app/src/main/java/com/cheezari/chaptercompanion/SpoilerSafeSummaryViewer.kt` | Modify | Lock by 1-based position index and tighten `headerRegex` (`B3`). |
| `app/src/main/java/com/cheezari/chaptercompanion/ChapterEngine.kt` | Modify | Keep original metadata with `-map_metadata 0` and exact final chapter end (`B6`). |
| `app/src/main/java/com/cheezari/chaptercompanion/ChapterInjectorScreen.kt` | Modify | Pass `totalDurationSeconds` to export (`B6`); remove `onDispose` cache wipe (`B7`). |
| `gradle/libs.versions.toml` | Modify | Add KSP `2.3.16`, Room `2.8.5`, and Lifecycle ViewModel/SavedState `2.8.7` (`P0`, `L1`). |
| `build.gradle.kts` | Modify | Declare KSP plugin with `apply false` (`P0`). |
| `app/build.gradle.kts` | Modify | Apply KSP plugin and add Room + Lifecycle dependencies (`P0`, `L1`). |
| `app/proguard-rules.pro` | Modify | Add keep rules for Room generated impls if needed by R8 (`P0`). |
| `app/src/main/java/com/cheezari/chaptercompanion/AbcdDatabase.kt` | Create | Room database, 7 entities (`Book`, `BookFile`, `BookChapter`, `ListeningEvent`, `HardcoverLink`, `PendingSync`, `ExportRecord`), and DAOs (`P0`). |
| `app/src/main/java/com/cheezari/chaptercompanion/LibraryRepository.kt` | Create | Room persistence facade, safe one-time JSON migration (`B1`, `P0`), and record mappers. |
| `app/src/main/java/com/cheezari/chaptercompanion/LibraryStore.kt` | Modify | Pure JSON parsing helper (`LegacyLibraryParseResult`) and v1-compatible portable backup fields (`B1`, `P0`). |
| `app/src/main/java/com/cheezari/chaptercompanion/AbcdAppViewModel.kt` | Create | ViewModel holding screen state, `SavedStateHandle` persistence, and injector staging (`B7`, `L1`). |
| `app/src/main/java/com/cheezari/chaptercompanion/MainActivity.kt` | Modify | Delegate state and orchestration to `AbcdAppViewModel` (`L1`). |
| `app/src/test/java/com/cheezari/chaptercompanion/AppSettingsTest.kt` | Modify | Unit tests for `B4` redaction and `B5` secret migration. |
| `app/src/test/java/com/cheezari/chaptercompanion/OpenRouterClientTest.kt` | Create | Unit tests for `B2` response validation. |
| `app/src/test/java/com/cheezari/chaptercompanion/SpoilerSafeSummaryViewerTest.kt` | Modify | Unit tests for `B3` position-based locking and `headerRegex`. |
| `app/src/test/java/com/cheezari/chaptercompanion/ChapterEngineTest.kt` | Modify | Unit tests for `B6` metadata and FFmpeg arguments. |
| `app/src/test/java/com/cheezari/chaptercompanion/LibraryMigrationTest.kt` | Create | Unit tests for `B1`/`P0` JSON parsing and Room mapping. |
| `app/src/test/java/com/cheezari/chaptercompanion/AbcdAppViewModelTest.kt` | Create | Unit tests for `B7`/`L1` state transitions and staging lifecycle. |

---

### Task 1 (`B4`): Redact private details from diagnostic reports

**Files:**
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/AppSettings.kt:277-298`
- Test: `app/src/test/java/com/cheezari/chaptercompanion/AppSettingsTest.kt`

**Interfaces:**
- Consumes: none.
- Produces: `fun redactDiagnosticText(raw: String): String`, updated `fun formatDiagnosticReport(status: String, sourceExtension: String, chapterCount: Int, ffmpegLog: String, lastError: String): String`.

- [ ] **Step 1: Write the failing tests in `AppSettingsTest.kt`**

Update `formatDiagnosticReportIncludesMetadataAndError` to assert redacted output, and add `formatDiagnosticReportRedactsPrivateDetails`:

```kotlin
@Test
fun formatDiagnosticReportRedactsPrivateDetails() {
    val rawLog = """
        Input #0, mov,mp4, from '/storage/emulated/0/Audiobooks/Secret Book.m4b':
          Metadata:
            title           : Secret Book Title
            artist          : Private Author
            album           : Private Series
        Stream mapping:
          Stream #0:0 -> #0:0 (copy)
        Output #0, mp3, to '/data/user/0/com.cheezari.chaptercompanion/cache/ephemeral_injector/out.mp3':
    """.trimIndent()
    val rawError = "Failed opening content://com.android.externalstorage/Secret%20Book.m4b with key sk-or-v1-abc123def456"

    val report = formatDiagnosticReport(
        status = "Export error",
        sourceExtension = "m4b",
        chapterCount = 12,
        ffmpegLog = rawLog,
        lastError = rawError
    )

    assertTrue(report.contains("Format: m4b | Chapters: 12"))
    assertTrue(!report.contains("Secret Book"))
    assertTrue(!report.contains("Private Author"))
    assertTrue(!report.contains("Private Series"))
    assertTrue(!report.contains("/storage/emulated/0/"))
    assertTrue(!report.contains("/data/user/0/"))
    assertTrue(!report.contains("content://com.android"))
    assertTrue(!report.contains("sk-or-v1-"))
    assertTrue(report.contains("Stream #0:0 -> #0:0 (copy)"))
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.cheezari.chaptercompanion.AppSettingsTest"`
Expected: FAIL because `formatDiagnosticReport` currently outputs raw `ffmpegLog` and `lastError`.

- [ ] **Step 3: Implement `redactDiagnosticText(raw: String): String` and update `formatDiagnosticReport` in `AppSettings.kt`**

Redact these patterns before returning text from `formatDiagnosticReport`:
- `sk-or-[A-Za-z0-9_-]+` → `[REDACTED_KEY]`
- `content://\S+` → `[REDACTED_URI]`
- `file://\S+` → `[REDACTED_PATH]`
- `/(?:storage|sdcard|data|mnt|proc)/[^\s'":]+` → `[REDACTED_PATH]`
- Quoted paths in FFmpeg `from '...'` and `to '...'` → `from '[REDACTED_PATH]'` / `to '[REDACTED_PATH]'`
- Case-insensitive metadata lines matching `^\s*(?:title|artist|album|album_artist|composer|comment|author|description|synopsis)\s*[:=].*$` → keep key label and replace value with `[REDACTED]`

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.cheezari.chaptercompanion.AppSettingsTest"`
Expected: PASS.

- [ ] **Step 5: Check comment markers and commit**

Run: `python3 scripts/check_comment_reasons.py --staged` (after `git add`)
```bash
git add app/src/main/java/com/cheezari/chaptercompanion/AppSettings.kt app/src/test/java/com/cheezari/chaptercompanion/AppSettingsTest.kt
python3 scripts/check_comment_reasons.py --staged
git commit -m "Redact private details from diagnostic reports"
```

---

### Task 2 (`B5`): Exclude OpenRouter API key from Android backups

**Files:**
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/AppSettings.kt:161-214`
- Modify: `app/src/main/res/xml/backup_rules.xml`
- Modify: `app/src/main/res/xml/data_extraction_rules.xml`
- Test: `app/src/test/java/com/cheezari/chaptercompanion/AppSettingsTest.kt`

**Interfaces:**
- Consumes: none.
- Produces:
  - `const val APP_PREFS_NAME = "abcd_prefs"`
  - `const val SECRETS_PREFS_NAME = "abcd_secrets"`
  - `internal fun resolveMigratedSecret(secretValue: String?, legacyValue: String?): Pair<String, Boolean>`

- [ ] **Step 1: Write the failing test in `AppSettingsTest.kt`**

```kotlin
@Test
fun resolveMigratedSecretPrefersNewStoreAndFlagsLegacyCleanup() {
    assertEquals(Pair("new-key", true), resolveMigratedSecret("new-key", "old-key"))
    assertEquals(Pair("old-key", true), resolveMigratedSecret("", "old-key"))
    assertEquals(Pair("old-key", true), resolveMigratedSecret(null, "old-key"))
    assertEquals(Pair("new-key", false), resolveMigratedSecret("new-key", null))
    assertEquals(Pair("", false), resolveMigratedSecret(null, null))
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.cheezari.chaptercompanion.AppSettingsTest.resolveMigratedSecretPrefersNewStoreAndFlagsLegacyCleanup"`
Expected: FAIL with unresolved reference `resolveMigratedSecret`.

- [ ] **Step 3: Implement secret prefs isolation and XML backup rules**

In `AppSettings.kt`:
- Add `APP_PREFS_NAME = "abcd_prefs"`, `SECRETS_PREFS_NAME = "abcd_secrets"`, and `resolveMigratedSecret(secretValue, legacyValue)` returning `(resolvedKey, shouldRemoveLegacy)`.
- In `loadAppPreferences`: read `openrouter_api_key` from both `SECRETS_PREFS_NAME` and `APP_PREFS_NAME`. Call `resolveMigratedSecret`. If `shouldRemoveLegacy`, write the resolved key (when non-blank) to `SECRETS_PREFS_NAME` and remove `openrouter_api_key` from `APP_PREFS_NAME`.
- In `saveAppPreferences`: write `openrouter_api_key` only to `SECRETS_PREFS_NAME`, and remove any legacy copy from `APP_PREFS_NAME`.

In `app/src/main/res/xml/backup_rules.xml`:
```xml
<?xml version="1.0" encoding="utf-8"?>
<full-backup-content>
    <exclude domain="sharedpref" path="abcd_secrets.xml" />
</full-backup-content>
```

In `app/src/main/res/xml/data_extraction_rules.xml`:
```xml
<?xml version="1.0" encoding="utf-8"?>
<data-extraction-rules>
    <cloud-backup>
        <exclude domain="sharedpref" path="abcd_secrets.xml" />
    </cloud-backup>
    <device-transfer>
        <exclude domain="sharedpref" path="abcd_secrets.xml" />
    </device-transfer>
</data-extraction-rules>
```

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.cheezari.chaptercompanion.AppSettingsTest"`
Expected: PASS.

- [ ] **Step 5: Check comment markers and commit**

```bash
git add app/src/main/java/com/cheezari/chaptercompanion/AppSettings.kt app/src/main/res/xml/backup_rules.xml app/src/main/res/xml/data_extraction_rules.xml app/src/test/java/com/cheezari/chaptercompanion/AppSettingsTest.kt
python3 scripts/check_comment_reasons.py --staged
git commit -m "Exclude API key prefs from Android backups"
```

---

### Task 3 (`B2`): Guard AI summary refreshes against empty or cut-off responses

**Files:**
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/OpenRouterClient.kt:59-83`
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/BookScreen.kt:308-322`
- Create: `app/src/test/java/com/cheezari/chaptercompanion/OpenRouterClientTest.kt`

**Interfaces:**
- Consumes: none.
- Produces:
  - `class IncompleteSummaryException(message: String) : RuntimeException(message)`
  - `internal fun parseOpenRouterSummaryResponse(bodyStr: String): String`

- [ ] **Step 1: Write the failing tests in `OpenRouterClientTest.kt`**

```kotlin
package com.cheezari.chaptercompanion

import org.junit.Assert.assertEquals
import org.junit.Test

class OpenRouterClientTest {

    @Test
    fun parseOpenRouterSummaryResponseReturnsValidContent() {
        val body = """
            {"choices":[{"finish_reason":"stop","message":{"content":"Chapter 1\nAlice leaves."}}]}
        """.trimIndent()
        assertEquals("Chapter 1\nAlice leaves.", parseOpenRouterSummaryResponse(body))
    }

    @Test(expected = IncompleteSummaryException::class)
    fun parseOpenRouterSummaryResponseThrowsOnMissingChoices() {
        parseOpenRouterSummaryResponse("""{"choices":[]}""")
    }

    @Test(expected = IncompleteSummaryException::class)
    fun parseOpenRouterSummaryResponseThrowsOnBlankContent() {
        val body = """{"choices":[{"finish_reason":"stop","message":{"content":"   "}}]}"""
        parseOpenRouterSummaryResponse(body)
    }

    @Test(expected = IncompleteSummaryException::class)
    fun parseOpenRouterSummaryResponseThrowsOnLengthFinishReason() {
        val body = """{"choices":[{"finish_reason":"length","message":{"content":"Chapter 1\nCut off"}}]}"""
        parseOpenRouterSummaryResponse(body)
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.cheezari.chaptercompanion.OpenRouterClientTest"`
Expected: FAIL with unresolved reference `parseOpenRouterSummaryResponse`.

- [ ] **Step 3: Implement `parseOpenRouterSummaryResponse` and refresh confirmation**

In `OpenRouterClient.kt`:
- Define `class IncompleteSummaryException(message: String) : RuntimeException(message)`.
- Extract `internal fun parseOpenRouterSummaryResponse(bodyStr: String): String`:
  - Throw `IncompleteSummaryException("Model returned no summary.")` when `choices`, `firstChoice`, or `message` is missing.
  - Throw `IncompleteSummaryException("Model stopped early (response cut off). Keeping previous summary.")` when `firstChoice.optString("finish_reason") == "length"`.
  - Support both `String` and `JSONArray` content parts, then throw `IncompleteSummaryException("Model returned an empty summary.")` when trimmed text is blank.
- Call `parseOpenRouterSummaryResponse(bodyStr)` inside `fetchOpenRouterChapterSummaries`.

In `BookScreen.kt`:
- Add `var showConfirmRefreshSummary by remember(book.id) { mutableStateOf(false) }`.
- On the Refresh summary icon button, set `showConfirmRefreshSummary = true` instead of calling `onGenerateSummary` directly when `book.savedSummaryText.isNotBlank()`.
- Render an `AlertDialog` titled `"Replace existing summary?"` with body `"Refreshing will replace the saved summary for this book."`, confirm button `"Replace"` calling `onGenerateSummary(book.id)`, and dismiss button `"Cancel"`.

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.cheezari.chaptercompanion.OpenRouterClientTest"`
Expected: PASS.

- [ ] **Step 5: Check comment markers and commit**

```bash
git add app/src/main/java/com/cheezari/chaptercompanion/OpenRouterClient.kt app/src/main/java/com/cheezari/chaptercompanion/BookScreen.kt app/src/test/java/com/cheezari/chaptercompanion/OpenRouterClientTest.kt
python3 scripts/check_comment_reasons.py --staged
git commit -m "Reject empty or cut-off AI summary responses"
```

---

### Task 4 (`B3`): Fix spoiler leaks and false headings in summary parser

**Files:**
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/SpoilerSafeSummaryViewer.kt:61-145, 224-599`
- Test: `app/src/test/java/com/cheezari/chaptercompanion/SpoilerSafeSummaryViewerTest.kt`

**Interfaces:**
- Consumes: none.
- Produces: updated `data class ChapterSummarySection(val chapterNumber: Int, val heading: String, val body: String, val positionIndex: Int = chapterNumber)` and updated `findSectionIndexForChapter(sections: List<ChapterSummarySection>, chapterNumber: Int): Int` matching `positionIndex`.

- [ ] **Step 1: Write the failing tests in `SpoilerSafeSummaryViewerTest.kt`**

Add these two tests (keeping existing tests passing):

```kotlin
@Test
fun parseChapterSummarySectionsAssignsMonotonicPositionForRestartedParts() {
    val raw = """
        Part 1
        Chapter 1: Opening
        Start of part one.

        Chapter 2: Climax
        End of part one.

        Part 2
        Chapter 1: Reset
        Should stay locked past chapter 2.
    """.trimIndent()

    val sections = parseChapterSummarySections(raw)
    assertEquals(3, sections.size)
    assertEquals(1, sections[0].positionIndex)
    assertEquals(2, sections[1].positionIndex)
    assertEquals(3, sections[2].positionIndex)
    assertEquals(1, sections[2].chapterNumber)
}

@Test
fun parseChapterSummarySectionsIgnoresBodyLinesStartingWithPart() {
    val raw = """
        Chapter 1: Harbor
        Part of the crew mutinies during the storm.
        Section leaders gather on deck.
    """.trimIndent()

    val sections = parseChapterSummarySections(raw)
    assertEquals(1, sections.size)
    assertEquals("Chapter 1: Harbor", sections[0].heading)
    assertEquals(
        "Part of the crew mutinies during the storm.\nSection leaders gather on deck.",
        sections[0].body
    )
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.cheezari.chaptercompanion.SpoilerSafeSummaryViewerTest"`
Expected: FAIL because `positionIndex` does not exist and `"Part of the crew mutinies"` splits into a heading.

- [ ] **Step 3: Implement position-based locking and strict `headerRegex` in `SpoilerSafeSummaryViewer.kt`**

- Add `val positionIndex: Int = chapterNumber` to `ChapterSummarySection`.
- Tighten `headerRegex` to match only:
  - `(?:Chapter|Part|Section)\s+(?:\d+|[IVXLCDM]+)\b.*` (case-insensitive)
  - `(?:Prologue|Epilogue)(?:\s*[:\-—].*)?$` (case-insensitive)
  - Optional leading `#+\s*` or `\*\*\s*`.
- Assign 1-based monotonic `positionIndex` to every emitted section (`1, 2, 3...`). Keep a standalone `"Part N"` heading without body text folded as context or omit empty standalone part dividers so section indices stay aligned with chapters.
- Update `SpoilerSafeSummaryCard` and `findSectionIndexForChapter` to compare `sec.positionIndex` against `currentChapter` when locking cards, locking dropdown rows, hiding titles, and moving bookmark stepper buttons.

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.cheezari.chaptercompanion.SpoilerSafeSummaryViewerTest"`
Expected: PASS.

- [ ] **Step 5: Check comment markers and commit**

```bash
git add app/src/main/java/com/cheezari/chaptercompanion/SpoilerSafeSummaryViewer.kt app/src/test/java/com/cheezari/chaptercompanion/SpoilerSafeSummaryViewerTest.kt
python3 scripts/check_comment_reasons.py --staged
git commit -m "Lock summaries by position and tighten heading parser"
```

---

### Task 5 (`B6`): Keep audiobook tags and exact final chapter end on export

**Files:**
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/ChapterEngine.kt:421-525`
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/ChapterInjectorScreen.kt:190-200`
- Test: `app/src/test/java/com/cheezari/chaptercompanion/ChapterEngineTest.kt`

**Interfaces:**
- Consumes: `FinalChapter`, `escapeFfmetadataValue`.
- Produces:
  - `internal fun buildChapterFfmetadata(chapters: List<FinalChapter>, totalDurationSeconds: Double?): String`
  - `internal fun buildInjectChapterFfmpegArgs(inputPath: String, metadataPath: String, outputPath: String, extension: String, bookTitle: String, bookAuthor: String, stripVideo: Boolean): List<String>`
  - Updated `suspend fun injectChaptersWithoutReencodeInCache(context: Context, inputFile: File, extension: String, bookTitle: String, bookAuthor: String, chapters: List<FinalChapter>, totalDurationSeconds: Double? = null): Pair<File, String>`

- [ ] **Step 1: Write the failing tests in `ChapterEngineTest.kt`**

```kotlin
@Test
fun buildChapterFfmetadataEndsLastChapterAtTotalDuration() {
    val chapters = listOf(
        FinalChapter(startSeconds = 0.0, title = "Chapter 1"),
        FinalChapter(startSeconds = 120.5, title = "Chapter 2")
    )
    val meta = buildChapterFfmetadata(chapters, totalDurationSeconds = 300.25)
    assertTrue(meta.contains("START=0\nEND=120500"))
    assertTrue(meta.contains("START=120500\nEND=300250"))
    assertTrue(!meta.contains("86400000"))
}

@Test
fun buildInjectChapterFfmpegArgsPreservesSourceMetadataAndChapters() {
    val args = buildInjectChapterFfmpegArgs(
        inputPath = "/tmp/in.mp3",
        metadataPath = "/tmp/meta.txt",
        outputPath = "/tmp/out.mp3",
        extension = "mp3",
        bookTitle = "Dune",
        bookAuthor = "Frank Herbert",
        stripVideo = false
    )
    val mapMetaIdx = args.indexOf("-map_metadata")
    assertEquals("0", args[mapMetaIdx + 1])
    val mapChapIdx = args.indexOf("-map_chapters")
    assertEquals("1", args[mapChapIdx + 1])
    assertTrue(args.contains("title=Dune"))
    assertTrue(args.contains("artist=Frank Herbert"))
    assertTrue(args.contains("-id3v2_version"))
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.cheezari.chaptercompanion.ChapterEngineTest"`
Expected: FAIL with unresolved references `buildChapterFfmetadata` and `buildInjectChapterFfmpegArgs`.

- [ ] **Step 3: Implement helpers and update callers in `ChapterEngine.kt` and `ChapterInjectorScreen.kt`**

- `buildChapterFfmetadata`: emit `;FFMETADATA1` with `[CHAPTER]` blocks. Last chapter `END` is `(totalDurationSeconds * 1000.0).toLong().coerceAtLeast(startMs + 1000L)` when `totalDurationSeconds` is finite and positive, else `startMs + 60_000L`.
- `buildInjectChapterFfmpegArgs`: use `-map_metadata 0`, `-map_chapters 1`, `-metadata title=<bookTitle>` (when non-blank), `-metadata artist=<bookAuthor>` (when non-blank), `-c copy`, and `-id3v2_version 3` for `mp3`. Add `-map 0:a` only when `stripVideo == true`.
- Update `ChapterInjectorScreen.kt` to pass `totalDurationSeconds = totalDurationSeconds` into `injectChaptersWithoutReencodeInCache`.

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.cheezari.chaptercompanion.ChapterEngineTest"`
Expected: PASS.

- [ ] **Step 5: Check comment markers and commit**

```bash
git add app/src/main/java/com/cheezari/chaptercompanion/ChapterEngine.kt app/src/main/java/com/cheezari/chaptercompanion/ChapterInjectorScreen.kt app/src/test/java/com/cheezari/chaptercompanion/ChapterEngineTest.kt
python3 scripts/check_comment_reasons.py --staged
git commit -m "Keep source tags and exact final chapter end on export"
```

---

### Task 6 (`B1` + `P0`): Add Room database, entities, DAOs, and safe JSON migration

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `build.gradle.kts`
- Modify: `app/build.gradle.kts`
- Modify: `app/proguard-rules.pro`
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/LibraryStore.kt`
- Create: `app/src/main/java/com/cheezari/chaptercompanion/AbcdDatabase.kt`
- Create: `app/src/main/java/com/cheezari/chaptercompanion/LibraryRepository.kt`
- Create: `app/src/test/java/com/cheezari/chaptercompanion/LibraryMigrationTest.kt`

**Interfaces:**
- Consumes: `SavedBookRecord`, `FinalChapter`, `ExportRecord`.
- Produces:
  - `sealed interface LegacyLibraryParseResult` (`data class Success(val books: List<SavedBookRecord>)`, `data class Corrupt(val reason: String)`)
  - `fun parseLegacyLibraryJson(rawText: String): LegacyLibraryParseResult`
  - `@Database(...) abstract class AbcdDatabase : RoomDatabase` with `abstract fun libraryDao(): LibraryDao`
  - `BookEntity`, `BookFileEntity`, `BookChapterEntity` (no `summaryText`), `ListeningEventEntity`, `HardcoverLinkEntity`, `PendingSyncEntity` (includes `hasRemoteConflict`), `ExportRecordEntity`
  - `class LibraryRepository(private val context: Context, private val database: AbcdDatabase)` with `suspend fun loadAllBooks(): List<SavedBookRecord>`, `suspend fun migrateLegacyJsonIfNeeded(): MigrationOutcome`, `suspend fun upsertBook(record: SavedBookRecord)`, `suspend fun replaceAllBooks(records: List<SavedBookRecord>)`, `suspend fun deleteBook(bookId: String)`

- [ ] **Step 1: Update Gradle files for Room `2.8.5`, KSP `2.3.16`, and Lifecycle `2.8.7`**

In `gradle/libs.versions.toml`:
- Add versions: `ksp = "2.3.16"`, `room = "2.8.5"`, `lifecycle = "2.8.7"`.
- Add libraries: `androidx-lifecycle-viewmodel-compose`, `androidx-lifecycle-viewmodel-savedstate`, `androidx-room-runtime`, `androidx-room-ktx`, `androidx-room-compiler`.
- Add plugin: `ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }`.
- In `build.gradle.kts`, add `alias(libs.plugins.ksp) apply false`.
- In `app/build.gradle.kts`, add `alias(libs.plugins.ksp)` (do NOT add `org.jetbrains.kotlin.android` or `kapt`), `implementation(libs.androidx.room.runtime)`, `implementation(libs.androidx.room.ktx)`, `ksp(libs.androidx.room.compiler)`, `implementation(libs.androidx.lifecycle.viewmodel.compose)`, and `implementation(libs.androidx.lifecycle.viewmodel.savedstate)`.
- In `app/proguard-rules.pro`, keep existing FFmpegKit rules and add `-keep class * extends androidx.room.RoomDatabase { *; }`.

- [ ] **Step 2: Write the failing tests in `LibraryMigrationTest.kt`**

Test pure JSON parsing and entity mapping:
- `parseLegacyLibraryJsonParsesValidArray`
- `parseLegacyLibraryJsonReturnsSuccessEmptyForBlankText`
- `parseLegacyLibraryJsonReturnsCorruptForInvalidJson`
- `bookRecordRoundTripsThroughRoomEntitiesKeepingSavedSummaryText`
- `savedBookRecordJsonRoundTripsNewPortableFieldsAndAcceptsLegacyV1`

- [ ] **Step 3: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.cheezari.chaptercompanion.LibraryMigrationTest"`
Expected: FAIL with unresolved references.

- [ ] **Step 4: Implement `AbcdDatabase.kt`, `LibraryRepository.kt`, and `LibraryStore.kt` updates**

- Create Room entities in `AbcdDatabase.kt` matching the spec:
  - `BookEntity`: `id` (PK), `title`, `author`, `sourceFileName`, `sourceExtension`, `coverFilePath`, `audioState` (`"PLAYABLE"` or `"SUMMARY_ONLY"`, default `"SUMMARY_ONLY"`), `lastListenedChapter`, `highestUnlockedChapter`, `currentPositionMs`, `syncSummariesWithPlayback`, `savedSummaryText`, `totalDurationSeconds`, `listeningSpeedOverride`, `isRead`, `updatedAtMillis`.
  - `BookFileEntity`: `id` (PK), `bookId` (FK cascade), `uri`, `orderIndex`, `durationMs`.
  - `BookChapterEntity`: `id` (PK), `bookId` (FK cascade), `orderIndex`, `title`, `startMs`, `endMs` (no `summaryText`).
  - `ListeningEventEntity`: `id` (PK), `bookId` (FK cascade), `eventType`, `fromPositionMs`, `toPositionMs`, `timestampMs`, `triggerSource`.
  - `HardcoverLinkEntity`: `bookId` (PK, FK cascade), `hardcoverBookId`, `hardcoverEditionId`, `editionAudioSeconds`, `editionPages`, `hardcoverUserBookId`, `hardcoverReadId`, `lastSyncedFraction`.
  - `PendingSyncEntity`: `id` (PK), `bookId` (FK cascade), `progressFraction`, `statusId`, `queuedAtMs`, `attemptCount`, `hasRemoteConflict`.
  - `ExportRecordEntity`: `id` (PK), `bookId` (FK cascade), `exportedAtMillis`, `fileLabel`, `chapterCount`.
- Add optional default fields to `SavedBookRecord`: `audioState: String = "SUMMARY_ONLY"`, `currentPositionMs: Long = 0L`, `highestUnlockedChapter: Int = lastListenedChapter`, `syncSummariesWithPlayback: Boolean = true`. Preserve v1 JSON compatibility on import and omit device-specific `BookFile` SAF URIs, API keys, and tokens on export.
- In `LibraryRepository.migrateLegacyJsonIfNeeded()`:
  - Check `abcd_prefs` boolean `"room_migrated_from_json"`.
  - If false and `abcd_library_books.json` exists, read and call `parseLegacyLibraryJson`.
  - On `Corrupt`: copy to `abcd_library_books.corrupt.<timestamp>.json`, never overwrite original file, return `MigrationOutcome.Failed(message)`.
  - On `Success`: insert all books/chapters/export records inside one Room transaction, set `"room_migrated_from_json" = true`, keep original JSON file untouched as fallback, return `MigrationOutcome.Migrated(books.size)`.
- Run all Room writes on `Dispatchers.IO`.

- [ ] **Step 5: Run tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.cheezari.chaptercompanion.LibraryMigrationTest" --tests "com.cheezari.chaptercompanion.LibraryBackupTest"`
Expected: PASS.

- [ ] **Step 6: Check comment markers and commit**

```bash
git add gradle/libs.versions.toml build.gradle.kts app/build.gradle.kts app/proguard-rules.pro app/src/main/java/com/cheezari/chaptercompanion/AbcdDatabase.kt app/src/main/java/com/cheezari/chaptercompanion/LibraryRepository.kt app/src/main/java/com/cheezari/chaptercompanion/LibraryStore.kt app/src/test/java/com/cheezari/chaptercompanion/LibraryMigrationTest.kt
python3 scripts/check_comment_reasons.py --staged
git commit -m "Add Room database and safe legacy JSON migration"
```

---

### Task 7 (`B7` + `L1`): Extract `AbcdAppViewModel` and keep staged audio across rotation and picker kills

**Files:**
- Create: `app/src/main/java/com/cheezari/chaptercompanion/AbcdAppViewModel.kt`
- Create: `app/src/test/java/com/cheezari/chaptercompanion/AbcdAppViewModelTest.kt`
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/ChapterInjectorScreen.kt:103-112`
- Modify: `app/src/main/java/com/cheezari/chaptercompanion/MainActivity.kt`

**Interfaces:**
- Consumes: `LibraryRepository`, `AppPreferencesState`, `SavedBookRecord`, `clearEphemeralInjectorCache`.
- Produces:
  - `sealed interface AppScreen` (`Library`, `Book(bookId)`, `ChapterInjector(targetBookId)`, `Settings`)
  - `data class InjectorStagingState(...)`
  - `class AbcdAppViewModel(application: Application, private val savedStateHandle: SavedStateHandle) : AndroidViewModel(application)`

- [ ] **Step 1: Write the failing tests in `AbcdAppViewModelTest.kt`**

Test pure screen serialization and staging transition helpers:
- `encodeAndDecodeAppScreenPreservesBookAndInjectorTargets`
- `exitInjectorClearsStagingAndReturnsToLibrary`
- `configurationChangeDoesNotMarkStagingForDeletion`

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.cheezari.chaptercompanion.AbcdAppViewModelTest"`
Expected: FAIL with unresolved references.

- [ ] **Step 3: Implement `AbcdAppViewModel.kt` and update `ChapterInjectorScreen.kt` and `MainActivity.kt`**

- Create `AbcdAppViewModel` holding `StateFlow<AbcdUiState>`, backed by `LibraryRepository` and `SavedStateHandle` keys for `screen_type`, `screen_book_id`, `pending_probe_book_id`, `staged_input_path`, `staged_output_path`, and injector metadata.
- Run `migrateLegacyJsonIfNeeded()` on initialization on `Dispatchers.IO`; surface any `MigrationOutcome.Failed` message via snackbar event flow without overwriting `abcd_library_books.json`.
- Remove `DisposableEffect(Unit) { onDispose { clearEphemeralInjectorCache(context) } }` from `ChapterInjectorScreen.kt`.
- Delete staged injector cache only on explicit exit (`viewModel.exitChapterInjector()`), after successful export save, or in `AbcdAppViewModel.onCleared()`.
- Keep `MainActivity.kt` focused on Activity lifecycle, Compose root, and SAF launchers forwarding results to `AbcdAppViewModel`.

- [ ] **Step 4: Run full verification suite**

Run:
```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```
Expected: All unit tests pass, lint completes with no new errors, and debug APK builds.

Also verify release R8 shrinking with Room and KSP:
```bash
./gradlew :app:assembleRelease
```
Expected: Release APK builds cleanly (unsigned if no local keystore is present).

- [ ] **Step 5: Check comment markers and commit**

```bash
git add app/src/main/java/com/cheezari/chaptercompanion/AbcdAppViewModel.kt app/src/main/java/com/cheezari/chaptercompanion/ChapterInjectorScreen.kt app/src/main/java/com/cheezari/chaptercompanion/MainActivity.kt app/src/test/java/com/cheezari/chaptercompanion/AbcdAppViewModelTest.kt
python3 scripts/check_comment_reasons.py --staged
git commit -m "Extract AbcdAppViewModel and keep injector state"
```
