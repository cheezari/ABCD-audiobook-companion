# ABCD Backlog

Keep one active item in **Now** at a time. Before fixing any bug in **Next**, check the current code first. Write a failing unit test first wherever a unit test is possible.

## Now (max 1 item)

_Empty — pick one item from Next before starting a new branch._

## Next

### B1 — Prevent silent library wipe on load error

- **Why it matters to a listener:** A damaged library file or read error will not erase every saved book, bookmark, and summary.
- **Scope:** `LibraryStore.loadSavedBooks` catches every `Throwable` and returns `emptyList()`. The next `saveSavedBooks` (called synchronously on the main thread in `MainActivity.persistBooks`) overwrites `abcd_library_books.json`. Keep the unreadable file as a copy, keep a last-good backup, tell the user, and never save over a file that failed to load. Move saves off the main thread, in order.
- **Done when:** Current code is checked; failing unit tests are written first and then pass; an unreadable file is copied and never overwritten; a last-good backup exists; the user sees an error; saves run off the main thread in order.

### B2 — Stop failed or cut-off AI summaries from overwriting saved ones

- **Why it matters to a listener:** A bad or cut-off AI response will not erase a working summary.
- **Scope:** `OpenRouterClient.fetchOpenRouterChapterSummaries` returns `"No summary returned."` as success. `MainActivity` saves it directly over `savedSummaryText` without checking `finish_reason` or asking before replacing an existing summary. Throw an error instead and keep the old summary. Treat `finish_reason == "length"` as incomplete. Ask for confirmation before a refresh replaces an existing summary.
- **Done when:** Current code is checked; failing unit tests for empty responses and `finish_reason == "length"` are written first and then pass; errors keep the old summary; refresh confirms before replacing an existing summary.

### B3 — Fix spoiler leaks and false headings in summary parser

- **Why it matters to a listener:** Multi-part books stay spoiler-safe, and body sentences that start with "Part" do not break chapter cards.
- **Scope:** `SpoilerSafeSummaryViewer.parseChapterSummarySections` reads the printed chapter number (`Chapter (\d+)`), so `"Part 2 / Chapter 1"` becomes chapter 1 and unlocks early. Its `headerRegex` also treats body lines such as `"Part of the crew mutinies"` as headings. Lock chapters by position in the book instead of the printed number, and keep existing bookmarks valid. Require a number or an exact `Prologue`/`Epilogue` heading.
- **Done when:** Current code is checked; failing unit tests for `"Part 2 / Chapter 1"` and `"Part of the crew mutinies"` are written first and then pass; existing bookmarks stay valid.

### B4 — Strip private details from diagnostic reports

- **Why it matters to a listener:** Sharing a diagnostic report does not leak book titles, authors, file paths, or file names.
- **Scope:** `AppSettings.formatDiagnosticReport` includes raw `ffmpegLog` (last 2,500 chars) and raw `lastError`. These can hold book titles, authors, paths, and file names. Remove them before display or copy.
- **Done when:** Current code is checked; a failing unit test with a sample FFmpeg log holding titles, authors, paths, and file names is written first and then passes; displayed and copied reports redact private text.

### B5 — Exclude OpenRouter API key from Android backups

- **Why it matters to a listener:** Your private OpenRouter API key stays on the device and is not uploaded to cloud backups or device transfers.
- **Scope:** `AndroidManifest.xml` sets `android:allowBackup="true"`, and both `app/src/main/res/xml/backup_rules.xml` and `app/src/main/res/xml/data_extraction_rules.xml` are empty templates. That leaves `abcd_prefs` (with `openrouter_api_key`) eligible for backup. Exclude the key in both rule files. Move it to its own preferences file if other settings should still be backed up.
- **Done when:** Current code is checked; failing unit tests for preference migration or isolation are written first where possible and then pass; both XML rule files exclude the API key file.

### B6 — Keep audiobook tags and exact final chapter end on export

