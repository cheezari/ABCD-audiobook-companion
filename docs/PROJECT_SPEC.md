# ABCD — Audiobook Chapter Decoder (Project Spec)

## 1. Overview & Target Setup
- **App Name:** ABCD — Audiobook Chapter Decoder (`com.cheezari.chaptercompanion`)[cite: 4, 5]
- **Repository:** `https://github.com/cheezari/ABCD-audiobook-companion` (`main` branch, Kotlin)[cite: 1, 3, 4]
- **Platform & Testing:** Android (Kotlin + Jetpack Compose), tested on Google Pixel 8 Pro alongside **Voice Audiobook Player**[cite: 1, 5]
- **Primary Goals:**
  - Detect missing chapter boundaries and inject/mux chapters without re-encoding (`-c copy`), prioritizing fast MP3 ID3 chapter injection with M4B container muxing as fallback[cite: 1, 5]
  - Provide chapter-by-chapter Gemini context summaries with strict spoiler protection (including for existing `.m4b` files or manually entered books without audio)[cite: 1]

## 2. Modular Architecture
- `MainActivity.kt` — App entry point, navigation, and top-level scaffolding[cite: 1, 3]
- `ChapterEngine.kt` — Metadata inspection, silence-based chapter detection, and lossless chapter injection/muxing[cite: 1, 5]
- `SpoilerSafeSummaryViewer.kt` — Chapter summary UI and state hiding unread/locked chapters[cite: 1]
- `LibraryStore.kt` — Local persistence for books, chapter progress, and cached summaries[cite: 1]
- `AppSettings.kt` — Preferences (`AppPreferencesState`), export defaults, and runtime `geminiApiKey` handling[cite: 1]
- `Theme.kt` — Material 3 / Jetpack Compose theme and typography[cite: 1]

## 3. Audio, Storage & UX Defaults
- **Silence Detection Defaults:** `-20 dB` threshold and `2-second` minimum silence duration, formatted as `hh:mm:ss`[cite: 5]
- **Curation & Numbering:** Inline checkboxes paired with preset/custom freetext selectors; active-only sequential chapter numbering (skipping unchecked rows); locked-in summary view and real-time export progress feedback[cite: 5]
- **Media Edge Cases:** Preserve audio streams (`-c copy`); strip embedded cover art (`-vn` / `-map 0:a`) when needed for muxing/compatibility[cite: 1, 5]
- **Storage & Security:** Use Storage Access Framework (SAF) `content://` URIs with cache staging for FFmpeg work; never commit `local.properties` or API keys[cite: 1, 5]
- **Spoiler Guardrail:** Never surface chapter titles, events, or summaries past the user's current progress unless explicitly unlocked[cite: 1]

## 4. Roadmap & Handoff Notes
- **Completed Foundations:** Prototype refinements (Phases A–D), initial Android repo structure on `main`, and core spec rules[cite: 1, 2, 4, 5]
- **Android Production Focus:** Gradle wiring (`dev.ffmpegkit-maintained:ffmpeg-kit-audio`), SAF staging and export, Voice Audiobook Player verification on Pixel 8 Pro, and Gemini summary integration[cite: 1, 5]
- **Sync Rule:** Update `AGENTS.md` (status bullets) and this spec (when scope changes) in the same commit as code[cite: 1, 2]