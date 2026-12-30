<p align="center">
  <img src="logo.jpeg" alt="ABCD — Audiobook Chapter Decoder logo" width="160" />
</p>

<h1 align="center">ABCD — Audiobook Chapter Decoder</h1>

<p align="center">
  Read spoiler-safe chapter recaps, track listening speeds, and inject lossless audiobook chapters on Android.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3DDC84?logo=android&logoColor=white" alt="Android 7.0+ (API 24)" />
  <img src="https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.2.10" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose Material 3" />
  <img src="https://img.shields.io/badge/FFmpeg-%2Dc%20copy-007808?logo=ffmpeg&logoColor=white" alt="FFmpeg -c copy" />
</p>

## Overview

ABCD is an Android companion for audiobook listeners, inspired by [Voice Audiobook Player](https://github.com/PaulWoitaschek/Voice). Today it helps you read spoiler-safe chapter recaps, calculate speed-adjusted chapter lengths, back up your library, and add missing chapter markers to `.mp3` and `.m4b` files without losing audio quality.

ABCD is also growing into a full local audiobook player. Upcoming phases add built-in playback, Hardcover progress sync, folder scanning for multi-file MP3 books, and Android Auto support.

## Feature Status

### Implemented (Available Now)

#### Library

- Opens directly to your saved books with a cover-tinted card for your active book.
- Lets you search by title or author, swipe right to mark Read or Unread, and swipe left to remove.
- Groups finished books in a **Read** section at the bottom.
- Stores your library in a local Room database with automatic migration from older JSON libraries.
- Reads title, author, cover art, length, and embedded chapters directly from your device without storing audio files.
- Supports manual book entry with Open Library cover lookup.

#### Spoiler-Safe Chapter Summaries

- Shows a horizontal chapter pager with a bookmark stepper and quick-jump menu.
- Locks chapter titles, events, and summaries past your current chapter until you tap the lock icon.
- Generates chapter summaries with OpenRouter (`Bullets`, `Companion`, and `Custom` prompt styles).
- Protects existing summaries when an AI refresh returns an empty or cut-off response.
- Opens a full-screen **Edit Summary** dialog with **Copy Prompt**, one-tap **Paste**, **Clear** with **Undo**, and a live chapter count.
- Cleans up stray Markdown bold markers, intro chatter, and code fences automatically.
- Calculates listening speeds from `1.0×` to `2.5×` (`0.05×` steps) with live book and chapter lengths, plus per-book overrides.

#### Lossless Chapter Injector

- Runs as a standalone tool from the Library top bar or from a book without chapters.
- Detects silence pauses locally (defaults: `-20 dB`, `2 s` minimum silence).
- Lets you toggle, nudge, add, and rename chapter markers before export.
- Exports chapters losslessly with `-c copy` (no re-encoding) while keeping source metadata tags and exact final chapter length.
- Falls back to `-map 0:a` automatically when embedded cover art blocks muxing.
- Deletes all staged temporary audio files on export, exit, start, and close.

#### Design, Backups & Updates

- Supports System, Light, and Dark Material 3 themes.
- Offers five accent presets, Android 12+ Dynamic Color, and scoped cover-art tinting.
- Exports and imports your saved library as a JSON backup file.
- Checks GitHub Releases for app updates right inside **Settings** (stable and optional beta channels).

### In Progress (Up Next — Phase 1)

- Built-in local audiobook player (`MP3`, `M4B`, `M4A`, `OGG`, `OPUS`) with background, lock-screen, and Bluetooth controls.
- Playback-synced spoiler-safe summaries with a per-book unlink toggle and listening history.
- Playable vs. Summary-only book states with easy file relinking when a file moves.
- Audio-guided flag review inside the Chapter Injector.

### Planned for Later

- **Phase 2 — Hardcover Sync:** Personal Access Token setup, book and edition linking, percentage-based progress sync, remote-first conflict checks (safe alongside KOReader), and an offline retry queue.
- **Phase 3 — Folder Scanning & Multi-File MP3 Books:** Persistent folder scanning, natural-sorted multi-file MP3 playback, and safe fallback to Summary-only if files move.
- **Phase 4 — Android Auto:** Car playback and book-only browsing with spoiler-safe chapter labels and a current-chapter progress bar.

## Implementation Timeline

| Phase | Focus | Status | What Listeners Get |
| --- | --- | --- | --- |
| **Phase 0** | Foundation & Safety | Complete | Safer backups, redacted diagnostics, better AI/export guards, and Room storage. |
| **Phase 1** | Core Player & Synced Summaries | Next | Built-in playback, synced/unlinkable summaries, relink flow, and audio flag review. |
| **Phase 2** | Hardcover Sync | Planned | Automatic percentage-based progress sync with remote-first conflict prompts. |
| **Phase 3** | Folder Scan & Multi-File MP3 | Planned | Automatic folder discovery and seamless playback across multi-file MP3 books. |
| **Phase 4** | Android Auto | Planned | Car controls and book-only browsing without leaking locked chapter titles. |

## How It Works

1. Add an `.mp3` or `.m4b` audiobook file, or enter a book title manually.
2. Open the book to set your listening speed and current chapter bookmark.
3. Generate or paste chapter summaries, then swipe through spoiler-safe recap cards.
4. Open **Chapter Injector** when a file needs chapter markers, then export losslessly.

## Privacy

- Audio probing, silence detection, and chapter muxing run locally on your device.
- No audiobook audio files stay in cache.
- ABCD sends prompts to OpenRouter only when you ask for a summary.
- API keys stay on your device and are excluded from Android cloud backups and JSON library exports.
- Diagnostic reports exclude API keys, book titles, authors, file paths, SAF URIs, and summary text.

## Build & Run

### Requirements

- Android Studio
- JDK 25 (required by `gradle/gradle-daemon-jvm.properties`; app bytecode targets Java 11)
- Android 7.0 or newer (API 24+)

### Gradle Commands

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

Debug builds use the `.debug` application ID suffix, so they install side-by-side with signed release APKs.

### Optional AI Summaries

Add an OpenRouter API key in **Settings** to generate chapter summaries. ABCD stores the key only on the device. Free-model routing (`openrouter/free`) is on by default.

## Project Structure

All app source files live in `app/src/main/java/com/cheezari/chaptercompanion/`.

- Source file map and boundaries: [.agents/skills/architecture/SKILL.md](.agents/skills/architecture/SKILL.md)
- Product scope and defaults: [docs/PROJECT_SPEC.md](docs/PROJECT_SPEC.md)
- Player & Hardcover design spec: [docs/superpowers/specs/2026-12-29-audiobook-player-hardcover-design.md](docs/superpowers/specs/2026-12-29-audiobook-player-hardcover-design.md)
- Planned work and backlog: [docs/BACKLOG.md](docs/BACKLOG.md)
- Past decisions: [docs/DECISIONS.md](docs/DECISIONS.md)
