---
name: previews
description: Rendering ABCD Compose @Preview composables to PNG images without an emulator using the Android CLI (`android preview`). Use to inspect UI changes in Light and Dark mode.
---

# Rendering previews

Adapted from `PaulWoitaschek/Voice`. `android preview` from the Android CLI renders `@Preview` functions directly to PNGs without booting an emulator.

First check `which android`. If missing, tell the user and either fall back to Android Studio Preview or ask them to install the Android CLI (`https://developer.android.com/tools/agents/android-cli`).

## Default preview scope

- Render **Light and Dark mode only** (`@PreviewLightDark`, 2 images per composable).
- Skip `2×` font scale, landscape, split-screen, and tablet previews unless the user asks for them.

## Commands (macOS / zsh)

```sh
ANDROID_CLI_PREVIEW=1 \
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
android preview render 'gradle://.?:app@debug' \
  --fqn=com.cheezari.chaptercompanion.PlayerScreenKt.PlayerScreenYellowCoverPreview \
  -o <artifactDir>/previews
```

- Always single-quote `'gradle://.?:app@debug'` so `zsh` does not treat `?` as a glob.
- Set `ANDROID_CLI_PREVIEW=1` and `JAVA_HOME` (Android Studio JBR on macOS).
- Run outside the sandbox if `android` or Gradle cannot access `~/.android` or `~/.gradle`.
- Repeat `--fqn` to render multiple previews in one build.
- Pass `--component-tree` to write bounds, semantics, and source location JSON beside each PNG.
- Clear the output directory (`rm -rf <artifactDir>/previews`) before re-rendering so stale PNGs do not linger.

## ABCD preview patterns

- Wrap every preview in `AbcdTheme { Surface { ... } }` so Light/Dark colors apply accurately.
- Extract `internal fun *Content(...)` when a public composable reads disk files (like cover colors) or wraps a `ModalBottomSheet`. Keep public signatures free of preview-only defaults.
- For `ChapterInjectorScreen`, pass a non-existent `File("/nonexistent/sample.mp3")` so `isFile` stays `false` and `ExoPlayer` is never created in layoutlib.
- Keep reusable `@PreviewLightDark` functions clean, or remove throwaway previews before committing.

## Review workflow

1. Render PNGs into `<artifactDir>/previews`.
2. Inspect every rendered PNG with `read_file` (`MediaResolution = "high"`).
3. Embed the Light and Dark PNGs in a Markdown `carousel` artifact for side-by-side review.
4. If a visual flaw appears, fix it, clear `<artifactDir>/previews`, re-render, and re-inspect.

## Limits

Previews capture only their own window. Live sheets, dialogs, menus, system bars, SAF pickers, haptics, and FFmpeg behavior require an emulator or Pixel 8 Pro.
