---
name: format-and-test
description: Running builds, lint, and unit tests, and writing Kotlin tests in ABCD. Use when adding or changing tests, before committing, or when verifying that a change is done.
---

# Formatting and testing

## Formatting

- ABCD does not yet use Spotless/ktfmt. Match existing file style (4-space indentation, trailing commas avoided or consistent with the edited file).
- Check added/changed comments before committing: `python3 scripts/check_comment_reasons.py --staged`.
- Run Android Lint after UI/manifest/resource changes: `./gradlew :app:lintDebug`.

## Running checks

Start narrow, then broaden:

- One unit test class: `./gradlew :app:testDebugUnitTest --tests "com.cheezari.chaptercompanion.ChapterEngineTest"`
- All unit tests: `./gradlew :app:testDebugUnitTest`
- Build debug APK: `./gradlew :app:assembleDebug`
- Lint: `./gradlew :app:lintDebug`

If a command cannot run in your environment, say why and print the exact command for the user.

## Writing tests

- Cover changed behavior in pure Kotlin first (`ChapterEngine.kt`, `SpoilerSafeSummaryViewer.kt`, `AppSettings.kt`, `LibraryStore.kt` JSON serialization).
- Every bug fix gets a regression test.
- Priority areas without tests yet:
  - `formatHms`, `parseTimestampInput`, `computeFinalChapters` (chronological sorting, skipped unchecked pauses, sequential numbering)
  - `parseChapterSummarySections` (headers, Prologue/Epilogue, blank lines, spoiler chapter number extraction)
  - `validateIntRange` and `executeWithRetry`
  - `SavedBookRecord.toJson` / `fromJson` round-trips
- Use JUnit 4 (already configured in `app/build.gradle.kts`) with clear, descriptive test names. Do not add new test dependencies without asking.
