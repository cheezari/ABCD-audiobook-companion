# ABCD — Audiobook Chapter Decoder (Project Spec)

## 1. Overview & Target Setup
- **App Name:** ABCD — Audiobook Chapter Decoder (`com.cheezari.chaptercompanion`)
- **Repository:** `https://github.com/cheezari/ABCD-audiobook-companion` (`main` branch, Kotlin)
- **Platform & Testing:** Android (Kotlin + Jetpack Compose, Material 3 `1.4.0`), tested on Google Pixel 8 Pro alongside **Voice Audiobook Player**
- **Primary Goals:**
  - Summaries-first Library with minimal cache storage (metadata, cover thumbnails, durations, chapters, bookmarks, and summaries only — no audio stored).
  - Read total duration and embedded chapter boundaries directly from audiobook files via `FFprobeKit` over SAF.
  - Listening speed calculator (`1.0×`–`2.5×`, `0.05×` step) with a global default in Settings and independent per-book overrides.
  - Provide chapter-by-chapter OpenRouter context summaries (`Bullets`, `Companion`, or `Custom` prompt styles, `temperature = 0.3`) with strict spoiler protection and live speed-adjusted chapter durations.
  - Full-screen Edit Summary dialog with a pre-filled external AI **Copy Prompt** button, one-tap **Paste** and **Clear** (with Undo), live chapter count, and Markdown/code-fence stripping.
  - JSON library backup export/import and in-app GitHub Releases updater (stable and optional beta channels) with signed `arm64-v8a` release APKs.
  - Separate ephemeral Chapter Injector tool for silence detection and lossless `-c copy` chapter muxing (MP3 ID3 and M4B fallback) that deletes staged audio on export, exit, and app close.
  - Custom adaptive and legacy launcher icons generated from `logo.jpeg`.

## 2. Modular Architecture
- `MainActivity.kt` — App entry point, screen navigation (`Library`, `Book`, `ChapterInjector`, `Settings`), `SnackbarHost`, SAF launchers, backup/update orchestration, and ephemeral cache sweep.
- `LibraryScreen.kt` — Home screen with status-bar inset padding, search pill, cover-tinted current-book hero card, swipe actions (mark read / delete with confirmation), bottom Read category, segmented book list, Add Book sheet, and Book Actions sheet.
- `BookScreen.kt` — Cover-tinted book page with metadata pills, listening speed sheet, summary generation, full-screen Edit Summary dialog (`Copy Prompt`, `Paste`, `Clear` with Undo, live chapter count), and spoiler-safe summary cards.
- `ChapterInjectorScreen.kt` — Standalone ephemeral silence-detection and lossless export tool with marker editing sheets and post-export save-to-Library prompt.
- `SettingsScreen.kt` — App-palette `LargeTopAppBar` settings page with rounded islands for Appearance, Listening & Summaries (including summary prompt styles), Chapter Injector Defaults, Library Backup, Updates, and Storage & Diagnostics.
- `ExpressiveComponents.kt` — Shared UI helpers (`segmentedShape`, `AuroraBackground`, `SettingsIsland`, `IslandRow`, `IslandSwitchRow`, `ShapedBadge`, `ListeningSpeedSheet`, `BouncyPrimaryButton`, `BouncyTonalButton`, `SplitActionButton`, `ExpressiveWaveProgress`).
- `ChapterEngine.kt` — Metadata probing (`probeAudioBookMetadata`), speed/duration math, silence detection (`ffmpeg-kit-audio`), timestamp parsing, sequential numbering, ephemeral cache helpers, and lossless MP3/M4B muxing.
- `SpoilerSafeSummaryViewer.kt` — Summary parsing (strips `**`, intro chatter, and triple-backtick code fences), chapter duration matching (`resolveChapterDurationsForSummaries`), quick-jump chapter dropdown, and spoiler-gated horizontal chapter pager (`HorizontalPager`).
- `LibraryStore.kt` — Local JSON persistence (`abcd_library_books.json`), JSON backup export/import, cover thumbnail caching, Open Library cover fetch, and cache size/cleanup helpers.
- `AppSettings.kt` — `AppPreferencesState` (including `defaultListeningSpeed`, `useDynamicColor`, `summaryPromptStyle`, `customSummaryPrompt`, and `betaUpdatesEnabled`), OpenRouter and external AI prompt builders, SharedPreferences load/save, retry helper, clipboard read/write, and diagnostic report formatting.
- `OpenRouterClient.kt` — OpenRouter chat-completions client (`temperature = 0.3`, system/user messages).
- `AppUpdater.kt` — GitHub Releases update checker, APK downloader, and package installer helper.
- `Theme.kt` — `AbcdTheme`, scoped `CoverTheme`, `ExpressiveMotion`, `ExpressiveShapes`, two-voice typography (`bookText()` serif + tabular sans), `bouncyPress`, and cached Palette cover-seed extraction (`loadCachedCoverSeedColor`).

## 3. Audio, Storage & UX Defaults
- **Silence Detection Defaults:** `-20 dB` threshold and `2s` minimum silence duration, formatted as `hh:mm:ss`.
- **Listening Speed Defaults:** `1.0×` default (`1.0×`–`2.5×`, `0.05×` step). Books without an override follow Settings; changing speed on a book never affects other books.
- **Summary Prompt Defaults:** `Bullets` style by default with `openrouter/free`. `Custom` falls back to `Bullets` when empty.
- **Media Edge Cases:** Preserve audio streams (`-c copy`); strip embedded cover art (`-map 0:a`) only when needed for muxing compatibility.
- **Storage & Security:** Use SAF `content://` URIs; stage FFmpeg work only in `cacheDir/ephemeral_injector/` and delete immediately after use, on exit, and on app start/close. Never commit `local.properties` or API keys.
- **Spoiler Guardrail:** Never surface chapter titles, events, or summaries past `lastListenedChapter` unless explicitly unlocked. Speed-adjusted duration may remain visible on locked chapters.

## 4. Sync Rule
- Before every `git push` to GitHub, run the `handoff` skill to review `AGENTS.md`, `README.md`, `docs/PROJECT_SPEC.md`, `docs/HANDOFF.md`, `.agents/skills/architecture/SKILL.md`, and the GitHub repository description.
- Detailed redesign spec: [docs/superpowers/specs/2026-12-26-voice-redesign-design.md](superpowers/specs/2026-12-26-voice-redesign-design.md).
