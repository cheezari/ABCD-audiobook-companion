---
name: previews
description: Rendering ABCD Compose @Preview composables to PNG images without an emulator using the Android CLI (`android preview`). Use to inspect UI changes across light/dark, font scales, tablet/landscape widths, and accent presets.
---

# Rendering previews

Adapted from `PaulWoitaschek/Voice`. `android preview` from the Android CLI renders `@Preview` functions directly to PNGs without booting an emulator.

First check `which android`. If missing, tell the user and either fall back to Android Studio Preview or ask them to install the Android CLI (`https://developer.android.com/tools/agents/android-cli`).

## Commands

```sh
android preview list :app@debug --all
android preview render :app@debug --fqn=com.cheezari.chaptercompanion.ChapterizerTabKt.SomePreview
```

- Pass `:app@debug` (ABCD has one module and no `foss`/`play` flavors).
- Repeat `--fqn` to render multiple previews in one build.
- Pass `-o <dir>` to control output directory.
- Pass `--component-tree` to write bounds, semantics, and source location JSON beside each PNG.

## Useful preview cases

| Annotation | Case |
|---|---|
| `@PreviewLightDark` | Light and dark |
| `widthDp = 384, heightDp = 300` | Split screen |
| `device = "spec:width=891dp,height=411dp"` | Short landscape phone |
| `device = Devices.TABLET` | Tablet |
| `fontScale = 2F` | Large text |

Wrap every preview in `AbcdTheme { Surface { ... } }` so dark mode and surface roles apply accurately. For bright/dark cover accents, pass sample `coverAccentColor` values. For RTL, wrap in `CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl)`.

Preview stateless composables (not `ChapterDecoderApp` directly if it reads SharedPreferences or launches pickers). Remove throwaway inspection previews before committing.

## Limits

Previews capture only their own window. Sheets, dialogs, menus, system bars, SAF pickers, and FFmpeg behavior require an emulator or Pixel 8 Pro.
