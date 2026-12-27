---
name: close-issue
description: Update docs/DESIGN.md after merging an issue PR so the Git-native Shared Brain stays current.
---

# Close Issue Workflow

1. Check `git log --oneline -n 5` and the merged PR/commit files for Issue #<N>.
2. Update `docs/DESIGN.md`:
   - Mark Issue #<N> Completed in Section 6 (Issue Log) with today's date and key files/decisions shipped.
   - Update Section 6 Current Snapshot (active milestone, last completed issue, next active issue, live endpoints, Flyway state).
   - Update any changed rows in Section 3 (API Contract), Section 4 (ADRs), or Section 5 (Roadmap).
   - Log any deferred follow-ups from this issue in Section 6's Parking Lot.
3. Identify which issue is up next. If it is not yet in GitHub, keep it labeled "Queued (Not Yet in GitHub)" in `docs/DESIGN.md` and output its spec and `gh issue create` command (with matching labels like `--label "backend,milestone-1"`).
4. Remind me to run `git checkout main && git pull` and—if this closes a milestone—sync `docs/DESIGN.md` back to the Google Drive backup doc.