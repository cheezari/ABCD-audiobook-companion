---
name: handoff
description: Updating session handover state so the next AI agent or session can continue immediately without rediscovering context. Use before finishing a milestone, ending a session, or switching agents.
---

# Session handoff

ABCD keeps handover state in three lightweight places so every agent (Claude Code, Antigravity, Codex, etc.) shares one source of truth:

1. `docs/HANDOFF.md` — live branch state, uncommitted files, last verified checks, active blockers, and the next concrete step.
2. `AGENTS.md` (Project status bullets) — short summary of what exists today. Update in the same commit as code.
3. `docs/PROJECT_SPEC.md` — update only when product scope, architecture, or defaults change.
4. `$(git rev-parse --git-dir)/council.md` — active branch review ledger (never committed, managed by `council`).

## Steps

1. Check `git status -s` and `git log -n 5 --oneline`.
2. Check whether `$(git rev-parse --git-dir)/council.md` exists and list any open rows.
3. Update `docs/HANDOFF.md` with:
   - branch name and any uncommitted files,
   - exact verification commands run and their results (plus anything blocked and why),
   - known gotchas discovered during the session,
   - the single clearest next step for the next agent.
4. Update `AGENTS.md` Project Status bullets if app features or files changed.
5. Update `docs/PROJECT_SPEC.md` if scope, architecture, or defaults changed.
6. Keep `docs/HANDOFF.md` concise—replace stale notes instead of appending logs.
