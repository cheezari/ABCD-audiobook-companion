# ABCD Voice-Inspired Redesign Spec

Date: 2026-12-26

## Intent

Align ABCD with Voice Audiobook Player's calm, expressive design while focusing the daily flow on spoiler-safe chapter summaries, minimal cache usage, and audiobook metadata with listening-speed duration estimates.

## Core Principles

- **Summaries first:** Library opens directly to saved books and spoiler-safe summaries. No bottom tab bar.
- **Minimal cache:** Library stores only lightweight metadata (title, author, cover thumbnail, total length, chapters with durations, bookmark, summary text, and optional speed override). It stores no audio files.
- **Ephemeral Chapter Injector:** Audio staged for silence detection or lossless `-c copy` injection lives in `cacheDir/ephemeral_injector/`. Cleanup runs after export, on screen exit, on app start, and on app close.
- **Two-voice typography:** Serif (`FontFamily.Serif` via `.bookText()`) for page headings, book titles, authors, and chapter titles. Sans-serif with tabular numerals (`.tabular()`) for timestamps, durations, counts, and controls.
- **Scoped cover accents:** Cover-extracted colors tint only the Library hero card and Book Page through `CoverTheme`. Library chrome, Chapter Injector, and Settings keep the app palette (or Dynamic Color on Android 12+).
- **Stable Material 3 `1.4.0`:** Use stable Material 3 components plus custom helpers in `ExpressiveComponents.kt`. Add no new dependencies.

## Pages

### 1. Library (Home)

- Top bar: search pill (when books exist), Chapter Injector waveform icon button, Settings gear icon button.
- Cover-tinted hero card (`CoverTheme`) for the active unread book: cover art, serif title/author, chapter progress, speed-adjusted total length, and `Open Summaries` button.
- Swipe right marks a book Read or Unread. Read books move into a bottom `Read` section. Swipe left opens a Delete confirmation sheet.
- Segmented saved-book rows with cover art, title, author, chapter progress, and length. Tap opens Book Page; `⋮` or long-press opens Book Actions Sheet (edit metadata, scan audio metadata, open Chapter Injector, mark read/unread, remove book with confirmation).
- Extended `+ Add` FAB opens Add Book Sheet: `From Audiobook File` (direct SAF probe without keeping audio) or `Enter Manually` (Open Library cover lookup).

### 2. Book Page (Metadata & Spoiler-Safe Summaries)

- Wrapped in `CoverTheme` with a subtle `AuroraBackground`.
- Top bar: back arrow to Library, `⋮` Book Actions Sheet.
- Compact header: cover art, serif title, author.
- Metadata pill row: chapter count pill (or `No chapters — Inject` link when empty) and tappable listening-speed + adjusted length pill (`1.5× • 9h 35m`).
- Tapping the speed pill opens `ListeningSpeedSheet` (`1.0×` to `2.5×`, `0.05×` step, slider, `-`/`+` buttons, presets `1.0×`, `1.25×`, `1.5×`, `1.75×`, `2.0×`, `2.5×`, live adjusted total length and time saved, and reset-to-default action).
- Changing speed on a book stores `listeningSpeedOverride` on that book only. Setting it back to the default clears the override to `null`. Other books are not affected.
- Spoiler-safe summary pager:
  - Bookmark stepper bar (`-` / `+`) and quick-jump chapter dropdown control `lastListenedChapter`. Locked chapters in the dropdown hide their titles.
  - Horizontal chapter pager (`HorizontalPager`) shows one chapter card at a time.
  - Read chapters (`<= bookmark`): number badge, serif chapter title, trailing speed-adjusted duration (when matched), and summary body.
  - Locked chapters (`> bookmark`): muted surface, lock badge, generic `Chapter N` label (title hidden), speed-adjusted duration (when matched), and explicit tap-to-reveal lock button.

### 3. Chapter Injector (Separate Ephemeral Tool)

- Standalone screen in the app palette, reached from the Library top bar or a book with zero chapters.
- Picks an audio file into `ephemeral_injector/`, runs silence detection (`-20 dB`, `2s` defaults) with `SplitActionButton` and Detection Options Sheet, shows `ExpressiveWaveProgress`, and lists segmented marker rows.
- Tapping a marker row opens Edit Marker Sheet (`-1s`/`+1s` nudges, presets, custom title). `+ Add Break` opens a compact timestamp sheet.
- Sticky `Export Chapters` button computes sequential chapters with durations, runs lossless `-c copy` injection (`-map 0:a` fallback when needed), saves via SAF, deletes staged temp files immediately, and offers to save metadata + chapter durations (never audio) to Library.

### 4. Settings

- `LargeTopAppBar` with back arrow and `AuroraBackground`, in the app palette only.
- **Appearance island:** theme mode (`System`/`Light`/`Dark`), color swatches (presets + Dynamic Color on API 31+), `Match book cover color` switch.
- **Listening & Summaries island:** `Default Listening Speed` row (opens `ListeningSpeedSheet` for `defaultListeningSpeed`), `OpenRouter API Key` row (input sheet), `Use free models only` switch, `Summary Style` selector (`Bullets`, `Companion`, `Custom`) with custom prompt sheet, and `Network Options` row (retries/timeout sheet).
- **Chapter Injector Defaults island:** preset chips and `-`/`+` steppers for noise threshold (`-80..0 dB`) and minimum silence (`1..60s`).
- **Storage & Diagnostics island:** cache size row with clear confirmation sheet, and `Copy Diagnostics` row when logs or errors exist.

## Privacy and Safety Rules

- Never log API keys, book titles, authors, file paths, SAF URIs, or summary text.
- Never show chapter titles, plot details, or summary bodies past `lastListenedChapter` before explicit unlock.
- Preserve audio streams with `-c copy` and strip cover art only as a compatibility fallback.
