---
name: handoff
description: Updating session handover state, README, spec, architecture docs, and GitHub description. Use before every push to GitHub, before finishing a milestone, ending a session, or switching agents.
---

# Session handoff

ABCD keeps handover state and docs in sync so every agent and listener sees the current app. Run this checklist before every `git push` to GitHub, before finishing a milestone, or when ending a session.

## Files to review

1. `docs/HANDOFF.md` — live branch state, latest tag, local unstaged files, last verified checks, and next steps.
2. `AGENTS.md` — Project status bullets (feature files, shipped features, unit tests, pending focus).
3. `docs/PROJECT_SPEC.md` — update when product scope, architecture, or defaults change.
4. `README.md` — user-facing features, build/release notes, and project structure table.
5. `.agents/skills/architecture/SKILL.md` — update when source files are added, moved, or removed.
6. GitHub repository description — check with `gh repo view cheezari/ABCD-audiobook-companion --json description`. Update with `gh repo edit` when user-facing capabilities change.
7. Release notes — when tagging a release (`v*`), put a `### What's New` bullet-point overview in the annotated tag message. `.github/workflows/release.yml` appends the full changelog automatically.
8. `$(git rev-parse --git-dir)/council.md` — active branch review ledger (never committed, managed by `council`).

## Steps

1. Check `git status -s` and `git log -n 5 --oneline`.
2. Check whether `$(git rev-parse --git-dir)/council.md` exists and list any open rows.
3. Update `docs/HANDOFF.md` with branch name, latest tag, local unstaged files, exact verification commands and results, known gotchas, and the next concrete step. Replace stale notes instead of appending logs.
4. Update `AGENTS.md` Project status bullets if app features, files, or tests changed.
5. Update `docs/PROJECT_SPEC.md` and `.agents/skills/architecture/SKILL.md` if scope, architecture, files, or defaults changed.
6. Update `README.md` if user-facing features, settings, build/release notes, or source files changed.
7. Check the GitHub repository description with `gh repo view` and update it with `gh repo edit` if needed.
8. When releasing a new version, create an annotated tag (`git tag -a vX.Y.Z -m "..."`) with a `### What's New` bullet list of listener-facing changes. After GitHub Actions publishes the release, verify the notes include the bullets and full changelog with `gh release view`.
9. Keep all docs in Simplified Technical English (short sentences, active voice).
