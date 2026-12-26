---
name: design
description: ABCD's product and Material 3 Expressive design principles, adapted from Voice. Covers color and cover-extracted accents, typography, shapes, motion, spoiler-safe UX, accessibility, and design review checklists. Use when designing, building, or reviewing Compose UI.
---

# Designing for ABCD

ABCD is a calm, expressive companion to **Voice Audiobook Player**. It should feel focused, tactile, and trustworthy—especially around spoiler safety and audio file edits.

## Clean, not minimal

- Keep each screen (`Library`, `Book`, `Chapter Injector`, `Settings`) calm with one clear primary action. Put secondary options in sheets, expandable sections, or chips.
- Prefer smart defaults over new settings (e.g. `-20 dB`, `2 s` minimum silence, `hh:mm:ss` display). Add a setting only when listeners truly need different behavior.
- Destructive actions (deleting a book, clearing cache, overwriting files) use error colors and need a deliberate confirmation.
- No account, no ads, no backend server. Books, progress, API key, and cached summaries stay on the device.

## Material 3 Expressive

- Wrap screens in `AbcdTheme` and reuse `ExpressiveComponents.kt` (`BouncyPrimaryButton`, etc.) before creating new primitives.
- Use `ExpressiveMotion` specs (`BouncyPressSpec`, `SmoothSettleSpec`) and `Modifier.bouncyPress()` for tactile feedback.
- Group related controls inside rounded containers with consistent nested corner radii (outer corner minus inner padding).
- Use `ModalBottomSheet` for focused multi-step flows rather than cramped dialogs.
- Adapt layout to available width so tablets and split-screen panes remain readable.

## Color and cover accents

- Use `MaterialTheme.colorScheme` roles in container/on-container pairs. Avoid hardcoded hex colors in screens/components.
- Scope cover-derived seed colors (`extractSeedColorFromCoverBytes`) through `CoverTheme` on the Library hero card and `BookScreen` only. Keep app chrome on the user palette.
- Test against `AccentPreset` options (`AMBER`, `SAGE`, `SLATE_BLUE`, `TERRACOTTA`, `PLUM`) and Dynamic color when enabled.
- Never convey state (selected pause, locked spoiler, export error) by color alone—pair color with an icon, shape, or clear label.

## Type and numbers

- Use `MaterialTheme.typography` roles from `buildAppTypography`.
- Apply `.tabular()` (`fontFeatureSettings = "tnum"`) to timestamps, durations, dB thresholds, and chapter numbers so columns never jitter during edits.
- Check long book titles and chapter headings at `1.5×` and `2×` font scale.

## Spoiler-safe UX

- Chapters past `lastListenedChapter` must never reveal titles, plot details, or summary bodies before the user explicitly taps the lock icon.
- Make the current bookmark adjustment (`-` / `+`) and spoiler-safe quick-jump menu obvious and reversible.
- Make locked vs. unlocked state visually unmistakable without color alone.

## Motion and accessibility

- Respect system animation settings (`MotionDurationScale`). Nothing should break when animations are off.
- Hide decorative icons/shapes from TalkBack (`contentDescription = null`).
- Keep interactive touch targets at least 48dp and ensure full-row toggle controls use proper `Role` semantics.
- Mark section titles with `semantics { heading() }`.

## Checking a design

Verify: light and dark mode, a non-default `AccentPreset`, cover accent on a very bright and very dark cover, `1.5×` and `2×` font scale, animations off, landscape / short pane, and real chapter output opened in Voice Audiobook Player on Pixel 8 Pro. Use [previews](../previews/SKILL.md) for fast static states and device testing for SAF/FFmpeg/sheets.
