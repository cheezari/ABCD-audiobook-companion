# Session Handoff

Use this file to pass active context between sessions and AI agents. Keep it short, factual, and current. For branch review findings across sessions, use `$(git rev-parse --git-dir)/council.md` (uncommitted, managed by the `council` skill).

## Current branch and workspace state

- **Branch:** `main` (tracking `origin/main` at `98c9789`)
- **Uncommitted cleanup, app icon, and docs update:**
  - Deleted unused template files: `ui/theme/{Color,Theme,Type}.kt`, `ExampleUnitTest.kt`, `res/values/colors.xml`, and `scripts/__pycache__/`.
  - Updated `.gitignore` to ignore `__pycache__/` and `*.pyc`.
  - Removed dead code and unused imports in `AppSettings.kt`, `AppSettingsTest.kt`, `ChapterEngine.kt`, `Theme.kt`, `MainActivity.kt`, `BookScreen.kt`, `ChapterInjectorScreen.kt`, and `app/build.gradle.kts` (removed unused `ui-text-google-fonts`).
  - Added custom adaptive and legacy launcher icons generated from `logo.jpeg` (`ic_launcher_background.xml`, `ic_launcher_foreground.png`, `ic_launcher.png`, `ic_launcher_round.png`).
  - Updated GitHub description for `cheezari/ABCD-audiobook-companion`.
  - Synced `README.md`, `AGENTS.md`, `docs/PROJECT_SPEC.md`, `docs/HANDOFF.md`, `docs/superpowers/specs/2026-12-26-voice-redesign-design.md`, and `.agents/skills/*`.

## Last verified state

- **Unit tests:** `:app:testDebugUnitTest` passed (`ChapterEngineTest`, `SpoilerSafeSummaryViewerTest`, `LibraryPartitionTest`, `AppSettingsTest`).
- **Debug APK:** `:app:assembleDebug` built cleanly.
- **Android Lint:** `:app:lintDebug` passed (`BUILD SUCCESSFUL in 57s` across all three tasks).
- **Comment markers:** `python3 scripts/check_comment_reasons.py --all` reports zero unmarked comments in modified files (only pre-existing legacy doc comments remain in `ChapterEngine.kt`, `build.gradle.kts`, and `ExampleInstrumentedTest.kt`).
- **Local tools:** `python3`, `git`, `./gradlew` (with Android Studio JBR `JAVA_HOME`), and GitHub plugin `gh`. `android` and `adb` are not installed on `PATH` here.

## What changed for listeners

- **Custom app icon:** Uses the ABCD logo across adaptive and legacy launcher icons with a dark slate gradient background matching `logo.jpeg`.
- **Leaner codebase:** Removed unused template files, dead helpers, redundant state, and the unused `ui-text-google-fonts` dependency.
- **Current documentation:** `README.md`, GitHub description, and project docs now match the four-screen app, swipe actions, horizontal spoiler-safe pager, and OpenRouter prompt styles (`Bullets`, `Companion`, `Custom`).

## Next steps

1. Install the debug APK on Pixel 8 Pro and verify:
   - The new ABCD launcher icon renders cleanly under Pixel circle and themed/default grids.
   - Adding an `.m4b` and `.mp3` extracts duration, cover, and chapters with minimal cache size.
   - `ListeningSpeedSheet` scales total and per-chapter durations live and isolates per-book overrides from Settings default.
   - Chapter Injector stages temporarily, exports losslessly (`-c copy`) into Voice Audiobook Player, and clears `ephemeral_injector` on exit and app close.
   - Spoiler-safe chapter pager hides locked chapter titles while showing lock icon + speed-adjusted duration.
2. Run visual checks in light/dark mode, bright/dark covers, and `1.5×`/`2×` font scale.
3. Review and commit the cleanup, icon, and doc changes.
