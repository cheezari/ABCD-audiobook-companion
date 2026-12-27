---
name: council
description: Reviewing a branch or uncommitted change with a council of independent reviewers, each with one view (bugs, the brief, simplicity, rules, the listener), then fixing findings until no high or medium finding remains. Use when asked for a council review, a thorough review before committing or opening a PR, or when finishing a large change.
---

# Council

Adapted from `PaulWoitaschek/Voice`. Each seat reviews the diff from one view without knowing the author's reasons. You are the chair: you start the seats, keep the ledger, rate and fix findings, and review again. Do not ask before fixing a High or Medium finding.

## 1. Prepare

- Commit work when reviewing a branch. For uncommitted workspace edits, clearly note that the review uses `git diff HEAD` plus untracked files.
- When on a feature branch, run `git fetch origin main` and review against `origin/main` (local `main` may be stale).
- Find the brief: the user request, issue, or relevant section of `docs/PROJECT_SPEC.md`. With none, write a three-sentence brief from the diff/commits and say so in your report.
- Open the [ledger](#the-ledger). If one exists for this branch, continue it.

## 2. Seats

Pick seats from what the diff can break. A small fix with tests can need one or two seats. A new screen, FFmpeg/SAF logic, persistence change, or spoiler-protection change needs all applicable seats. State in the report which seats ran and why.

Give each seat to its own subagent in parallel, except **Simplicity**, which runs [last](#5-repeat). Each seat receives only the brief, the diff, the ledger, and its task below. Do not pass this conversation or your rationale. Without subagents, run each seat yourself one at a time.

When available, use a faster/lighter model for **Rules** and **Simplicity** (matching Voice's Sol/Sonnet split), and the session model for all other seats.

| Seat | When | Task |
|---|---|---|
| Bugs | Most diffs | Find what breaks: crashes, lost books or progress, wrong chapter timestamps, FFmpeg failures or re-encoding instead of `-c copy`, leaked SAF temp files, spoiler leaks past `lastListenedChapter`, races, broken tests. |
| Brief | Most diffs | Check that each requirement of the brief is met and tested. Flag anything built that the brief leaves out or did not ask for. |
| Simplicity | Last, when logic is added | Apply the complexity rule in `AGENTS.md`: find stored data, migrations, settings, dependencies, single-use abstractions, or dead code for impossible cases that can be removed. Name the smaller version. |
| Rules | When code, comments, or strings change | Check logging/privacy (no API keys, titles, URIs, paths, or summaries), `AGENTS.md` comment markers, affected docs sync (see [handoff](../handoff/SKILL.md)), and applicable skills (`architecture`, `coding`, `format-and-test`). For Kotlin, check default arguments and callers per [coding](../coding/SKILL.md). |
| Listener | Only with a [reason](#the-listener-seat) | Check only what its listed reasons name. |

Every finding must include:

- file and line,
- the concrete case: where the listener is, what they do, and what goes wrong (for Simplicity: what can go and why behavior stays the same),
- a rating.

Omit any finding without a concrete case. Do not re-report rows already in the ledger unless a fix failed or you have a new argument against a `wrong` row (in which case name the row).

### The Listener seat

This seat is expensive. Start it only with a reason below and tell it only those reasons.

| Reason | Check |
|---|---|
| Diff changes a screen, card, sheet, tab, or theme layout. | Render Compose previews ([previews](../previews/SKILL.md)) and check against [design](../design/SKILL.md). Check light/dark, cover accent contrast, and 1.5×/2× font scale. |
| No unit test can prove the flow (SAF picker, FFmpeg muxing, Voice Audiobook Player chapter display, OpenRouter API round-trip). | Verify manually on Pixel 8 Pro or emulator and note exact steps and results. If device tools are unavailable, record it as blocked in the report. |

Skip the Listener seat when unit tests cover the change or for pure refactors, docs, or build tweaks.

## 3. Rate

Merge duplicate findings. Verify each finding in the code before rating it.

- **High:** crash, lost library/progress data, exposed API key or private data, spoiler leaked past `lastListenedChapter`, audio re-encoded when `-c copy` is required, wrong behavior in a normal flow, broken build or tests, or a failed brief requirement.
- **Medium:** wrong behavior in a realistic edge case, missing test for new logic, unrequested scope, removable complexity, or a violated rule in `AGENTS.md`.
- **Low:** naming, minor style, small cleanup, or a nearly impossible case.

When unsure, pick the higher rating. Add every finding to the ledger as `open` before fixing anything.

## 4. Fix

- Fix all High and Medium findings. If one is incorrect, do not fix it; mark it `wrong: <reason>`.
- Weigh rare Medium edge cases against the complexity rule in `AGENTS.md`. If fixing it adds significant state, branching, or maintenance, mark it `left out: <reason>` and mention it in the report/PR.
- Fix Low findings only when small and clearly beneficial; otherwise mark `skipped`.
- If a finding claims the brief itself is wrong, stop and ask the user.
- Run [format-and-test](../format-and-test/SKILL.md), then commit the fixes (when working on a branch). Update each fixed row to `fixed in <commit>`.

## 5. Repeat

Run another round when a fix introduced new logic or uncertainty. Select seats as in step 2. Stop when no row is `open` and no fix needs re-review. Run at most 4 rounds. If round 4 still has an open High or Medium row, stop, show it, and ask the user.

Run **Simplicity** on the final diff so it sees code added by fixes. Simplicity fixes only remove code. If a removal changes behavior, re-run the seat that verifies it.

## 6. Report

Show the final ledger. State explicitly which seats ran (and if Listener did not run, why). Do not paste round-by-round transcripts into PR descriptions.

## The ledger

Store the ledger inside the Git directory so it persists across sessions without ever being committed:

```sh
echo "$(git rev-parse --git-dir)/council.md"
```

One row per finding. Merge seats on duplicate findings.

```markdown
| # | Round | Seat | Rating | Finding | State |
|---|---|---|---|---|---|
| 1 | 1 | Bugs | High | `ChapterEngine.kt:80`: Unchecked pause shifts sequential numbering. | fixed in `1a2b3c4` |
| 2 | 1 | Simplicity | Medium | Helper wrapper has one caller and can be inlined. | wrong: reused by Library tab export |
| 3 | 2 | Rules | Low | Comment restates the next line. | skipped |
```

- **State:** `open`, `fixed in <commit>`, `wrong: <reason>`, `left out: <reason>`, or `skipped`.
- Never delete a row. Reopen a row with the new round number if a fix failed.
- Reopen a `wrong` row only with an argument its reason does not answer.
