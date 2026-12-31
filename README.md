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

## How It Works

1. Add an `.mp3` or `.m4b` audiobook file, or enter a book title manually.
2. Open the book to set your listening speed and current chapter bookmark.
3. Generate or paste chapter summaries, then swipe through spoiler-safe recap cards.
4. Open **Chapter Injector** when a file needs chapter markers, then export losslessly.

## Feature Status

### Implemented (Available Now)

- **Spoiler-safe chapter summaries:** Swipe through chapter recaps that stay locked past your current bookmark until you unlock them.
- **AI and manual recaps:** Generate summaries with OpenRouter (`Bullets`, `Companion`, `Premium`, or `Custom`), or copy a prompt, paste, and undo in the full-screen editor.
- **Listening speed calculator:** Set a global or per-book speed (`1.0×`–`2.5×`) to see real book and chapter lengths.
- **Lossless chapter injector:** Find silence pauses and add missing chapters to `.mp3` and `.m4b` files without re-encoding or storing your audio.
- **Clean Material 3 library:** Search by title or author, swipe to mark books Read or remove them, and enjoy cover-tinted themes.
- **Backups and in-app updates:** Export or restore your library as JSON and check for updates inside Settings.

### In Progress (In Testing — Phase 1)

- Built-in local audiobook player (`MP3`, `M4B`, `M4A`, `OGG`, `OPUS`) with lock-screen and Bluetooth controls.
- Unified vertical swipe between Playback and spoiler-safe Summaries, with completion-only unlocking, chapter-count mismatch auto-unlink, and a `+/-` chapter link offset sheet.
- Segmented rounded-corner chapter bars with animated active-chapter prominence, chapter times above and book times below, `%` toggle for Chapter/Book unadjusted times, blended Player-to-Summaries gradient, and swipe-down exit.
- Grouped Library (**Books**, **Summaries**, and **Read**) with filter/sort controls, smooth navigation and button animations, and a hero card that stays on your last played book until you press Play.
- Custom cover art picking (gallery, clipboard paste, reset to embedded cover, or multiple Open Library choices) with live accent preview, color and glow intensity slider, and unified current-book cover theming (Dynamic Color / Terracotta fallback).
- Separate **Listening** and **Summaries** Settings sections with the **Premium** summary style, volume boost haptics, and an OpenRouter setup guide dialog.
- Chapter Injector opens from the Player with the active audio staged, edits existing chapters beside silence suggestions, and adds metadata editing, AI chapter count estimate, and `1×`–`2×` preview speed.
- Easy file relinking when an audiobook moves, without losing your summaries.

## Implementation Timeline

| Phase | Focus | Status | What Listeners Get |
| --- | --- | --- | --- |
| **Phase 0** | Foundation & Safety | Complete | Safer backups, redacted diagnostics, better AI/export guards, and Room storage. |
| **Phase 1** | Core Player & Synced Summaries | In Testing | Built-in playback, synced/unlinkable summaries, relink flow, and audio flag review. |
| **Phase 2** | Hardcover Sync | Planned | Automatic percentage-based progress sync with remote-first conflict prompts. |
| **Phase 3** | Folder Scan & Multi-File MP3 | Planned | Automatic folder discovery and seamless playback across multi-file MP3 books. |
| **Phase 4** | Android Auto | Planned | Car controls and book-only browsing without leaking locked chapter titles. |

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
