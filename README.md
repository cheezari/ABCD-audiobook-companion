<p align="center">
  <img src="logo.jpeg" alt="ABCD — Audiobook Chapter Decoder logo" width="160" />
</p>

<h1 align="center">ABCD — Audiobook Chapter Decoder</h1>

<p align="center">
  Detect missing audiobook chapters, inject lossless markers, and read spoiler-safe chapter recaps on Android.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3DDC84?logo=android&logoColor=white" alt="Android 7.0+ (API 24)" />
  <img src="https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.2.10" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose Material 3" />
  <img src="https://img.shields.io/badge/FFmpeg-%2Dc%20copy-007808?logo=ffmpeg&logoColor=white" alt="FFmpeg -c copy" />
</p>

## Overview

ABCD is an Android app that adds missing chapter markers to `.mp3` and `.m4b` audiobooks. It copies audio streams directly without re-encoding, so audio quality stays intact. It also generates chapter summaries with strict spoiler protection. ABCD works well alongside **Voice Audiobook Player**.

## Features

### Lossless Chapterizer

- Opens `.mp3` and `.m4b` files through the Android Storage Access Framework (`content://`).
- Finds silence pauses with FFmpeg `silencedetect` (defaults: `-20 dB`, `2 s` minimum silence).
- Lets listeners toggle, nudge, add, and rename markers with sequential numbers, presets, or custom titles.
- Writes `;FFMETADATA1` chapters plus title and artist tags with `-c copy`.
- Retries automatically with `-map 0:a` if embedded cover art blocks muxing.

### Spoiler-Safe Library & Summaries

- Stores each book and the last listened chapter on the device.
- Generates chapter summaries through the OpenRouter API (`openrouter/free` by default, or `openrouter/auto`).
- Works with imported audiobooks and manually entered titles and authors.
- Hides chapter titles and summaries past the current bookmark until the user unlocks them.

### Material 3 Design & Settings

- Supports System, Light, and Dark themes.
- Includes five accent presets and automatic cover-art colors through AndroidX Palette.
- Offers controls for silence defaults, retry limits, request timeouts, cache cleanup, and diagnostic reports.

## How It Works

1. Select an `.mp3` or `.m4b` audiobook file.
2. Run silence detection, then edit the chapter list.
3. Export a new audiobook file with lossless chapter markers.
4. Track your chapter bookmark and read spoiler-safe recaps.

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

Add an OpenRouter API key in the **Settings** tab to generate chapter summaries. ABCD stores the key only on the device. Free-model routing (`openrouter/free`) is on by default.

## Project Structure

All app source files live in `app/src/main/java/com/cheezari/chaptercompanion/`:

| File | Purpose |
| :--- | :--- |
| `MainActivity.kt` | App entry point, navigation, library flow, and OpenRouter requests. |
| `ChapterizerTab.kt` | File picker, silence detection UI, marker editing, and export flow. |
| `ChapterEngine.kt` | Timestamp parsing, FFmpeg silence detection, and lossless chapter injection. |
| `SpoilerSafeSummaryViewer.kt` | Summary section parser and spoiler-safe card UI. |
| `LibraryStore.kt` | Local storage for saved books, progress, and cached summaries. |
| `AppSettings.kt` | Preferences, validation, retry helper, and diagnostic report formatter. |
| `ExpressiveComponents.kt` | Reusable Material 3 Compose UI components. |
| `Theme.kt` | App themes, accent presets, and cover-art color extraction. |

## Privacy

- Audio detection and chapter muxing run locally on the device.
- ABCD sends prompts to OpenRouter only when you request a summary.
- Diagnostic reports exclude API keys, book titles, authors, file paths, SAF URIs, and summary text.
