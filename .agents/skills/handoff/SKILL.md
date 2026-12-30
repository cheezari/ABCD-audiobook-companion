---
name: handoff
description: Running session start, backlog updates, wrap-up commits, and affected-doc checks. Use at session start, when wrapping up, before releases, or when switching agents.
---

# Session handoff

ABCD keeps one home for every fact so docs stay short and accurate.

## Session rules

1. **Start:** Read `docs/HANDOFF.md` and `docs/BACKLOG.md`, then suggest one item.
2. **One item per branch:** Work on one backlog item per chat and per branch. Do not commit work to `main`.
3. **"Add to backlog":** Record the item in `docs/BACKLOG.md` and do not build it.
4. **"Wrap up":** Run checks, update `docs/HANDOFF.md`, `docs/BACKLOG.md`, and `docs/DECISIONS.md` (when a decision was made), and commit on the branch.
5. **Release order:** Publish a beta release and wait for the owner to confirm it on their phone before publishing a stable release.
6. **Release notes:** Put a `### What's New` bullet list in the annotated tag message (`git tag -a vX.Y.Z -m "..."`). `.github/workflows/release.yml` appends the full changelog automatically.

## Update only the docs a change affects

| What changed | Update this file |
|---|---|
| Listener-facing feature, setup, build requirement, or phase status | `README.md` (Feature Status and Implementation Timeline) and GitHub description (`gh repo edit`) |
| Product scope or default setting | `docs/PROJECT_SPEC.md` |
| Source file added, moved, or removed | `.agents/skills/architecture/SKILL.md` |
| Architectural or product decision made | `docs/DECISIONS.md` (newest first) |
| Backlog item added, started, or finished | `docs/BACKLOG.md` |
| Current branch, checks, or next step | `docs/HANDOFF.md` (keep under one page) |

## Wrap-up steps

1. Check `git status -s` and `git log -n 5 --oneline`.
2. Check whether `$(git rev-parse --git-dir)/council.md` exists and note any open rows. Never commit `council.md`.
3. Run the checks that fit the change (`python3 scripts/check_comment_reasons.py --staged`, and Gradle tests/lint when app code changed).
4. Update `docs/HANDOFF.md` (under one page) with the current backlog item, branch, last checks, and exact next step.
5. Update `docs/BACKLOG.md` and `docs/DECISIONS.md` if affected.
6. Update only the other docs from the table above that the change affects.
7. Screen `README.md` and the GitHub repository description (`gh repo view --json description`) after every change. Keep both in plain, listener-friendly English with all important information. Confirm the **Feature Status** (Implemented, In Progress, Planned) and **Implementation Timeline** (Phases 0–4) match current work. Update the GitHub description with `gh repo edit --description "..."` whenever it drifts.
8. Commit on the feature branch with one imperative line under 60 characters.
9. Keep all docs in Simplified Technical English (short sentences, active voice).
