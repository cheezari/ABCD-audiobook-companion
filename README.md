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

ABCD is a summaries-first Android companion for **Voice Audiobook Player**. It reads audiobook metadata and chapter lengths directly over Storage Access Framework without caching audio. It generates spoiler-safe chapter recaps and includes a separate lossless Chapter Injector for `.mp3` and `.m4b` files.

## Features

### Summaries-First Library

- Opens directly to your saved books with a cover-tinted hero card for the active book.
- Searches by title or author, swipes right to mark Read or Unread, and swipes left to remove.
- Groups finished books in a bottom **Read** section.
- Reads title, author, cover art, duration, and embedded chapters via `FFprobeKit` without storing audio.
- Supports manual book entry with Open Library cover lookup.

### Book Page & Spoiler-Safe Summaries

- Displays a horizontal chapter pager (`HorizontalPager`) with a bookmark stepper and quick-jump menu.
- Hides chapter titles, events, and summaries past your current bookmark until you tap the lock icon.
- Generates chapter summaries through OpenRouter with three prompt styles: **Bullets**, **Companion**, and **Custom**.
- Lets you paste or edit summary text directly on the device.
- Includes a `1.0×`–`2.5×` listening speed calculator (`0.05×` step) with live adjusted book and chapter durations.
- Stores optional speed overrides per book without changing other books.

### Ephemeral Chapter Injector

- Runs as a standalone tool from the Library top bar or from a book without chapters.
- Finds silence pauses with FFmpeg `silencedetect` (defaults: `-20 dB`, `2 s` minimum silence).
- Lets listeners toggle, nudge, add, and rename markers with presets or custom titles.
- Writes `;FFMETADATA1` chapters plus title and artist tags using `-c copy` (no re-encoding).
- Retries with `-map 0:a` if embedded cover art blocks muxing.
- Stages audio only in `cacheDir/ephemeral_injector/` and deletes it on export, exit, start, and close.

### Material 3 Design & Settings

- Supports System, Light, and Dark themes.
- Includes five accent presets, Android 12+ Dynamic Color, and scoped cover-art tinting.
- Configures default listening speed, OpenRouter key, free-model routing (`openrouter/free`), and summary prompt style.
- Offers defaults for silence detection, network retries, timeouts, cache cleanup, and diagnostic reports.

## How It Works

1. Add an `.mp3` or `.m4b` audiobook file, or enter a book title manually.
2. Open the book to set your listening speed and current chapter bookmark.
3. Generate or paste chapter summaries, then swipe through spoiler-safe recap cards.
4. Open **Chapter Injector** when a file needs missing chapter markers, then export losslessly.

## Build & Run

### Requirements

- Android Studio
- JDK 11
- Android 7.0 or newer (API 24+)

### Gradle Commands

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

### Optional AI Summaries

Add an OpenRouter API key in **Settings** to generate chapter summaries. ABCD stores the key only on the device. Free-model routing (`openrouter/free`) is on by default.

## Project Structure

All app source files live in `app/src/main/java/com/cheezari/chaptercompanion/`:

| File | Purpose |
| :--- | :--- |
| `MainActivity.kt` | App entry point, navigation, SAF launchers, cache sweep, and OpenRouter requests. |
| `LibraryScreen.kt` | Home screen with search, hero card, swipe actions, Read section, and Add Book sheet. |
| `BookScreen.kt` | Cover-tinted book page with metadata pills, speed sheet, and summary controls. |
| `ChapterInjectorScreen.kt` | Standalone ephemeral silence-detection, marker-editing, and lossless export tool. |
| `SettingsScreen.kt` | Rounded settings islands for appearance, listening, summaries, defaults, and storage. |
| `ChapterEngine.kt` | Metadata probing, speed math, silence detection, and lossless MP3/M4B muxing. |
| `SpoilerSafeSummaryViewer.kt` | Summary parser, chapter duration matcher, quick-jump menu, and spoiler-gated pager. |
| `LibraryStore.kt` | Local JSON library store, cover thumbnail cache, Open Library fetch, and cache helpers. |
| `AppSettings.kt` | Preferences, prompt builders, retry helper, clipboard, and diagnostic formatter. |
| `ExpressiveComponents.kt` | Shared Material 3 Compose primitives and `ListeningSpeedSheet`. |
| `Theme.kt` | `AbcdTheme`, scoped `CoverTheme`, motion specs, typography, and cover color extraction. |

## Privacy

- Audio probing, silence detection, and chapter muxing run locally on the device.
- No audiobook audio files stay in cache.
- ABCD sends prompts to OpenRouter only when you request a summary.
- Diagnostic reports exclude API keys, book titles, authors, file paths, SAF URIs, and summary text.
