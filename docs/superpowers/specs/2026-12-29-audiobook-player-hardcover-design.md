# ABCD Audiobook Player & Hardcover Design Spec

Date: 2026-12-29

## Intent and Why

ABCD began as a tool to inject chapters into audiobook files.
It then became a spoiler-safe chapter summary companion for Voice Audiobook Player.
Switching between a player app and a summary app creates daily friction.
Tracking reading progress in Hardcover by hand adds more friction.

This overhaul turns ABCD into a local audiobook player with built-in chapter injection, spoiler-safe summaries, and Hardcover sync.
The goal is one calm app for local listening, summaries, and progress updates.

## Goals

- Play local DRM-free audiobooks with Jetpack Media3 (`MediaLibraryService`).
- Keep lossless `-c copy` chapter injection linked to library books.
- Sync spoiler-safe chapter summaries to playback, with a per-book unlink toggle.
- Sync progress to Hardcover as a percentage mapped to the linked edition unit.
- Check remote Hardcover progress before pushing, to avoid overwriting KOReader updates.
- Add persistent SAF folder scanning and multi-file MP3 books in Phase 3.
- Add Android Auto support in Phase 4 for developer-mode use.

## Non-Goals

- Audiobookshelf server streaming or offline downloads.
- Syncthing multi-device folder sync with sidecar files.
- Home-screen widgets.
- Shake-to-reset sleep timer.
- Google Play certification for multiple car head units.

## Anti-Goals

- Never delete summaries, history, bookmarks, or Hardcover links when audio files move or vanish.
- Never overwrite newer Hardcover progress from KOReader without asking the listener.
- Never show locked chapter titles or summaries, including in Android Auto.
- Never log API keys, Hardcover tokens, titles, authors, file paths, SAF URIs, or summary text.
- Never include API keys or tokens in Android cloud backups or JSON library exports.

## Constraints and Safety Rules

- Keep ABCD as one Android module (`:app`) unless real scale requires splitting.
- Keep full R8 shrinking and `arm64-v8a` release APKs.
- Keep the `.debug` package suffix so `ABCD Debug` installs beside `ABCD`.
- Exclude the OpenRouter API key and Hardcover token in `backup_rules.xml` and `data_extraction_rules.xml`.
- Keep audio streams lossless with `-c copy`, using `-map 0:a` only when cover art breaks muxing.
- Never overwrite a user's original audio file in place while writing chapters.
- Test signed release APKs after adding Media3, Room, and Android Auto to catch R8 issues.

## Approaches Considered

### Option 1 — Build Media3 and Room into ABCD (Selected)

Keep ABCD's Compose UI, cover accents, chapter injector, and spoiler-safe summaries.
Add Media3 (`MediaLibraryService`), Room storage, Hardcover GraphQL sync, and Android Auto.

- **Trade-offs:** We must build and test player reliability ourselves.
- **Why selected:** It avoids GPLv3 copyleft and avoids porting ABCD into Voice's multi-module codebase.
  It matches the narrowed feature set cleanly.

### Option 2 — Fork `PaulWoitaschek/Voice` (Rejected)

Clone Voice and add FFmpegKit injection, OpenRouter summaries, and Hardcover sync inside it.

- **Trade-offs:** Gives a proven player right away, but requires GPLv3 licensing and heavy UI porting.
  Pulling upstream Voice updates becomes hard after large edits.
- **Why rejected:** Audiobookshelf and Syncthing sync are non-goals, so the fork cost is too high.

### Option 3 — Bridge Voice via `MediaController` or Notification Listener (Rejected)

Keep Voice as the player and read its playback state from outside.

- **Trade-offs:** Low build effort, but fragile across restarts and Android versions.
- **Why rejected:** Voice does not expose clean chapter indices to other apps.

## Decided Product Design

### 1. Two Book Audio States

Each library book belongs to one of two states:

1. **Playable:** Linked to one or more valid audio files.
   Shows playback controls, progress, chapter list, and summaries.
2. **Summary-only:** Covers manually added books and books whose linked audio file moved or disappeared.
   Shows summaries, manual tracking, and a **Link file** or **Relink file** action.
   When a previously linked URI fails, show a subtle missing-file hint.

Deleting or moving an audio file never removes a book.
Summaries, chapter bookmarks (`lastListenedChapter` and `highestUnlockedChapter`), listening history, and Hardcover links always remain intact.
Timestamped audio bookmarks are not part of Phase 0 or Phase 1.

### 2. Core Playback (`MediaLibraryService`)

Use `MediaLibraryService` from Phase 1.
Phone playback, lock-screen controls, Bluetooth buttons, and Phase 4 Android Auto all share one service.

Core features:

- Single-file playback for M4B, MP3, M4A, OGG, and OPUS in Phase 1.
- Check `takePersistableUriPermission` when linking a file.
  If a provider refuses permanent access, warn the listener to pick a local file (builder call).
