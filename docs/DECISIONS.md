# ABCD Decisions

Newest decisions appear first. If a reason is not recorded in git history, tags, or specs, it is marked for the owner to confirm.

## 2026-12-31 — Unified cover-accent app theme and Premium summary style

- **Decision:** Drive all app accents from the current book's cover color (falling back to Android Dynamic Color, then Terracotta), remove manual accent toggles from Settings, and add `SummaryPromptStyle.PREMIUM` using the external Copy Prompt verbatim.
- **Reason:** Keeps the whole app visually cohesive without extra Appearance toggles, and lets paid OpenRouter users get the same recap quality as manual Copy Prompt.
- **What we rejected:** Separate manual accent presets in Settings and maintaining two diverging long-form prompts.

## 2026-12-31 — Room `v3`/`v4` per-book summary offset and accent intensity

- **Decision:** Add `summaryChapterOffset` via `MIGRATION_2_3` and `accentIntensity` (`0.0`–`2.0`, default `1.0`) via `MIGRATION_3_4` on `books`, round-trip both in JSON backups, and allow `highestUnlockedChapter = 0` for completion-only summary unlocking.
- **Reason:** Keeps per-book intro/prologue alignment and cover glow tuning across restarts and backups, and stops mid-chapter spoilers at book start.
- **What we rejected:** In-memory offsets lost on restart, global-only glow intensity, and unlocking Chapter 1 before it finishes.

## 2026-12-30 — Room `v2` per-book accent override and `1024px` cover downsampling

- **Decision:** Add a nullable `customAccentColor` column on `books` via `MIGRATION_1_2`, round-trip it in JSON library backups, and downsample picked cover images to `1024px` max before saving as JPEG.
- **Reason:** Lets listeners override cover-extracted accents with extracted swatches or presets while preserving existing `v1` libraries, keeping backups portable, and preventing large gallery photos from bloating memory or backups.
- **What we rejected:** Destructive Room migrations and storing full-resolution gallery bitmaps on disk.

## 2026-12-30 — Media3 `1.6.1` `PlaybackService` and isolated Chapter Injector preview

- **Decision:** Use Jetpack Media3 `1.6.1` (`PlaybackService` extending `MediaLibraryService`) with `Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING` for library playback, gate custom and media-item commands to ABCD's own package and UID, keep Chapter Injector audio preview on a screen-scoped `ExoPlayer` (pausing library playback on play), and drive spoiler gating strictly from monotonic `highestUnlockedChapter` (never auto-advancing on load or sync toggle).
- **Reason:** Keeps background, lock-screen, and Bluetooth playback ready for Phase 4 Android Auto, isolates temporary staged injector audio from library playback state, and prevents untrusted callers or sync toggles from corrupting bookmarks or leaking spoilers.
- **What we rejected:** Routing temporary Chapter Injector files through `PlaybackService`, auto-advancing `highestUnlockedChapter` on load or sync toggle, and exposing item-mutation commands on an exported service without caller checks.

## 2026-12-30 — Room `2.8.5` with KSP `2.3.16` and backup-excluded secrets prefs

- **Decision:** Add Room `2.8.5` with KSP `2.3.16` (no `org.jetbrains.kotlin.android` or `kapt`) on AGP `9.5.3` built-in Kotlin, isolate `openRouterApiKey` in `abcd_secrets.xml` excluded from both Android backup XML files, and add test-only `org.json:json:20240303` for JVM unit tests.
- **Reason:** AGP `9.5.3` breaks `kapt`; moving the API key to `abcd_secrets.xml` keeps cloud backups and device transfers secret-free; test-only `org.json` replaces Android SDK stubs under `unitTests.isReturnDefaultValues = true` with zero APK bytes.
- **What we rejected:** Using `kapt` (incompatible with AGP `9.5.3`) and leaving `openrouter_api_key` in `abcd_prefs`.

## 2026-12-29 — Build Media3 playback, Hardcover sync, and Android Auto into ABCD

- **Decision:** Add Media3 (`MediaLibraryService`), Room storage, percentage-based Hardcover sync, SAF folder scanning, multi-file MP3 books, and Android Auto into ABCD in phases (`P0`–`P4`).
- **Reason:** Avoids GPLv3 copyleft and avoids porting ABCD's Compose UI, FFmpegKit injector, and summaries into Voice's multi-module Metro codebase. Audiobookshelf streaming and Syncthing sync are non-goals.
- **What we rejected:** Forking `PaulWoitaschek/Voice` (high port cost and GPLv3) and bridging Voice via `MediaController` or a notification listener (fragile and missing clean chapter indices).

## 2026-12-26 — Structured release notes from annotated tags (`8bf770b`)

- **Decision:** Put a `### What's New` bullet list in annotated tag messages (`git tag -a vX.Y.Z`). Let `.github/workflows/release.yml` append the generated changelog automatically.
- **Reason:** Keeps release notes readable for listeners while keeping the full commit changelog automatic.
- **What we rejected:** Auto-generated changelog only (before `c182d33`) or tag notes without the full changelog link (before `8bf770b`).

## 2026-12-26 — OpenRouter prompt styles and `temperature = 0.3` (`98c9789`, `c659091`)

- **Decision:** Offer `Bullets`, `Companion`, and `Custom` prompt styles in Settings and set OpenRouter `temperature` to `0.3`.
- **Reason:** Lower temperature cuts down made-up plot details. `Bullets` and `Companion` gave the most reliable outputs on free OpenRouter models, and `Custom` lets listeners pick their own summary style.
- **What we rejected:** Single fixed prompt with default temperature.

