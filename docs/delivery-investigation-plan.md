# Delivery investigation: evidence and follow-up plan

**Recorded:** 2026-09-16. **Purpose:** preserve the delivery investigation and
give the next engineer a bounded way to close its remaining questions.

Start with [How we ship](delivery.md) for the system explanation. Use
[Delivery operations](delivery-operations.md) for diagnosis. This file is the
investigation backlog, not an instruction to deploy or change infrastructure.

## Evidence already collected

The investigation inspected:

- All four source-repository Actions workflows and their deployment, publication,
  recovery, backup, and smoke-test scripts.
- GitHub branch settings, variables, runners, run history, issues, PRs, Pages
  configuration, and repository webhook metadata.
- Arcturus runner/dashboard services, the beta container, and dashboard output.
- Production container metadata, its deployment marker, backup file inventory,
  system timers, whitelist policy, and the presence of feedback lifecycle source.
- Public beta and prod client markers and `pack.toml`, using the repository's
  publication verifier.
- Discord onboarding, event intake, feedback lifecycle, and the earlier
  duplicate-bot incident. Live Discord permissions/messages were not inspected.

No deployment, restart, publication, issue update, or credential inspection was
performed. Publication verification checked the marker and `pack.toml`; it was
not a complete server/client artifact comparison or a client join test.

### Runtime snapshot — September 16, approximately 04:09 UTC

| Observation | Evidence |
|---|---|
| Beta server/client revision | `e58058ba42271f3fb51eab09337f8e69b9ac0265`; healthy runtime and matching public publication |
| Prod server/client revision | `04fb71875ec795502eeabe622e4f5f05f6f43520`; healthy runtime and matching public publication |
| Pack version in both channels | `0.4.0-midsummer.1`; version alone did not distinguish releases |
| Production uptime | Minecraft and bot running since September 5; Minecraft had zero recorded restarts |
| Runners | Three online, idle runner services on Arcturus |
| GitHub release controls | Both branches unprotected; no GitHub Environments returned; ruleset API returned a plan-related 403 |
| Client-join smoke | Repository variable `NH_CLIENT_JOIN_SMOKE=off` |
| Backup configuration | `NH_BACKUP_MODE=local`, `NH_PREDEPLOY_BACKUP=on` |
| Backup inventory | Two approximately 24.6 GB deployment tarballs, both September 5; no New Haven timer in the system timer list |
| Feedback lifecycle | No beta consumer running; deployed prod bot source lacked the new lifecycle CLI |
| Dashboard | Fresh collector; prod workflow warning despite healthy runtime/client markers |

At that snapshot `main` was 56 commits ahead of prod, with 30 open issues and no
open PRs. These are historical observations. Query the live system before making
a release decision.

### Documentation source baseline

While writing the docs, GitHub `main` had advanced to
`40decedfc4faeb1a0dbf7df9cd3d65302f97ebca`; `release/prod` still pointed at
`04fb71875ec795502eeabe622e4f5f05f6f43520`. The newer source holds the Field Guide
recipe and new questlines off production. This source check did not refresh the
entire runtime snapshot above.

The local working tree was on an older feature branch and contained unrelated
changes. Current-source behavior was checked against Git objects/GitHub rather
than inferred from local HEAD. No branch cleanup or checkout reset is part of
this documentation work.

## Follow-up investigations

Execution record: [September 17 pre-merge readiness run](history/release-readiness-2026-09-17.md)
pins a newer candidate, verifies publication/custom artifacts, and records a HOLD
with concrete blockers. It does not supersede the historical observations above.

For each item, record the target revision, environment, evidence location, result,
and remaining uncertainty. Assign an owner before beginning operational work.
Names below describe the role needed, not an existing assignment.

### 1. Prove artifact identity

**Known:** server markers record source provenance; client markers hash
`pack.toml`. CI, beta, and prod build separately. Client-only dependencies can
resolve to newer versions during regeneration.

**Next:** the delivery maintainer inventories the actual mounted custom jars,
managed configs/datapacks, generated index, and published client artifacts for one
exact candidate. Account explicitly for server-only and client-only files.

**Complete when:** a retained manifest connects source revision, server artifacts,
and client artifacts, and explains every intended difference. A SHA label alone
does not satisfy this proof.

### 2. Establish one production promotion contract

