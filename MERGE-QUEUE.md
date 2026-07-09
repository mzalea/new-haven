# Merge Queue

The local delivery path. Origin is a bare repo at `~/git/new-haven.git` —
no hosted forge dependency; when Forgejo hosts this repo, only the remote
URL changes, not this ritual.

**Rule: a lane branch reaches `main` only through `scripts/lane-land.sh`.**
The script re-runs the branch's verify command in a fresh worktree (green is
never self-reported), merges `--no-ff` (one revertable merge commit per lane),
re-verifies merged main, and pushes origin. Undo a landing with
`git revert -m 1 <merge-commit>`.

## How a lane queues

At close-out the lane (or the First Mate) appends an entry here — on its own
branch is fine; the entry lands with the merge:

```
### <branch>  — queued YYYY-MM-DD
- Delivers: <one line — which milestone this advances>
- Verify: `<command lane-land.sh should run>`
- Evidence: <lane's own test results, for comparison>
- Needs captain: <open items, or "none">
- Status: queued | landed <merge-sha> | blocked: <why>
```

Entries with open **blocking** needs-captain items wait; feel-passes and
tuning notes don't block a landing. When the queue below is non-empty, landing
it outranks dispatching new spike lanes.

## Queue

*(empty — nothing waiting)*

## Landed

*(most recent first; keep the last ~20, older history lives in git)*
