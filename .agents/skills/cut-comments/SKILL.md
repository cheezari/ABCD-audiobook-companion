---
name: cut-comments
description: Cutting code comments and commit messages of a change down to what ABCD keeps. Use before committing, before opening a PR, or when asked to tighten comments or commit messages.
---

# Cutting comments and commits

Adapted from `PaulWoitaschek/Voice`. A comment stays only when it explains a non-obvious *why*, and starts with a reason marker (see `AGENTS.md`). Commit messages stay one short line. Only touch what the branch or staged diff added or changed—never older untouched code.

## Comments

The author of a comment tends to keep it. Delegate the cut to a subagent that did not write the code. Give it this section and the diff only (`git diff origin/main...HEAD`, or `git diff --cached` for staged edits). Do not share this chat or your reasoning. Without subagents, read only the diff yourself.

For each added or changed comment:

- **Delete** it if the code or a better name says the same thing: restating code, labeling a section, describing a field, narrating what changed ("now uses", "added"), or commented-out code.
- **Delete** it if the marker does not fit. A "so..." clause that merely describes the next line is not a reason.
- **Keep** it if a reader cannot see the reason from the code alone and the marker matches. Trim to one sentence in Simplified Technical English. Fix the marker if a better one fits.

If code needs a comment just to be readable, prefer a clearer name or smaller helper.

Then verify:

```sh
python3 scripts/check_comment_reasons.py --staged
```

## Commit messages

Write one imperative line under 60 characters describing what changes for listeners (e.g. `Preserve cover colors in dark mode`), with no body except required trailers.

Do not rewrite commits already pushed unless the user asks.
