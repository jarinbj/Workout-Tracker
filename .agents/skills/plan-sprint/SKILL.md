---
name: plan-sprint
description: Plan the next 3 to 4 right-sized GitHub issues and update docs/DESIGN.md Ready Queue.
---

# Sprint Planning Workflow

1. Read `docs/DESIGN.md` and run `git log --oneline -n 5` plus `gh issue list --limit 10`.
2. Plan the next 3 to 4 right-sized tickets (1 to 3 days of focused backend or DevOps work each), promoting relevant Parking Lot items where appropriate.
3. Update Section 6 (Up Next / Ready Queue) in `docs/DESIGN.md`, labeling uncreated tickets as "Queued (Not Yet in GitHub)" instead of guessing issue numbers.
4. Include for each ticket: Goal, Scope, Edge Cases, Acceptance Criteria, and a Unit Test / Verification Checklist.
5. Output copy-pasteable `gh issue create` commands (with matching labels like `--label "backend,milestone-1"` or `--label "devops,milestone-2"`) for every ticket not yet in GitHub, and wait for approval before running them.