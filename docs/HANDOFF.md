# Session Handoff

Use this file to pass active context between sessions and AI agents. Keep it short, factual, and current. For branch review findings across sessions, use `$(git rev-parse --git-dir)/council.md` (uncommitted, managed by the `council` skill).

## Current branch and workspace state

- **Branch:** `main` (tracking `origin/main` at `c800313`)
- **Uncommitted redesign work (Voice-inspired 4-page architecture):**
  - Spec: `docs/superpowers/specs/2026-12-26-voice-redesign-design.md`
  - New screens: `LibraryScreen.kt`, `BookScreen.kt`, `ChapterInjectorScreen.kt`, `SettingsScreen.kt`
  - Deleted: `ChapterizerTab.kt` (replaced by `ChapterInjectorScreen.kt`)
  - Updated: `MainActivity.kt`, `Theme.kt`, `ExpressiveComponents.kt`, `ChapterEngine.kt`, `SpoilerSafeSummaryViewer.kt`, `LibraryStore.kt`, `AppSettings.kt`, `app/build.gradle.kts`
  - Unit tests: `ChapterEngineTest.kt`, `SpoilerSafeSummaryViewerTest.kt`, `LibraryPartitionTest.kt`, `AppSettingsTest.kt`
  - Docs synced: `AGENTS.md`, `docs/PROJECT_SPEC.md`, `docs/HANDOFF.md`

## Last verified state

- **Unit tests:** `:app:testDebugUnitTest` passed (`ChapterEngineTest`, `SpoilerSafeSummaryViewerTest`, `AppSettingsTest`, `ExampleUnitTest`).
- **Debug APK:** `:app:assembleDebug` built cleanly.
- **Android Lint:** Running / verified via `:app:lintDebug` (using `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`).
- **Comment markers:** All newly added comments use valid reason markers (`product:`, `compat:`, `guard:`, `ux:`, `mirror:`).
- **Local tools:** `python3`, `git`, `./gradlew` (with Android Studio JBR `JAVA_HOME`). `node`, `android`, and `adb` are not installed on `PATH` here.

## What changed for listeners

- **Library-first navigation:** Removed the 3-tab bottom bar. Library is home; top bar opens Chapter Injector and Settings.
- **Minimal cache:** Adding an audiobook probes title, author, cover, total length, and embedded chapters via `FFprobeKit` over SAF without keeping audio in cache.
- **Ephemeral Chapter Injector:** Audio staged for silence detection / lossless `-c copy` export lives in `cacheDir/ephemeral_injector/` and deletes after export, on screen exit, on app start, and on app close.
- **Listening speed calculator (`1.0×`–`2.5×`):** Settings stores the global default. Each book can override its speed independently without affecting other books. Total length and per-chapter durations (including locked chapters) scale live.
- **Library status-bar padding & swipe actions:** Added `statusBarsPadding()` to Library's top bar, `navigationBarsPadding()` to Chapter Injector's sticky export bar, swipe-right to mark Read/Unread (moving Read books into a bottom `Read` section), and swipe-left to Delete (with confirmation sheet).
- **Horizontal spoiler-safe chapter pager:** Replaced the vertical summary list with a single-chapter `HorizontalPager`. Swiping past the bookmark shows a lock card that reveals on tap. Added a spoiler-safe quick-jump dropdown to the bookmark bar.

## Next steps

1. Install debug APK on Pixel 8 Pro and verify:
   - Adding an `.m4b` and `.mp3` extracts duration, cover, and chapters with minimal cache size.
   - `ListeningSpeedSheet` scales total and per-chapter durations live and isolates per-book overrides from Settings default.
   - Chapter Injector stages temporarily, exports losslessly (`-c copy`) into Voice Audiobook Player, and clears `ephemeral_injector` on exit and app close.
   - Spoiler-safe summary cards hide locked chapter titles while showing lock icon + speed-adjusted duration.
2. Run visual checks in light/dark mode, bright/dark covers, and `1.5×`/`2×` font scale.
3. Review and commit the pending redesign (`council` skill recommended before merging).