- **Why it matters to a listener:** Exported audiobooks keep their library tags and show the real final chapter length in Voice Audiobook Player.
- **Scope:** `ChapterEngine.injectChaptersWithoutReencodeInCache` uses `-map_metadata 1`, which drops album, composer, genre, and date. It also sets the last chapter end to `startMs + 86_400_000L` (24 hours past start). Use `-map_metadata 0` with `-map_chapters 1`, pass title and artist with `-metadata`, and end the last chapter at the real audio duration.
- **Done when:** Current code is checked; failing unit tests for FFmpeg argument building and last-chapter duration are written first and then pass; an exported file is checked in Voice Audiobook Player.

### B7 — Keep screen state and staged audio across rotation and picker kills

- **Why it matters to a listener:** Rotating the phone or returning from the file picker no longer loses your open screen, pending scan, or staged audiobook file.
- **Scope:** `MainActivity` stores `currentScreen`, `pendingProbeBookId`, `stagedInputFile`, `stagedOutputFile`, and injector state in `remember`. `ChapterInjectorScreen` deletes staged audio inside `DisposableEffect(Unit) { onDispose { ... } }`. Hold this state in a `ViewModel` (with saved state for process death) and delete staged audio only on a real exit.
- **Done when:** Current code is checked; failing unit tests for ViewModel state transitions are written first where possible and then pass; screen rotation and Android closing the app while the file picker is open are tested.

### B8 — Decide how backup import handles newer books on the phone

- **Why it matters to a listener:** Restoring an older backup matches what you expect and will not silently overwrite newer bookmarks or summaries.
- **Scope:** `LibraryStore.mergeImportedBooks` always lets the backup overwrite the existing book, even when the book on the phone has a newer `updatedAtMillis`. Ask the owner which rule to use (for example: newest edit wins, backup always wins, or ask on conflict) before changing code.
- **Done when:** Owner chooses the rule, the choice is recorded in `docs/DECISIONS.md`, and `LibraryBackupTest` plus `mergeImportedBooks` enforce it.

### V1 — Verify `v1.1.3` release, updater, Edit Summary, and Voice export on Pixel 8 Pro

- **Why it matters to a listener:** Confirms the published `v1.1.3` APK installs, updates in-app, edits summaries cleanly, and exports chapters that Voice Audiobook Player reads.
- **Scope:** Moved from `docs/HANDOFF.md` and `AGENTS.md` pending verification items.
- **Done when:** The `v1.1.3` release APK and in-app updater pass on Pixel 8 Pro, the Edit Summary dialog (`Copy Prompt`, `Paste`, `Clear`/`Undo`, live chapter count) works, and an exported file shows chapters in Voice Audiobook Player.

## Later

### L1 — Move app logic out of `MainActivity.kt` in small steps

- **Why it matters to a listener:** Smaller, focused files prevent regressions and make future fixes safer.
- **Scope:** Start after **B7**. Move state and orchestration out of `MainActivity.kt` in small steps.
- **Done when:** `MainActivity.kt` handles UI wiring only, extracted logic has unit tests, and listener behavior is unchanged.

### V2 — Run visual accessibility and SAF provider edge-case checks

- **Why it matters to a listener:** Text stays readable at large sizes and bright or dark covers, and audiobook probing works across Android file providers.
- **Scope:** Moved from `docs/HANDOFF.md` and `AGENTS.md` pending verification items.
- **Done when:** Compose previews or Pixel 8 Pro checks pass in light/dark mode, bright/dark cover accents, and `1.5×`/`2×` font scale, and SAF probing passes on local and non-seekable providers.

### L2 — Upgrade GitHub Actions steps to Node 24 / `@v5`

- **Why it matters to a listener:** Keeps automated tests and signed APK releases working when GitHub retires Node.js 20 actions.
- **Scope:** Update `actions/checkout`, `actions/setup-java` (to `@v5`), and `gradle/actions/setup-gradle` in `.github/workflows/ci.yml` and `.github/workflows/release.yml` to clear the Node.js 20 and `setup-java@v4` deprecation notices.
- **Done when:** `CI Checks` passes on GitHub with no Node.js 20 or `setup-java@v4` deprecation warnings.

### P0 — Room storage and ViewModel migration

