# Session Handoff

Use this file to pass active context between sessions and AI agents. Keep it short, factual, and current. For branch review findings across sessions, use `$(git rev-parse --git-dir)/council.md` (uncommitted, managed by the `council` skill).

## Current branch and workspace state

- **Branch:** `main` (pushed at `c659091`, release tag `v1.1.3` pushed to trigger GitHub Actions `Build & Release APK`).
- **Local unstaged IDE files (keep out of commits):** `.idea/deploymentTargetSelector.xml` (Run target dropdown) and `gradle.properties` (`org.gradle.tooling.parallel=true`).
- **Docs sync:** Updated `README.md`, `AGENTS.md`, `docs/PROJECT_SPEC.md`, `docs/HANDOFF.md`, `.agents/skills/handoff/SKILL.md`, `.agents/skills/architecture/SKILL.md`, and the GitHub repository description.
- **Release notes:** Updated GitHub Releases `v1.1.0`–`v1.1.3` with `### What's New` bullet lists plus full changelog links, and updated `.github/workflows/release.yml` to append the generated changelog to annotated tag notes automatically.

## Last verified state

- **Unit tests, lint, and debug build:** `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` passed (44s, using Android Studio JBR `JAVA_HOME`).
- **Comment markers:** `python3 scripts/check_comment_reasons.py --staged` passed on `c659091`.
- **Unit test suites:** `AppSettingsTest`, `AppUpdaterTest`, `ChapterEngineTest`, `LibraryBackupTest`, `LibraryPartitionTest`, and `SpoilerSafeSummaryViewerTest`.
- **Local tools:** `python3`, `git`, `./gradlew` (with Android Studio JBR `JAVA_HOME`), and `gh` CLI.

## What changed for listeners

- **Better OpenRouter summaries:** Added `Bullets`, `Companion`, and `Custom` prompt styles in Settings and lowered `temperature` to `0.3`.
- **Full-screen Edit Summary dialog:** Pinned **Save**, **Copy Prompt** (pre-filled with book title and author), **Paste**, and **Clear** (with Undo), plus a live chapter count subtitle.
- **Cleaner pasted summaries:** Strips stray `**` markers, intro chatter before the first heading, and triple-backtick code fences.
- **Leaner codebase:** Extracted `OpenRouterClient.kt`, cached cover accent colors in `Theme.kt`, and removed untracked `ui/theme/*` templates.
- **Pre-push doc sync:** The `handoff` skill now requires reviewing docs and the GitHub description before every push to GitHub.

## Next steps

1. Confirm the `v1.1.3` GitHub Actions release artifact publishes cleanly and test the in-app updater on Pixel 8 Pro.
2. Verify the new full-screen Edit Summary dialog (**Copy Prompt**, **Paste**, **Undo**, live chapter count) and Voice Audiobook Player export on Pixel 8 Pro.
3. Run visual checks in light/dark mode, bright/dark covers, and `1.5×`/`2×` font scale.
