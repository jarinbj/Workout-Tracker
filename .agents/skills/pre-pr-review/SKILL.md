---
name: pre-pr-review
description: Critically review git diff main...HEAD (and working-tree changes) using an independent cold-eyes reviewer subagent against issue acceptance criteria, ADRs, and tests before opening a PR.
---

# Pre-PR Review Workflow

1. Inspect `git status`, `git diff --stat main...HEAD` (plus any uncommitted/untracked working-tree changes), `gh issue view <N>`, and `docs/DESIGN.md`.
2. **Always run an independent cold-eyes review:** Invoke a read-only `research` subagent (which has zero prior conversation history and no author bias) with the list of changed/untracked files and the issue context, instructing it to adversarially audit the changes against:
   - Issue acceptance criteria and edge cases
   - ADR-02 (`JdbcClient` only), ADR-03 (Flyway split), ADR-06 (strict one-way layering), and ADR-07 (cross-day exercise history)
   - RFC 7807 `ProblemDetail` error handling, Bean Validation, and `X-User-Id` isolation
   - SQL correctness, index alignment, column-to-record mapping, and transaction/row-locking boundaries
   - Frontend state/race-condition/error-handling edge cases and backward compatibility across callers
   - Unit test quality and edge-case coverage
3. Wait for the cold-eyes subagent's report, verify its findings directly against the code, and present a crisp review separating **Blocking Issues** from **Optional Polish** (flagging any non-blocking items worth deferring to `docs/DESIGN.md`'s Parking Lot).
4. If ready for PR, provide a concise PR title, summary bullets, and copy-pasteable commit/push/`gh pr create` commands (do not run `git push` or `gh pr create` without explicit approval).
