---
name: pre-pr-review
description: Critically review git diff main...HEAD against issue acceptance criteria, ADRs, and tests before opening a PR.
---

# Pre-PR Review Workflow

1. Run `git diff --stat main...HEAD` and inspect the full `git diff main...HEAD` alongside `gh issue view <N>` and `docs/DESIGN.md`.
2. Critically review the changes against:
   - Issue acceptance criteria and edge cases
   - ADR-06 strict one-way layering and ADR-07 cross-day history compliance
   - RFC 7807 ProblemDetail error handling and Bean Validation
   - SQL correctness, index alignment, and transaction boundaries
   - Unit test quality and edge-case coverage
3. Separate **Blocking Issues** from **Optional Polish** (note any polish worth deferring to the Parking Lot).
4. If ready for PR, provide a concise PR title, summary bullets, and a copy-pasteable `gh pr create` command (do not run `git push` or `gh pr create` without explicit approval).