- Foreground playback with `FOREGROUND_SERVICE_MEDIA_PLAYBACK` notification.
- Lock-screen and Bluetooth media button support.
- Audio focus handling for calls and navigation prompts.
- Pause on headphone unplug or Bluetooth disconnect.
- Per-book playback speed (`1.0×` to `2.5×`, `0.05×` step).
- Skip silence toggle via ExoPlayer.
- Optional volume boost via Android `LoudnessEnhancer`.
- Jump controls (`±15s` / `±30s`) and previous/next chapter buttons.
- Auto-rewind on resume after a pause.
- Skip silence, volume boost, jump length, and auto-rewind are global settings in Phase 1 (builder call).
- Accurate VBR MP3 seeking with `Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING`.
- Exact position memory saved across pauses, seeks, and restarts.
- Listening history that logs plays, pauses, seeks, and headset or car starts for undo.

A sleep timer is optional and minimal.
It is not a priority for Phase 1.

### 3. Spoiler-Safe Summary Sync and Unlink Toggle

Store `currentPositionMs` and `highestUnlockedChapter` as separate fields.
Rewinding to re-hear a passage never re-locks summaries the listener already reached.

Each book has a **Sync summaries with playback** toggle:

- **Linked (default for Playable books):** Playback updates `highestUnlockedChapter` automatically as chapters advance.
- **Unlinked:** Manual `-`/`+` controls and the chapter dropdown move the summary bookmark independently.
  This handles audiobooks whose embedded chapters differ from print or AI-generated chapters.

Summary-only books always use manual controls.

### 4. Chapter Injector Integration

Open the Chapter Injector from the Library top bar or from a chapter-less Playable book.
Once Media3 playback is ready (Phase 1), review silence markers with audio instead of a raw timestamp list:

- Show detected silence timestamps as interactive flags on the audio progress bar.
- Show a review counter (for example, `Flag 4 of 27`) with an optional list view for overview.
- Let the listener jump to **Previous Flag** or **Next Flag**, or tap a flag directly, to listen for a few seconds.
- Provide one-tap **Approve** (marks a real chapter break) and **Reject** (dismisses a false pause).
  Both actions advance automatically to the next unreviewed flag.
- Keep fine-tuning controls: `-1s` / `+1s` nudge, optional custom title, and **Add break here** at the current position.

Write the exported file to a new SAF URI or temp copy, never overwriting the source file in place.
After export succeeds, offer to attach the new file to the book.
Attaching reloads chapters while keeping playback position, summaries, listening history, and the Hardcover link.
Do not auto-advance `highestUnlockedChapter` when attaching new chapters or toggling **Sync summaries with playback** back on (builder call).
Offer a one-tap prompt to match the summary bookmark to the current chapter instead.

### 5. Hardcover Sync (Percentage Model and Remote-First Check)

Hardcover API endpoint: `https://api.hardcover.app/v1/graphql`.

- **Authentication:** Store a Personal Access Token (PAT) in backup-excluded preferences.
  Verify the token with a GraphQL `me` query in Settings.
  Omit the token from JSON backups, logs, and diagnostics.
- **Book and Edition Linking:** Provide a manual search and edition picker similar to `hardcoverapp.koplugin`.
  Store `hardcoverBookId`, `hardcoverEditionId`, `editionAudioSeconds`, `editionPages`, `hardcoverUserBookId`, and `hardcoverReadId`.
- **Universal Percentage Model:** Compute `progressFraction` (`0.0` to `1.0`) from raw audio time (`currentPositionMs / totalDurationMs`).
  Never scale by playback speed.
  For Summary-only books, `0` is `0.0` and chapter `k` of `N` maps to `k / N` (builder call).
- **Unit Conversion on Push:** Hardcover's `update_user_book_read` mutation accepts `progress_seconds` or `progress_pages`, not a raw percentage.
  Convert `progressFraction` to the linked edition's native unit:
  - If `editionAudioSeconds > 0`, send `progress_seconds = round(progressFraction * editionAudioSeconds)`.
  - Else if `editionPages > 0`, send `progress_pages = round(progressFraction * editionPages)`.
  - If an edition has neither unit, warn during linking and require a different edition (builder call).
- **Remote-First Conflict Check:** Before pushing, query remote progress and normalize it to `remoteFraction`.
  If remote is ahead of local by more than the conflict threshold (1% — builder call), prompt the listener.
  Offer two choices: jump local playback to `remoteFraction`, or keep and push local progress.
  If remote is behind local, push local progress without prompting (builder call).
- **Triggers and Queue:** Sync on pause, chapter change, book completion, and manual **Sync now**.
  Queue failed updates offline with retry and backoff to respect rate limits (10 burst / 60 per minute on free tier).
  If a background retry finds remote ahead by more than 1%, pause that item and prompt on next app open.
- **Hasura Mutation Safety:** Create a `user_book` with `status_id = 2` and a read session if none exist yet (builder call).
  Set `status_id = 3` (Read) when the listener marks the book Read or finishes the final chapter (≥ 99%).
  Preserve `edition_id` and `started_at` in `update_user_book_read` to avoid null-overwrite errors.

### 6. SAF Folder Scanning and Multi-File MP3 Books (Phase 3)

