# Lane brief — <branch>: <one-line mission>

## Milestone this advances (mandatory)

<Which project milestone this lane moves, and what "done" looks like for the
lane. If you cannot name the milestone, the lane is busy work — do not
dispatch it. Prefer lanes that unblock other lanes or close a milestone over
new scaffolding; the merge queue must be drained (or blocked-on-captain only)
before new spike lanes launch.>

## Captain's directive

<The captain's actual words/intent for this lane, including the
breadth-vs-polish call.>

## Goal

<Concrete scope. Cite the spec/brief files by path. If resuming, name the
checkpoint commit and say "you are resuming, not starting.">

## Scope boundary (what is NOT this lane)

- <Locked decisions this lane must not re-litigate, with decision commits.>
- <Paths/files out of bounds. Always: AGENTS.md "Safety Around Active Runtime
  Paths".>

## Conventions that apply (cited — read them)

- AGENTS.md Start Here + Working Mode.
- Test gate: <the lane's test harness and how to run it>.
- Commits: imperative mood, present tense, no agent co-author trailers.

## Standing rules (every unattended lane)

- **Fix experiment before workaround.** If a "known snag" note already
  contains its fix hypothesis (e.g. "curl -4 works"), run the cheap
  experiment before building a workaround. A workaround that removes the
  pain is how a real blocker survives for days.
- **Report blockers factually.** State what you verified, not what you
  assume ("no remote configured", not "the forge was down"). If a claim
  wasn't checked, say so.
- **Escalate, then move.** Blockers/ambiguity → append to NEEDS-CAPTAIN.md,
  then take the next resourceful in-scope move rather than idling.

## Stop contract (unattended, hard cap)

- Budget: the systemd unit's `RuntimeMaxSec` is the truth — read it
  (`systemctl --user show <unit> -p RuntimeMaxSec`); do not restate a number
  here that can drift. Budget exhaustion is real — plan for it.
- **Commit frequently** (working increments) so a mid-flight SIGTERM never
  loses more than the current step.
- When scope is done **or** budget runs low: run the **close-out** skill,
  push the branch to origin, and queue it in `MERGE-QUEUE.md` with a verify
  command `scripts/lane-land.sh` can run. **Never touch `main`** — branches
  land only through lane-land.sh.