- **Why it matters to a listener:** Keeps playback state safe across crashes, rotations, and frequent saves.
- **Scope:** Phase 0 of [2026-12-29-audiobook-player-hardcover-design.md](superpowers/specs/2026-12-29-audiobook-player-hardcover-design.md). Start after `B1`–`B7` and `L1`. Migrate `abcd_library_books.json` into Room (`Book`, `BookFile`, `BookChapter`, `ListeningEvent`, `HardcoverLink`, `PendingSync`, `ExportRecord`).
- **Done when:** First launch migrates JSON to Room safely, existing data stays intact, and unit tests pass.

### P1 — Core Media3 player and synced summaries

- **Why it matters to a listener:** Plays audiobooks inside ABCD and unlocks summaries as you listen, with an unlink toggle.
- **Scope:** Phase 1 of [2026-12-29-audiobook-player-hardcover-design.md](superpowers/specs/2026-12-29-audiobook-player-hardcover-design.md). Add `MediaLibraryService`, single-file playback, lock-screen and Bluetooth controls, accurate VBR MP3 seeking, listening history, Playable vs Summary-only states, relink flow, and flag-based Chapter Injector review.
- **Done when:** Single-file books play reliably in background on Pixel 8 Pro, summaries sync/unlink cleanly, and release R8 APK works.

### P2 — Hardcover percentage sync

- **Why it matters to a listener:** Updates Hardcover automatically without overwriting newer KOReader progress.
- **Scope:** Phase 2 of [2026-12-29-audiobook-player-hardcover-design.md](superpowers/specs/2026-12-29-audiobook-player-hardcover-design.md). Add PAT auth in Settings, book/edition linking, percentage-to-unit GraphQL sync, remote-first conflict prompt, and offline retry queue.
- **Done when:** Progress syncs to Hardcover, offline updates retry safely, and remote-ahead conflicts prompt before pushing.

### P3 — SAF folder scanning and multi-file MP3 books

- **Why it matters to a listener:** Finds audiobooks automatically and plays multi-file MP3 folders as one book.
- **Scope:** Phase 3 of [2026-12-29-audiobook-player-hardcover-design.md](superpowers/specs/2026-12-29-audiobook-player-hardcover-design.md). Add `ACTION_OPEN_DOCUMENT_TREE` scanner, natural-sorted `BookFile` timelines, and safe fallback to Summary-only when files disappear.
- **Done when:** Folder scan finds single-file and multi-file books, seeking crosses files cleanly, and missing files keep summaries.

### P4 — Android Auto

- **Why it matters to a listener:** Plays ABCD books in the car with spoiler-safe progress.
- **Scope:** Phase 4 of [2026-12-29-audiobook-player-hardcover-design.md](superpowers/specs/2026-12-29-audiobook-player-hardcover-design.md). Add `automotive_app_desc.xml`, book-only browse tree, `FileProvider` covers, and current-chapter progress bar.
- **Done when:** DHU and Pixel 8 Pro developer-mode car checks pass with no locked-chapter spoilers.

## Ideas

_No unscheduled ideas yet. Say "add to backlog" to record an idea here without building it._

## Done

### D1 — `v1.1.3` Edit Summary dialog and prompt styles (`c659091`)

- **Why it matters to a listener:** Listeners can copy a pre-filled AI prompt, paste or clear summaries with Undo, see live chapter counts, and strip stray Markdown or code fences.
- **Done when:** Shipped on `main` and tagged `v1.1.3`.

### D2 — `v1.1.2` `arm64-v8a` releases and full R8 shrinking (`032c2cb`)

- **Why it matters to a listener:** Release APKs shrank by 61% (`57 MB` to `22 MB`) and keep fast startup with FFmpegKit rules.
- **Done when:** Shipped on `main` and tagged `v1.1.2`.

### D3 — `v1.1.1` Library backup, signed releases, and in-app updater (`12260dc`, `c182d33`)

- **Why it matters to a listener:** Listeners can back up and restore their library as JSON, update in-app, install debug builds side-by-side, and launch signed release APKs without the `v1.1.0` crash.
- **Done when:** Shipped on `main` and tagged `v1.1.1`.
