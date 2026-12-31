# ABCD Backlog

Keep one active item in **Now** at a time. Before fixing any bug in **Next**, check the current code first. Write a failing unit test first wherever a unit test is possible.

## Now (max 1 item)

### P1 — Core Media3 player and synced summaries

- **Why it matters to a listener:** Plays audiobooks inside ABCD and unlocks summaries as you listen, with an unlink toggle.
- **Scope:** Phase 1 of [2026-12-29-audiobook-player-hardcover-design.md](superpowers/specs/2026-12-29-audiobook-player-hardcover-design.md). Add `MediaLibraryService`, single-file playback, lock-screen and Bluetooth controls, accurate VBR MP3 seeking, listening history, Playable vs Summary-only states, relink flow, and flag-based Chapter Injector review.
- **Status:** `v1.2.0-beta.2` was tested on Pixel 8 Pro on `feat/phase-1-core-player`. Beta feedback is tracked in `B12`–`B17` before merging into `main`.
- **Done when:** Single-file books play reliably in background on Pixel 8 Pro, summaries sync/unlink cleanly, and release R8 APK works.

## Next

### B12 — Open Chapter Injector from Player and edit existing chapters

- **Why it matters to a listener:** Fixes missing or wrong chapters right from the active book without re-picking the file or starting over.
- **Scope:** Move Chapter Injector access to a top-right icon on the Player screen (replacing the Library top-bar icon). Both that icon and the Summaries three-dot **Open in chapter injector** menu item must auto-stage and preload the active book's audio file. Pre-load existing embedded or previously injected chapters into the flag timeline so listeners can adjust errors. When running silence detection, keep existing flags in a distinct color and shape from newly suggested silence flags.
- **Done when:** Player and Summaries open Chapter Injector with the active file staged, existing chapters load and edit cleanly alongside silence-detect suggestions, and unit tests cover merging existing and detected flags.

### B13 — Library active-book rules and app animations

- **Why it matters to a listener:** Keeps your current book stable when browsing and makes moving through the app feel responsive.
- **Scope:** Opening a book must not make it the current book or update the hero card until you press Play. If you return home without pressing Play, the previous current book stays on the hero card. Add basic animations for general navigation (opening books, changing pages, going back) and button presses across the app.
- **Done when:** Browsing another book preserves the hero card until Play is pressed, navigation and buttons animate smoothly, and unit tests cover active-book updates.

### B14 — Playback layout, segmented chapter bars, and swipe-down exit

- **Why it matters to a listener:** Shows both chapter and book times clearly, makes seeking feel tactile, and smooths vertical navigation.
- **Scope:**
  - Show chapter elapsed and remaining time above the progress bar and overall book time below it. Remove the tap toggle between chapter and book time.
  - Tap `%` to toggle `1×` elapsed and total time for the overall book, with chapter `1×` time below it. Tap `%` again to hide both.
  - Blend the background gradient smoothly between the vertically snapping Player and Summaries pages so no hard line shows. Stop top chrome (such as the back button) from sliding awkwardly across pages.
  - Remove the Player back button. Swipe down from the Player to return to Library.
  - Replace the single notched progress bar with individual rounded-corner bars for each chapter. Make the active chapter bar slightly larger with stronger color. Keep scrub feedback and animate chapter prominence smoothly when seeking across chapters.
- **Done when:** Times, `%` toggle, gradient blend, swipe-down exit, and animated chapter bars work on Pixel 8 Pro and Compose previews match Light and Dark modes.

### B15 — Summaries completion gating, link offset, and menu cleanup

- **Why it matters to a listener:** Prevents mid-chapter spoilers, aligns summaries with books that have extra intros, and removes cluttered controls.
- **Scope:**
  - Remove the redundant Play button from the Summaries screen.
  - Replace the sync button with a chain icon next to the listening speed icon. Tap it to toggle synced vs unsynced (broken chain icon).
  - Unlink summaries by default when audiobook chapter count and summary chapter count do not match.
  - Keep all summaries hidden at book start. Unlock each chapter summary only after that chapter finishes (for example, unlock Chapter 1 when Chapter 2 starts).
  - Add a `+/-` chapter link offset when tapping the chain icon (for extra intros or prologues, such as audio Chapter 14 matching summary Chapter 12). Linked summaries continue advancing with playback at that offset.
  - Show `"Swipe down for player"` in the Summaries top bar.
  - Remove **Play** and **Edit/paste chapter summaries** from the Summaries three-dot menu. Keep **Open in chapter injector** (preloading fixed in `B12`).
  - Format the chapter dropdown label as `"Chapter X"` instead of `"Ch."` or bookmark.
