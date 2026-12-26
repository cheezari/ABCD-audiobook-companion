# AGENTS.md

ABCD (Audiobook Chapter Decoder) is a single-module Android app (`com.cheezari.chaptercompanion`) in Kotlin and Jetpack Compose. It detects missing audiobook chapters, injects lossless chapters for Voice Audiobook Player, and displays spoiler-safe chapter summaries.

See [docs/PROJECT_SPEC.md](docs/PROJECT_SPEC.md) for product scope and [docs/HANDOFF.md](docs/HANDOFF.md) for current session state.

## Build and test

- Build debug APK: `./gradlew :app:assembleDebug`
- Run unit tests: `./gradlew :app:testDebugUnitTest`
- Run Android Lint: `./gradlew :app:lintDebug`
- Check added/changed comment markers: `python3 scripts/check_comment_reasons.py --staged`
- If installing a debug build fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, do not uninstall the app. Uninstalling wipes saved books and settings. Ask the user instead.

## Code and safety rules

- Write code comments only for a non-obvious *why*. Do not restate code or narrate edits. This includes KDoc.
- Start each new code comment with one reason marker: `platform:`, `order:`, `format:`, `guard:`, `perf:`, `compat:`, `mirror:`, `ux:`, `a11y:` or `product:`. A `mirror:` comment names the matching place, such as `[ChapterEngine]` or a file path. `scripts/check_comment_reasons.py` lists what each marker means.
- Keep complexity low. Build the simplest solution that solves the listener's problem. Ask before adding stored data, migrations, settings, or new dependencies.
- Never commit `local.properties`, API keys, or secrets.
- Never log `openRouterApiKey`, book titles, authors, file paths, SAF URIs, or summary text. Log counts, durations, extensions, and types instead.
- Preserve audio streams with `-c copy`. Strip embedded cover art (`-vn` / `-map 0:a`) only when needed for muxing compatibility.
- Use Storage Access Framework (`content://`) URIs with cache staging for FFmpeg work. Clean up staged temp files.
- Never show chapter titles, events, or summaries past `lastListenedChapter` unless the user unlocks them.

## Iterative workflow

Start with the matching skill in `.agents/skills/` (also linked at `.claude/skills/`):

- `council`: independent multi-seat review before opening a PR or finishing a large change. Fix all open High and Medium findings.
- `design`: Material 3 Expressive, cover-accent color, spoiler-safe UX, and accessibility rules.
- `coding`: Kotlin conventions (default arguments and callers).
- `architecture`: file boundaries, dependencies, and data/FFmpeg/API separation.
- `format-and-test`: Gradle test commands, lint checks, and test conventions.
- `cut-comments`: independent diff review to trim comments and commit messages.
- `previews`: rendering Compose `@Preview` PNGs via the Android CLI (`android preview`).
- `handoff`: updating `AGENTS.md`, `docs/HANDOFF.md`, and `docs/PROJECT_SPEC.md` before ending a session.

Note: Voice's maintainer skills (`voice`, `voice-ship`, `voice-pr`, `voice-feedback`) are not public. ABCD follows Voice's fallback rule instead: run `council`, resolve all open High and Medium findings, run tests, and capture visual checks for UI changes.

## Ownership

- If you know the next step and have permission, take it.
- Verify changes under realistic conditions whenever possible.
- Before every `git push` to GitHub, finishing a milestone, or ending a session, run the `handoff` skill to sync `AGENTS.md`, `README.md`, `docs/PROJECT_SPEC.md`, `docs/HANDOFF.md`, `.agents/skills/architecture/SKILL.md`, and the GitHub repository description.
- When releasing a new version, create an annotated tag (`git tag -a vX.Y.Z`) with a `### What's New` bullet-point overview of listener-facing changes. `.github/workflows/release.yml` appends the full changelog automatically.

## Writing style

Write replies, comments, commit messages, PRs, issues, and docs in Simplified Technical English (ASD-STE100): active voice, simple tenses, one word per meaning, noun clusters of three words or fewer, and sentences of 20 words or fewer.

Keep commit messages to one imperative line under 60 characters. Keep PRs focused on what changes for listeners.

## Project status

Update these bullets and [docs/PROJECT_SPEC.md](docs/PROJECT_SPEC.md) (when scope changes) in the same commit as code.

- Core app exists on `main` (`app/` single module, Kotlin + Jetpack Compose, AGP 9.5.3, Kotlin 2.2.10, Material 3 `1.4.0`, `ffmpeg-kit-audio:8.1.7`, OkHttp, Palette).
- Feature files: `MainActivity.kt`, `LibraryScreen.kt`, `BookScreen.kt`, `ChapterInjectorScreen.kt`, `SettingsScreen.kt`, `ExpressiveComponents.kt`, `ChapterEngine.kt`, `SpoilerSafeSummaryViewer.kt`, `LibraryStore.kt`, `AppSettings.kt`, `OpenRouterClient.kt`, `AppUpdater.kt`, `Theme.kt`.
- Shipped on `main` (latest tag `v1.1.3`): summaries-first Library with swipe actions and Read section, ephemeral Chapter Injector, direct SAF metadata probing (`FFprobeKit`), `1.0×`–`2.5×` listening speed calculator, horizontal spoiler-safe chapter pager, OpenRouter summary styles (`Bullets`, `Companion`, `Custom`) at `temperature = 0.3`, full-screen Edit Summary dialog (pre-filled Copy AI Prompt, one-tap Paste/Clear with Undo, live chapter count), Markdown/code-fence stripping, cached cover accent colors, JSON library backup/restore, signed `arm64-v8a` GitHub releases, in-app updater (stable & beta channels), and custom launcher icon from `logo.jpeg`.
- Pending verification focus: `v1.1.3` release APK and in-app updater on Pixel 8 Pro, Voice Audiobook Player export testing, SAF provider edge cases, and visual checks across light/dark, cover accents, and `1.5×`/`2×` font scale.
- Unit tests cover `ChapterEngineTest`, `SpoilerSafeSummaryViewerTest`, `LibraryPartitionTest`, `LibraryBackupTest`, `AppSettingsTest`, and `AppUpdaterTest` (`LibraryStoreTest` requires Robolectric or pure JSON abstraction; `unitTests.isReturnDefaultValues` stubs `org.json`).
- Agent process adopted from `PaulWoitaschek/Voice`: `AGENTS.md`, `CLAUDE.md`, `docs/HANDOFF.md`, `.agents/skills/` (+ `.claude/skills` symlink), `.githooks/pre-commit`, and `scripts/check_comment_reasons.py`.