- Request one persistent `ACTION_OPEN_DOCUMENT_TREE` folder grant.
- Scan folders with `ContentResolver.query` instead of slow `DocumentFile` traversal.
- Sort multi-file MP3 books with natural filename order and stitch them into one continuous timeline using `BookFile`.
- Support seeking across file boundaries and combined chapter markers.
- When files contain embedded ID3 chapters, offset them by each file's cumulative start time (builder call).
  Otherwise, treat each audio file boundary as one chapter.
- When a rescan cannot find a book's files, switch the book to **Summary-only** with a relink option.
  Never delete the book or its data.

### 7. Android Auto (Phase 4)

- Reuse the Phase 1 `MediaLibraryService`.
- Add `res/xml/automotive_app_desc.xml` with `<uses name="media" />`.
- Declare both `androidx.media3.session.MediaLibraryService` and `android.media.browse.MediaBrowserService` intent filters.
- Show the **current chapter** position and duration on the car progress bar (matching Voice).
- Keep the car browse tree to books only (Current / Library) so locked chapter titles cannot leak.
- Show the book title as the Now Playing title.
  Show the chapter title as subtitle only when it is unlocked; otherwise show generic `Chapter N` (builder call).
- Serve cached cover art through `FileProvider` content URIs, never internal `file://` paths.
- Target developer-mode sideloading on the owner's Pixel 8 Pro.
  Use distinct names (`ABCD` and `ABCD Debug`) so both do not collide in Android Auto.

## Data Model Direction (Room and JSON Migration)

Migrate live storage from flat JSON (`abcd_library_books.json`) to Room in Phase 0:

- `Book`: Core metadata, audio state, `savedSummaryText`, `currentPositionMs`, `highestUnlockedChapter`, `syncSummariesWithPlayback`, speed override, timestamps.
  Keeping `savedSummaryText` on `Book` ensures summaries survive chapter reloads and unlinked print chapters (builder call).
- `BookFile`: `bookId`, `uri`, `orderIndex`, `durationMs`.
  Create this table in Phase 0 so Phase 3 multi-file books need no schema rewrite.
- `BookChapter`: `bookId`, `orderIndex`, `title`, `startMs`, `endMs`.
- `ListeningEvent`: `bookId`, `eventType`, `fromPositionMs`, `toPositionMs`, `timestampMs`, `triggerSource`.
- `HardcoverLink`: `bookId`, `hardcoverBookId`, `hardcoverEditionId`, `editionAudioSeconds`, `editionPages`, `hardcoverUserBookId`, `hardcoverReadId`, `lastSyncedFraction`.
- `PendingSync`: `bookId`, `progressFraction`, `statusId`, `queuedAtMs`, `attemptCount`, `hasRemoteConflict`.
- `ExportRecord`: `bookId`, `exportedAtMs`, `chapterCount`, `outputFormat` (preserves existing `exportHistory`).

Run a one-time migration from `abcd_library_books.json` into Room on first launch after upgrade.
Keep the original JSON file untouched as a fallback until migration succeeds.
Keep JSON backup export and import compatible with v1 backups and add portable Room fields (builder call).
Omit device-specific `BookFile` SAF URIs from exports so restored books ask to relink on a new phone.
Omit API keys and tokens from all backups.

## Phased Roadmap

1. **Phase 0 — Foundation and Safety:** Complete `B1` (protect migration and JSON import/export), `B2`, `B3`, `B4`, `B5`, `B6`, and `B7` from [docs/BACKLOG.md](../../BACKLOG.md).
   Fix `B2` and `B3` before migrating chapters into Room so bad chapter indices do not migrate.
   Move orchestration out of `MainActivity.kt` into ViewModels (`L1`) and migrate storage to Room.
2. **Phase 1 — Core Media3 Player and Synced Summaries:** Build `MediaLibraryService`, single-file playback, background/lock-screen/Bluetooth controls, accurate VBR MP3 seeking, position memory, listening history, mini-player, full player screen, Playable vs Summary-only states with relink flow, synced/unlinkable summaries, and the flag-based Chapter Injector review flow.
3. **Phase 2 — Hardcover Sync:** Add PAT setup in Settings, book and edition linking, percentage-mapped GraphQL sync, remote-first conflict prompt, and offline retry queue.
4. **Phase 3 — SAF Folder Scanning and Multi-File MP3 Books:** Add persistent folder scanning, natural-sorted multi-file playback via `BookFile`, and safe fallback to Summary-only when files disappear.
5. **Phase 4 — Android Auto:** Add automotive manifest metadata, book-only browse tree, `FileProvider` cover art, current-chapter progress bar, and DHU plus car testing.

## What Is Left to the Builder

- Exact mini-player and full player screen layout inside Material 3 `1.4.0`.
- Room DAO shapes, indices, and migration test fixtures.
- Exact default auto-rewind duration (proposed: 3 seconds after pauses over 30 seconds).
- Exact pre-roll offset when jumping to a Chapter Injector flag and flag color tokens.
- Exact remote-conflict threshold (proposed: 1% difference).
- Retry backoff timing for `PendingSync`.
- Test structure for each phase.
