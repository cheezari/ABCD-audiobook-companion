---
name: coding
description: Kotlin conventions for ABCD. Use when writing or reviewing Kotlin code.
---

# Kotlin conventions

## Default arguments

Require arguments unless omission has a clear, safe meaning.
Put defaults needed only by tests or previews in test/preview helpers.
When reviewing defaults, check what happens if a caller forgets an argument (especially `lastListenedChapter`, `isSelected`, file extensions, or SAF URIs).
