---
name: previews
description: Rendering ABCD Compose @Preview composables to the Android Compose Preview sidecar pane (or PNGs via CLI fallback). Use for every UI change to inspect Light and Dark mode.
---

# Rendering previews

Always show rendered previews in the **Android Compose Preview** sidecar pane after every UI change so the owner never has to ask.

## Default preview scope

- Render **Light and Dark mode only** (`@PreviewLightDark`, 2 images per composable).
- Skip `2×` font scale, landscape, split-screen, and tablet previews unless the user asks for them.

## Primary workflow (Android Compose Preview sidecar)

1. Read `~/.android/cli/sidecars/compose-preview.json` (run outside the sandbox if blocked; do not silence stderr with `2>/dev/null`).
2. Confirm the sidecar responds at `<URL>/api/status`.
3. Render the changed previews with `POST <URL>/api/session` (or `POST <URL>/api/render` after edits) using header `X-Sidecar-Conversation: <conversation-id>` and `"wait": true`:

```sh
curl -s -X POST http://127.0.0.1:<PORT>/api/session \
  -H "X-Sidecar-Conversation: <conversation-id>" \
  -H 'Content-Type: application/json' \
  -d '{
    "project_dir": "/Users/cheezari/AndroidStudioProjects/ABCDAudiobookChapterDecoder",
    "reference": "gradle://.?:app@debug",
    "fqns": ["com.cheezari.chaptercompanion.LibraryScreenKt.LibraryScreenPreview"],
    "wait": true
  }'
```

   - No extra `build_args` are needed on this macOS setup.
   - Only call `POST /api/render` after all code edits are saved.
4. Inspect every rendered image listed in the job `images` array using `read_file` (`MediaResolution = "high"`). Fix visual flaws and re-render if needed.
5. In the reply, include `[Android Compose Preview](sidecar://android-cli-plugin/compose-preview/)` when the sidecar is running.

## Fallback workflow (direct CLI, only if sidecar is not running)

If `~/.android/cli/sidecars/compose-preview.json` is missing or unresponsive, tell the user to open the **Android Compose Preview** pane, or render PNGs directly:

```sh
ANDROID_CLI_PREVIEW=1 \
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
android preview render 'gradle://.?:app@debug' \
  --fqn=com.cheezari.chaptercompanion.PlayerScreenKt.PlayerScreenYellowCoverPreview \
  -o <artifactDir>/previews
```

- Always single-quote `'gradle://.?:app@debug'` so `zsh` does not treat `?` as a glob.
- Clear the output directory (`rm -rf <artifactDir>/previews`) before re-rendering so stale PNGs do not linger.
- Inspect every rendered PNG with `read_file` (`MediaResolution = "high"`).

## ABCD preview patterns

- Wrap every preview in `AbcdTheme { Surface { ... } }` so Light/Dark colors apply accurately.
- Extract `internal fun *Content(...)` when a public composable reads disk files (like cover colors) or wraps a `ModalBottomSheet`. Keep public signatures free of preview-only defaults.
- For `ChapterInjectorScreen`, pass a non-existent `File("/nonexistent/sample.mp3")` so `isFile` stays `false` and `ExoPlayer` is never created in layoutlib.
- Keep reusable `@PreviewLightDark` functions clean, or remove throwaway previews before committing.

## Limits

Previews capture only their own window. Live sheets, dialogs, menus, system bars, SAF pickers, haptics, and FFmpeg behavior require an emulator or Pixel 8 Pro.
