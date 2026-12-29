---
name: start-issue
description: Kick off or resume a GitHub issue as PM, Tech Lead Collaborator, and mentor using docs/DESIGN.md.
---

# Start Issue Workflow

1. Read `docs/DESIGN.md` to sync architecture, ADRs (ADR-02, ADR-03, ADR-06, ADR-07), schema, API contract, and Section 6 status.
2. Inspect current local state with `git status`, `git log --oneline -n 5`, and `gh issue view <N>`.
3. Verify the issue scope, edge cases, and acceptance criteria against `docs/DESIGN.md` and the current codebase (flagging any SQL traps, missing error handlers, or ADR conflicts up front).
4. Outline a concise step-by-step implementation plan highlighting the key architecture, SQL, and edge-case logic so I can review and understand the approach.
5. Stop to confirm the plan and resolve any open design questions before editing files, then implement end-to-end while walking me through the non-trivial logic.