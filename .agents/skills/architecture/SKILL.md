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
| `MainActivity.kt` | App entry point (`ChapterDecoderRoot`), tab navigation (`Chapterizer`, `Library`, `Settings`), top-level state, and orchestration. |
| `ChapterizerTab.kt` | Chapterizer UI for file selection, silence controls, inline curation, manual breaks, and export progress. |
| `ExpressiveComponents.kt` | Shared Material 3 Expressive UI primitives used across tabs. |
| `ChapterEngine.kt` | Metadata inspection, silence detection (`ffmpeg-kit-audio`), timestamp parsing, sequential numbering, and lossless MP3/M4B muxing. |
| `SpoilerSafeSummaryViewer.kt` | Summary parsing (`parseChapterSummarySections`) and spoiler-gated Compose card (`SpoilerSafeSummaryCard`). |
| `LibraryStore.kt` | Local JSON persistence (`abcd_library_books.json`), cover caching, OpenLibrary cover fetch, and cache size/cleanup helpers. |
| `AppSettings.kt` | `AppPreferencesState`, SharedPreferences load/save, numeric validation, retry helper, clipboard, and diagnostic report formatting. |
| `Theme.kt` | `AbcdTheme`, `ExpressiveMotion`, `ExpressiveShapes`, typography, `bouncyPress`, `tabular()`, and Palette cover-seed extraction. |

## Boundary rules

- Keep pure logic (`formatHms`, `parseTimestampInput`, `computeFinalChapters`, `parseChapterSummarySections`, `validateIntRange`) free of Android framework dependencies so JVM unit tests stay fast.
- Keep FFmpeg execution, OpenLibrary network calls, and file I/O off the main thread (`Dispatchers.IO`).
- Keep `gradle/libs.versions.toml` as the place for new dependency versions when adding libraries. Avoid adding libraries with overlapping capabilities.
- Never put API keys or user-entered secrets into `LibraryStore`, diagnostic reports, or logs.
- Keep `ui/theme/*` template files unused or remove them only in a dedicated cleanup commit—do not duplicate theme tokens across both `Theme.kt` and `ui/theme/Theme.kt`.