**Known:** a push to `release/prod` triggers deployment. The dashboard advances
that ref directly after typed confirmation, an operator-block check, an empty
player count, and a fast-forward check. The waiting script uses repeated empty
polls. Neither branch had required GitHub checks at inspection.

**Next:** the release owner decides the required evidence for approval: target
SHA, CI, beta runtime/client match, join proof, player acceptance, backup, and
empty-window policy. Trace each entry point against that contract.

**Complete when:** approved policy and actual enforcement are documented per
entry point, including emergency overrides and responsibility for rechecking
players before restart. Implementation changes require their own review.

### 3. Prove backup coverage and recovery

**Known:** deployment snapshots are local tarballs of a live world, with two
retained per deployment class. Bot SQLite is copied while the bot is stopped.
Listing a tar archive does not prove application consistency or restorability.

**Next:** the server operator inventories cron, user/system timers, off-host
copies, and provider snapshots. Identify exclusions and required recovery inputs,
including identity/whitelist state, event cursors, Compose, and client artifacts.
Agree an isolated restore target and acceptable recovery-point/recovery-time goals.

**Complete when:** an approved isolated restore boots, representative world and
player state are checked, bot state is reconciled without contacting the live
guild, and the recovery duration and limitations are recorded.

### 4. Resolve the client-join gate override

**Known:** the gate exists but was disabled. It exercises a cloned Prism client
against an isolated offline server, not production authentication or world state.

**Next:** the delivery maintainer establishes why the override is set and runs
one approved smoke on an exact candidate when the shared desktop is available.

**Complete when:** exact pack hash, server revision, join/dwell result, and cleanup
are retained. The owner records whether the gate is enabled or why an exception
remains, with a condition for removing it.

### 5. Close the feedback loop

**Known:** lifecycle code is merged, but the inspected environments did not prove
end-to-end lifecycle delivery. GitHub labels/closure do not drive player status.

**Next:** the feedback maintainer checks consumer activation, separate beta/prod
state, intake credentials through the existing private configuration process,
cursor progress, projection freshness, and operator update ownership.

**Complete when:** a genuine submission is mapped to an issue, the player can
read its status, an approved update is delivered, and offline/restart behavior is
verified without resetting the ledger or fabricating player activity.

### 6. Verify Discord authority and isolation

**Known:** a second bot using production Discord identity previously removed
members' roles because it had a different database. Removing it fixed the incident;
the role-revocation handler remains in source.

**Next:** the Discord owner checks current role hierarchy, channel permissions,
invite permissions, account-link behavior, and active bot instances. Decide
whether additional code-level authority checks are needed.

**Complete when:** there is one authoritative production onboarding instance and
documented isolation for any test bot. A feedback-only beta worker does not need
a Discord login.

### 7. Measure runtime drift

**Known:** Compose parity has explicit exceptions. Production and beta do not
sync every same source tree; historical files can survive startup copy steps.
The newer production feature holds intentionally preserve existing runtime state.

**Next:** the server operator compares managed source/runtime trees read-only,
including vendored jars, prebuilt trees, worldgen, quest definitions, and removed
datapack files. Separate intended holds and player-owned state from drift.

**Complete when:** discrepancies have an explanation and an owner. Any cleanup
is a separate approved change with a recovery path.

### 8. Make delivery status actionable

**Known:** the dashboard's latest-40-runs query can omit older prod runs. Its
freshness endpoint is not release readiness. No automatic release-to-Discord
notification path was found in the inspected workflows/scripts or repo webhooks.

**Next:** the dashboard maintainer defines reliable per-workflow history and the
evidence required for a readiness message. Establish who sends the message, where
it goes, and how duplicate/stale notifications are avoided.

**Complete when:** an operator can distinguish a missing observation, failed
deployment, healthy runtime, and human-test-ready candidate without guessing.

## Documentation maintenance

- Keep explanations in [the guide](delivery.md) and procedures in
  [the operations reference](delivery-operations.md).
- Update these docs alongside changes to triggers, deployment modes, promotion,
  markers, backup semantics, or feedback ownership.
- Preserve dated findings as history; add new evidence instead of silently
  changing what an earlier investigation observed.
- Check paths, links, and examples against the target branch. Review a procedure
  before executing it; documentation review is not approval to mutate a server.
