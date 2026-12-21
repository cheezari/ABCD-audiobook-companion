# Session Handoff

Use this file to pass active context between sessions and AI agents. Keep it short, factual, and current. For branch review findings across sessions, use `$(git rev-parse --git-dir)/council.md` (uncommitted, managed by the `council` skill).

## Current branch and workspace state

- **Branch:** `main` (tracking `origin/main` at `9102288`)
- **Uncommitted app changes (do not discard or mix unrelated edits):**
  - `app/build.gradle.kts` (4 lines added)
  - `app/src/main/java/com/cheezari/chaptercompanion/ChapterizerTab.kt` (new file)
  - `app/src/main/java/com/cheezari/chaptercompanion/ExpressiveComponents.kt` (new file)
  - `app/src/main/java/com/cheezari/chaptercompanion/MainActivity.kt` (refactored)
  - `app/src/main/java/com/cheezari/chaptercompanion/Theme.kt` (updated)
  - `docs/PROJECT_SPEC.md` (untracked spec doc)
- **Active AI workflow files:** `AGENTS.md`, `CLAUDE.md`, `docs/HANDOFF.md`, `.agents/skills/`, `.claude/`, `.codex/`, `.githooks/`, `scripts/check_comment_reasons.py`.

## Last verified state

- **Local tools available on shell PATH:** `python3`, `git`, `./gradlew` (Android SDK/Gradle). `node`, `android`, `adb`, and `gh` are not installed on `PATH` in this environment.
- **Tests:** Only `ExampleUnitTest.kt` exists so far. Pure unit tests for `ChapterEngine.kt`, `SpoilerSafeSummaryViewer.kt`, and `AppSettings.kt` are not written yet.
- **Council ledger:** None active yet for the current uncommitted UI refactor.

## Next priorities (from `docs/PROJECT_SPEC.md`)

1. Review and commit the pending Material 3 Expressive refactor (`ChapterizerTab.kt`, `ExpressiveComponents.kt`, `Theme.kt`, `MainActivity.kt`, `app/build.gradle.kts`, `docs/PROJECT_SPEC.md`). Run `council` first.
2. Add unit tests for `parseTimestampInput`, `formatHms`, `computeFinalChapters`, `parseChapterSummarySections`, and `validateIntRange`.
3. Verify FFmpeg `-c copy` MP3 ID3 injection and M4B fallback plus SAF staging cleanup.
4. Verify exported audiobooks in Voice Audiobook Player on Pixel 8 Pro.
5. Harden Gemini summary integration and spoiler-protection behavior.

## Known gotchas

- `PaulWoitaschek/Voice` has no public `HANDOFF.md` or `CLAUDE.md`; its cross-session handover relies on `AGENTS.md`, `.git/council.md`, and private maintainer skills (`voice`, `voice-ship`, `voice-pr`, `voice-feedback`). This file adapts that pattern for ABCD.
- `.githooks/pre-commit` checks **only newly added comment lines** in staged files so legacy comments do not block commits.
- There is no Spotless/ktfmt plugin configured yet. Match surrounding Kotlin style (4-space indent in current files).

## Handoff checklist (update before ending a session)

- [ ] List branch name, uncommitted files, and any active `.git/council.md` open rows.
- [ ] Record which checks ran and passed (and which could not run, with why).
- [ ] Update `AGENTS.md` Project Status bullets if capabilities or structure changed.
- [ ] Update `docs/PROJECT_SPEC.md` if product scope or defaults changed.
- [ ] Write the single clearest next step so the next session can start without re-reading everything.
