# ABCD Backlog

Keep one active item in **Now** at a time. Before fixing any bug in **Next**, check the current code first. Write a failing unit test first wherever a unit test is possible.

## Now (max 1 item)

### P1 — Core Media3 player and synced summaries

- **Why it matters to a listener:** Plays audiobooks inside ABCD and unlocks summaries as you listen, with an unlink toggle.
- **Scope:** Phase 1 of [2026-12-29-audiobook-player-hardcover-design.md](superpowers/specs/2026-12-29-audiobook-player-hardcover-design.md). Add `MediaLibraryService`, single-file playback, lock-screen and Bluetooth controls, accurate VBR MP3 seeking, listening history, Playable vs Summary-only states, relink flow, and flag-based Chapter Injector review.
- **Status:** Implementation and automated checks are complete on `feat/phase-1-core-player` (`a56ccc0`), awaiting Pixel 8 Pro testing notes before merging into `main`.
- **Done when:** Single-file books play reliably in background on Pixel 8 Pro, summaries sync/unlink cleanly, and release R8 APK works.

## Next

### B8 — Decide how backup import handles newer books on the phone

- **Why it matters to a listener:** Restoring an older backup matches what you expect and will not silently overwrite newer bookmarks or summaries.
- **Scope:** `LibraryStore.mergeImportedBooks` always lets the backup overwrite the existing book, even when the book on the phone has a newer `updatedAtMillis`. Ask the owner which rule to use (for example: newest edit wins, backup always wins, or ask on conflict) before changing code.
- **Done when:** Owner chooses the rule, the choice is recorded in `docs/DECISIONS.md`, and `LibraryBackupTest` plus `mergeImportedBooks` enforce it.

### V1 — Verify `v1.1.3` release, updater, Edit Summary, and Voice export on Pixel 8 Pro

- **Why it matters to a listener:** Confirms the published `v1.1.3` APK installs, updates in-app, edits summaries cleanly, and exports chapters that Voice Audiobook Player reads.
- **Scope:** Moved from `docs/HANDOFF.md` and `AGENTS.md` pending verification items.
- **Done when:** The `v1.1.3` release APK and in-app updater pass on Pixel 8 Pro, the Edit Summary dialog (`Copy Prompt`, `Paste`, `Clear`/`Undo`, live chapter count) works, and an exported file shows chapters in Voice Audiobook Player.

## Later

### V2 — Run visual accessibility and SAF provider edge-case checks

- **Why it matters to a listener:** Text stays readable at large sizes and bright or dark covers, and audiobook probing works across Android file providers.
- **Scope:** Moved from `docs/HANDOFF.md` and `AGENTS.md` pending verification items.
- **Done when:** Compose previews or Pixel 8 Pro checks pass in light/dark mode, bright/dark cover accents, and `1.5×`/`2×` font scale, and SAF probing passes on local and non-seekable providers.

### L2 — Upgrade GitHub Actions steps to Node 24 / `@v5`

- **Why it matters to a listener:** Keeps automated tests and signed APK releases working when GitHub retires Node.js 20 actions.
- **Scope:** Update `actions/checkout`, `actions/setup-java` (to `@v5`), and `gradle/actions/setup-gradle` in `.github/workflows/ci.yml` and `.github/workflows/release.yml` to clear the Node.js 20 and `setup-java@v4` deprecation notices.
- **Done when:** `CI Checks` passes on GitHub with no Node.js 20 or `setup-java@v4` deprecation warnings.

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

### D4 — Phase 0 foundation, safety fixes, and Room migration (`6b5cb6c`..`e570afb`)

- **Why it matters to a listener:** Protects saved libraries, API keys, and diagnostics; keeps AI refreshes and chapter exports safe; prevents spoiler leaks; and migrates storage to Room and `AbcdAppViewModel`.
- **Done when:** `B1`–`B7`, `L1`, and `P0` passed unit tests, lint, debug APK, release R8 APK, and whole-branch review on `feat/phase-0-foundation-and-room`.

### D1 — `v1.1.3` Edit Summary dialog and prompt styles (`c659091`)

- **Why it matters to a listener:** Listeners can copy a pre-filled AI prompt, paste or clear summaries with Undo, see live chapter counts, and strip stray Markdown or code fences.
- **Done when:** Shipped on `main` and tagged `v1.1.3`.

### D2 — `v1.1.2` `arm64-v8a` releases and full R8 shrinking (`032c2cb`)

- **Why it matters to a listener:** Release APKs shrank by 61% (`57 MB` to `22 MB`) and keep fast startup with FFmpegKit rules.
- **Done when:** Shipped on `main` and tagged `v1.1.2`.

### D3 — `v1.1.1` Library backup, signed releases, and in-app updater (`12260dc`, `c182d33`)

- **Why it matters to a listener:** Listeners can back up and restore their library as JSON, update in-app, install debug builds side-by-side, and launch signed release APKs without the `v1.1.0` crash.
- **Done when:** Shipped on `main` and tagged `v1.1.1`.
