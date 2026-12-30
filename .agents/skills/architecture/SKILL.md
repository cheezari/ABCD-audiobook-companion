---
name: architecture
description: ABCD single-module structure, file responsibilities, and dependency boundaries. Use before adding files, moving code, introducing packages, or changing Gradle dependencies.
---

# ABCD architecture

Product scope and defaults live in [docs/PROJECT_SPEC.md](../../../docs/PROJECT_SPEC.md).

## Single-module layout

ABCD is currently one Android module (`:app`) in package `com.cheezari.chaptercompanion`. Keep it single-module until real scale justifies splitting.

| File | Responsibility |
|---|---|
| `MainActivity.kt` | Activity lifecycle, Compose root (`ChapterDecoderRoot`), `AbcdTheme`, `BackHandler`, snackbar/install events, and SAF launchers forwarding to `AbcdAppViewModel`. |
| `AbcdAppViewModel.kt` | Screen navigation state (`SavedStateHandle`), injector staging lifecycle, library/summary/backup/update orchestration, and startup Room migration. |
| `LibraryScreen.kt` | Home screen with search pill, hero card, swipe actions, Read section, Add Book sheet, and Book Actions sheet. |
| `BookScreen.kt` | Cover-tinted book page with metadata pills, listening speed sheet, summary generation, full-screen Edit Summary dialog (`Copy Prompt`, `Paste`, `Clear` with Undo), and spoiler-safe summary pager. |
| `PlayerScreen.kt` | Cover-tinted player screen with transport controls, chapter list sheet, listening history sheet, and synced summary card. |
| `ChapterInjectorScreen.kt` | Standalone ephemeral silence-detection, marker editing, and lossless export tool. |
| `ChapterInjectorReview.kt` | Pure review state helpers for approving, rejecting, nudging, renaming, and exporting silence flags. |
| `SettingsScreen.kt` | Rounded settings islands for Appearance, Listening & Summaries, Chapter Injector Defaults, Library Backup, Updates, and Storage & Diagnostics. |
| `ExpressiveComponents.kt` | Shared Material 3 UI primitives and `ListeningSpeedSheet`. |
| `PlaybackService.kt` | Foreground `MediaLibraryService` managing `ExoPlayer`, `LoudnessEnhancer`, chapter watching, and Room listening-progress saves. |
| `PlaybackController.kt` | Lifecycle-managed `MediaController` wrapper exposing `PlaybackUiState` and player commands to the app. |
| `PlaybackLogic.kt` | Pure playback math for chapter lookup, synced summary unlocks, auto-rewind, seek clamping, and chapter jumps. |
| `ChapterEngine.kt` | Metadata probing (`FFprobeKit`), speed math, silence detection, timestamp parsing, sequential numbering, and lossless MP3/M4B muxing. |
| `SpoilerSafeSummaryViewer.kt` | Summary parsing (strips `**`, intro chatter, and code fences), chapter duration matching, quick-jump menu, and spoiler-gated `HorizontalPager`. |
| `AbcdDatabase.kt` | Room database (`AbcdDatabase`), entities (`Book`, `BookFile`, `BookChapter`, `ListeningEvent`, `HardcoverLink`, `PendingSync`, `ExportRecord`), and DAOs. |
| `LibraryRepository.kt` | Room persistence facade, transactional saves, and safe first-launch migration from `abcd_library_books.json`. |
| `LibraryStore.kt` | Library data models, legacy JSON parser (`LegacyLibraryParseResult`), JSON backup export/import, cover caching, Open Library cover fetch, and cache size/cleanup helpers. |
| `AppSettings.kt` | `AppPreferencesState`, OpenRouter and external AI prompt builders, SharedPreferences load/save (with backup-excluded `abcd_secrets`), retry helper, clipboard read/write, and redacted diagnostic report formatting. |
| `OpenRouterClient.kt` | OpenRouter chat-completions client (`temperature = 0.3`, system/user messages). |
| `AppUpdater.kt` | GitHub Releases update checker, APK downloader, and package installer helper. |
| `Theme.kt` | `AbcdTheme`, scoped `CoverTheme`, `ExpressiveMotion`, `ExpressiveShapes`, typography, `bouncyPress`, `tabular()`, `bookText()`, and cached Palette cover-seed extraction. |

## Boundary rules

- Keep pure logic (`formatHms`, `parseTimestampInput`, `computeFinalChapters`, `parseChapterSummarySections`, `partitionLibraryBooks`, `buildOpenRouterSummaryPrompts`) free of Android framework dependencies so JVM unit tests stay fast.
- Keep FFmpeg execution, Open Library network calls, OpenRouter calls, and file I/O off the main thread (`Dispatchers.IO`).
- Keep `gradle/libs.versions.toml` as the place for new dependency versions when adding libraries. Avoid adding libraries with overlapping capabilities.
- Never put API keys or user-entered secrets into `LibraryStore`, diagnostic reports, or logs.
- Define all theme tokens in `Theme.kt`. Do not re-add Android Studio `ui/theme/*` template files.
