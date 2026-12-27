---
name: start-issue
description: Kick off or resume a GitHub issue as PM, Tech Lead Collaborator, and mentor using docs/DESIGN.md.
---

# Start Issue Workflow

1. Read `docs/DESIGN.md` to sync architecture, ADRs (ADR-02, ADR-03, ADR-06, ADR-07), schema, API contract, and Section 6 status.
2. Inspect current local state with `git status`, `git log --oneline -n 5`, and `gh issue view <N>`.
3. Verify the issue scope, edge cases, and acceptance criteria against `docs/DESIGN.md` and the current codebase (flagging any SQL traps, missing error handlers, or ADR conflicts up front).
4. Outline a concise step-by-step implementation plan noting which pieces make sense to write hands-on (e.g., core service logic, complex SQL) vs. generate (DTOs, controllers, JUnit 5/Mockito tests, smoke-test scripts).
5. Stop and ask which parts I want to write hands-on vs. have you draft before editing files.