- **Done when:** Completion-only unlocking, mismatch auto-unlink, `+/-` offset linking, chain icon, and menu cleanup work cleanly with unit tests for offset and unlock logic.

### B16 — Edit Book Details live color preview, intensity slider, and cover options

- **Why it matters to a listener:** Lets listeners preview colors immediately, tune glow strength, paste covers quickly, and restore original artwork.
- **Scope:**
  - Update accent colors immediately when tapping swatches instead of waiting for **Save**.
  - Add an intensity slider to control the strength of colors, gradients, and behind-cover glow.
  - Replace **Remove** cover art with a reset option that restores the original cover embedded in the audiobook file.
  - Show multiple Open Library cover choices when possible; keep single-cover fetch if multiple choices are not feasible.
  - Add **Paste image from clipboard** next to **Pick image**.
- **Done when:** Live swatch preview, intensity slider, cover reset, clipboard paste, and Open Library options (if feasible) work in `EditBookDetailsSheet` on Pixel 8 Pro.

### B17 — Settings unified theme, OpenRouter guide, Premium prompt, and boost haptics

- **Why it matters to a listener:** Simplifies theme settings, explains AI setup clearly, matches external prompt quality, and gives feedback on boost changes.
- **Scope:**
  - Keep only **System / Light / Dark** under **Appearance**. Remove manual accent color and match-book-cover toggles. Always tint all app accents (including Settings, Add Book button, and mini-player progress bar) from the current book's cover color. Fall back to Android Dynamic Color when no current book exists, and to **Terracotta** when Dynamic Color is unavailable.
  - Split **Listening** and **Summaries** into two separate Settings sections.
  - Add a `?` help icon next to **OpenRouter API key** that explains: what the API is and why it is needed; how to create a free account and get a key; that free usage works while paid models can be faster or higher quality; and that listeners who skip API keys can copy the prompt in Edit Summary, paste it into any LLM, and paste the output back for formatting, syncing, and spoiler protection.
  - Add a **Premium** option under **Summary styles** that uses the same prompt as external **Copy Prompt**. Note in its description that it likely needs a paid model because of token cost.
  - Format summary style descriptions as bulleted single-line points.
  - Add haptics when adjusting volume boost.
- **Done when:** Settings sections, unified cover-accent fallback, OpenRouter help dialog, **Premium** style, bulleted descriptors, and boost haptics work on Pixel 8 Pro with unit tests for the new prompt style.

### B9 — Unified Playback and Summaries pager with expanded Library groups

- **Why it matters to a listener:** Opens playback directly, lets you swipe between playback and summaries, and organizes books clearly.
- **Scope:** Remove Play and Summary buttons beside the current book card. Tap the current book to open Playback directly. Swipe up to snap cleanly to Chapter Summaries, and swipe down to snap back without stopping halfway. Expand Library groups into **Books** (loaded playable files), **Summaries** (missing or unlinked files), and **Read** (all completed books), plus filter and sort controls.
- **Done when:** Tested in `v1.2.0-beta.2` (`adacad5`); follow-up refinements are tracked in `B13`–`B15`.

### B10 — Chapter Injector metadata, AI chapter count, and preview speed

- **Why it matters to a listener:** Makes tuning silence detection faster and lets you fix book title and author before export.
- **Scope:** Read title and author metadata from the selected book and let the listener edit them. Use OpenRouter (when configured) to look up the expected chapter count. Add a preview playback speed cycle button (`1×`, `1.25×`, `1.5×`, `1.75×`, `2×`).
- **Done when:** Tested in `v1.2.0-beta.2` (`3bc941c`); preload and existing-chapter follow-ups are tracked in `B12`.

### B11 — Custom cover art and accent color editing

- **Why it matters to a listener:** Lets listeners replace missing or wrong cover art and adjust the app accent color to match.
- **Scope:** Shared Edit Book Details sheet with gallery picker (`1024px` downsample), Open Library fetch, cover remove, Auto/cover swatches/14-preset accent picker, Room `MIGRATION_1_2`, and JSON backup support.
- **Done when:** Tested in `v1.2.0-beta.2` (`36a61e7`); follow-up refinements are tracked in `B16`–`B17`.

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
