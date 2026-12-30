# ABCD — Audiobook Chapter Decoder (Project Spec)

## 1. Overview & Target Setup
- **App Name:** ABCD — Audiobook Chapter Decoder (`com.cheezari.chaptercompanion`)
- **Repository:** `https://github.com/cheezari/ABCD-audiobook-companion` (`main` branch, Kotlin)
- **Platform & Testing:** Android (Kotlin + Jetpack Compose, Material 3 `1.4.0`), tested on Google Pixel 8 Pro alongside **Voice Audiobook Player**
- **Primary Goals:**
  - Summaries-first Library with minimal cache storage (metadata, cover thumbnails, durations, chapters, bookmarks, and summaries only — no audio stored).
  - Read total duration and embedded chapter boundaries directly from audiobook files via `FFprobeKit` over SAF.
  - Listening speed calculator (`1.0×`–`2.5×`, `0.05×` step) with a global default in Settings and independent per-book overrides.
  - Provide chapter-by-chapter OpenRouter context summaries (`Bullets`, `Companion`, or `Custom` prompt styles, `temperature = 0.3`) with strict spoiler protection and live speed-adjusted chapter durations.
  - Full-screen Edit Summary dialog with a pre-filled external AI **Copy Prompt** button, one-tap **Paste** and **Clear** (with Undo), live chapter count, and Markdown/code-fence stripping.
  - JSON library backup export/import and in-app GitHub Releases updater (stable and optional beta channels) with signed `arm64-v8a` release APKs.
  - Separate ephemeral Chapter Injector tool for silence detection and lossless `-c copy` chapter muxing (MP3 ID3 and M4B fallback) that deletes staged audio on export, exit, and app close.
  - Custom adaptive and legacy launcher icons generated from `logo.jpeg`.

## 2. Architecture
- The single-module layout, source file map, and boundary rules live in [.agents/skills/architecture/SKILL.md](../.agents/skills/architecture/SKILL.md).

## 3. Audio, Storage & UX Defaults
- **Silence Detection Defaults:** `-20 dB` threshold and `2s` minimum silence duration, formatted as `hh:mm:ss`.
- **Listening Speed Defaults:** `1.0×` default (`1.0×`–`2.5×`, `0.05×` step). Books without an override follow Settings; changing speed on a book never affects other books.
- **Summary Prompt Defaults:** `Bullets` style by default with `openrouter/free`. `Custom` falls back to `Bullets` when empty.
- **Media Edge Cases:** Preserve audio streams (`-c copy`); strip embedded cover art (`-map 0:a`) only when needed for muxing compatibility.
- **Storage & Security:** Use SAF `content://` URIs; stage FFmpeg work only in `cacheDir/ephemeral_injector/` and delete immediately after use, on exit, and on app start/close. Never commit `local.properties` or API keys.
- **Spoiler Guardrail:** Never surface chapter titles, events, or summaries past `lastListenedChapter` unless explicitly unlocked. Speed-adjusted duration may remain visible on locked chapters.

## 4. Related Docs
- Workflow and sync rules: [AGENTS.md](../AGENTS.md) and [.agents/skills/handoff/SKILL.md](../.agents/skills/handoff/SKILL.md) (update only the docs a change affects).
- Backlog: [docs/BACKLOG.md](BACKLOG.md).
- Decisions: [docs/DECISIONS.md](DECISIONS.md).
- Detailed redesign spec: [docs/superpowers/specs/2026-12-26-voice-redesign-design.md](superpowers/specs/2026-12-26-voice-redesign-design.md).
- Planned player and Hardcover overhaul spec: [docs/superpowers/specs/2026-12-29-audiobook-player-hardcover-design.md](superpowers/specs/2026-12-29-audiobook-player-hardcover-design.md).