## 2026-12-26 — Full R8 and resource shrinking with FFmpegKit keep rules (`c182d33`, `032c2cb`, tags `v1.1.1`–`v1.1.2`)

- **Decision:** Enable full R8 (`isMinifyEnabled = true`) and resource shrinking (`isShrinkResources = true`) in release builds, with `-keep class com.arthenica.** { *; }` in `app/proguard-rules.pro`.
- **Reason:** AGP 9.5.3 partial R8 `packageScope` caused an `IllegalAccessError` in `kotlin.sequences` on launch in `v1.1.0`. `v1.1.1` disabled R8 to stop the crash. `v1.1.2` turned on full R8 to strip unused `material-icons-extended` without hitting `packageScope`, while keeping FFmpegKit classes invoked via JNI.
- **What we rejected:** AGP 9.5.3 partial R8 `packageScope` (`v1.1.0`) and leaving R8 disabled (`v1.1.1`).

## 2026-12-26 — `arm64-v8a`-only release APKs (`032c2cb`, tag `v1.1.2`)

- **Decision:** Filter release builds to `arm64-v8a` only. Keep `x86_64` in debug builds for emulators.
- **Reason:** Cut release APK size by 61% (`57 MB` to `22 MB`) for modern phones.
- **What we rejected:** Multi-ABI release APKs (`57 MB` in `v1.1.1`).

## 2026-12-26 — Side-by-side `.debug` application ID (`12260dc`, tag `v1.1.1`)

- **Decision:** Set `applicationIdSuffix = ".debug"` and `versionNameSuffix = "-debug"` for debug builds (named **ABCD Debug**).
- **Reason:** Lets Android Studio debug builds install side-by-side with signed release APKs without signature conflicts.
- **What we rejected:** Sharing one package ID across debug and release builds.

## 2026-12-26 — Exclude API key from JSON library backups (`12260dc`, tag `v1.1.1`)

- **Decision:** Omit `openRouterApiKey` from JSON library backup exports.
- **Reason:** Keeps user-entered secrets out of portable backup files for safety.
- **What we rejected:** Exporting the OpenRouter API key inside backup JSON.

## 2026-12-26 — GitHub Releases and in-app updater with stable and beta channels (`12260dc`, tag `v1.1.1`)

- **Decision:** Publish signed APKs to GitHub Releases and check for stable or beta updates inside Settings via `AppUpdater.kt`.
- **Reason:** Makes it easy to test new features with a friend on phones before shipping a polished stable release.
- **What we rejected:** No formal alternatives evaluated (chosen directly for quick beta sharing).

## 2026-12-26 — Summaries-first Library with no stored audio and ephemeral Chapter Injector (`98c9789`, redesign spec)

- **Decision:** Open directly to saved books and summaries. Store metadata, cover thumbnails, chapters, bookmarks, and summaries only. Stage Chapter Injector audio only in `cacheDir/ephemeral_injector/` and delete it on export, exit, start, and close.
- **Reason:** Matches Voice Audiobook Player's calm daily flow and keeps app storage minimal. Probes audio directly over SAF, with an immediate temp-file fallback only when a provider disallows seeking.
- **What we rejected:** Bottom tab bar navigation and storing copied audiobook audio files in the Library.

## 2026-12-26 — Stable Material 3 `1.4.0` with custom helpers and scoped cover accents (`98c9789`, redesign spec)

- **Decision:** Stay on stable Material 3 `1.4.0` with custom helpers in `ExpressiveComponents.kt`. Scope cover-extracted colors to the Library hero card and Book Page via `CoverTheme`.
- **Reason:** Keeps dependencies stable with no new libraries while keeping app chrome on the user's chosen palette (or Dynamic Color on Android 12+).
- **What we rejected:** Adding alpha Material 3 Expressive dependencies or tinting app chrome with cover colors.

## 2026-12-25 — Switch from Gemini API to OpenRouter (`c800313`)

- **Decision:** Replace direct Gemini API calls with OpenRouter chat completions (`openrouter/free` by default, `openrouter/auto` optional).
- **Reason:** The free Gemini API hit constant HTTP 503 errors, making a reliable free setup impossible. OpenRouter provides a working free option (`openrouter/free`), an optional paid path (`openrouter/auto`) for better results, and keeps the API key in the `Authorization: Bearer` header instead of the URL.
- **What we rejected:** Direct Gemini API (`gemini-3.8-flash`) with the API key in the URL query string.

## 2026-12-21 — Single Android module (`:app`) (`914b6ae`, architecture skill)

- **Decision:** Keep the project as one Android module (`:app`).
- **Reason:** Keeps complexity low until real scale justifies splitting.
- **What we rejected:** Multi-module Gradle layout.

## 2026-11-20 — Lossless chapter injection (`-c copy`) with `-map 0:a` fallback (`9102288`, `ChapterEngine.kt`)

- **Decision:** Inject `;FFMETADATA1` chapters with `-c copy`, retrying with `-map 0:a` only if embedded cover art breaks muxing.
- **Reason:** Preserves original audio quality and avoids slow re-encoding, stripping cover art only as a compatibility fallback.
- **What we rejected:** Re-encoding audio or always stripping embedded cover art.
