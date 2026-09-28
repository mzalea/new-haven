# Delivery operations

A reference for checking a release and finding the next useful action.
Read [How we ship](delivery.md) first if the components are unfamiliar.

**Source baseline:** GitHub `main` at `7a5216f9`, reviewed September 18, 2026. Live values
below are discovered with commands, not assumed from a status document. The
[investigation plan](delivery-investigation-plan.md) preserves dated observations
and the proofs still missing.

**Jump to:** [Release checklist](#normal-release-checklist) ·
[Deployed state](#1-what-is-deployed) ·
[Queued jobs](#2-why-is-a-workflow-queued-or-blocked) ·
[Client join](#3-the-deploy-is-green-but-a-player-cannot-join) ·
[Failed handoff](#4-a-full-handoff-failed) ·
[Dashboard](#5-the-dashboard-disagrees-with-github) ·
[Feedback/Discord](#6-feedback-or-discord-is-not-working) ·
[Backups/tools](#7-backups-and-manual-tools)

## Before using the commands

- GitHub commands need `gh` authenticated for `mzalea/new-haven`. Use the team's
  access setup; never copy credentials into docs, issues, or command output.
- Local container and service commands run **on Arcturus**. Repository script
  examples run from the source repo root unless stated otherwise.
- Production inspection uses the existing `mzalea-mc` SSH alias. If access fails,
  resolve it with the operator rather than changing SSH trust or network exposure.
- Commands in sections 1–3 and 5 inspect state. Sections 4, 6, and 7 explain
  recovery decisions; the tool table explicitly identifies mutating tools.
- The release checklist includes explicit mutation boundaries. Run its steps
  individually and inspect each result; it is not a single script to paste.
- Inspect your branch/worktree before editing. The canonical checkout also holds
  beta runtime inputs. Use a separate working checkout for development as agreed
  with the maintainer; avoid resetting the shared runtime tree.

## Normal release checklist

The release owner is Michael unless another operator has been explicitly assigned.
The assistant/operator gathers evidence and prepares the PR; the owner approves
scope and the production merge. A green check is not that approval.

| Step | Action and evidence | Stop when |
|---|---|---|
| 1. Pin | Choose an exact main SHA and record the current `release/prod` SHA. Review the **net diff**, including later reverts and excluded features. | Scope is ambiguous, the worktree is dirty, or the candidate changes underneath the review. |
| 2. Check main | Find the successful main CI run for that SHA. Wait for it before opening/refreshing promotion CI. | CI is pending, failed, or canceled; another revision's green run is insufficient. |
| 3. Check beta | Require healthy runtime, no quarantine, and deployed provenance matching the candidate tree. Verify its public client version/hash using section 1. | The marker/publication is stale, dirty, missing, or mismatched. |
| 4. Prove join | Use the [client-join smoke](client-join-smoke.md) with verified candidate jars and the exact public pack hash. Record join, dwell, and cleanup; gather relevant player acceptance separately. | The desktop game is active, pack bytes changed, the client fails, or required acceptance remains unresolved. |
| 5. Preflight prod | Inspect runtime, required preserved configuration/state, disk space, blocks, and backup/join settings. Review known limits with the owner. | Production is unhealthy/quarantined, required state is missing, or a safety gate is bypassed without an explicit release decision. |
| 6. Prepare PR | Create a branch pinned to the candidate and a PR into `release/prod`. Include scope, evidence URLs/hashes, exclusions, and limitations. Verify the proposed merge tree matches tested beta. | Neither verified CI reuse nor the full required suite passes, or merge content differs from tested beta. |
| 7. Owner merge | Confirm the release window and zero players. Keep desktop Minecraft closed through the workflow's join stage. The owner reviews and merges, preferably with **Create a merge commit**. | The owner has not approved, players are online, or evidence has become stale. |
| 8. Observe | Follow Deploy Prod through join, backup, publication, restart, and health verification. | Any stage fails: use section 4; do not blindly rerun a stopped handoff. |
| 9. Close out | Verify live server/public client markers against the **actual production merge SHA**, runtime health, bot state, and absence of quarantine. Record the backup and deployment receipt; ask players to relaunch. | Workflow success is the only evidence, or server/client/runtime observations disagree. |

**Merge is the production-changing boundary.** The workflow takes the fresh
backup at deployment time; a preflight inventory is not a new backup. An empty
player count is also a momentary observation, not a reservation against new joins.

For the player-count check, on Arcturus (read-only console query):

```sh
ssh -o BatchMode=yes -o ConnectTimeout=6 -o StrictHostKeyChecking=yes mzalea-mc \
  'docker exec new-haven rcon-cli list'
```

Keep player names from that output private. The
[September 17 deployment receipt](history/production-deployment-2026-09-17.md)
is an example of the evidence to retain.

### If beta only reloaded or skipped

Silent reload and docs-only no-op runs do not advance the full-deploy marker.
The production gate requires complete-tree equality with a healthy full beta
deployment. If the selected release candidate needs that proof, an approved
**manual full beta deployment** is required before promotion:

```sh
CANDIDATE_REF='<reviewed branch or tag pointing to the chosen candidate>'
gh workflow run deploy-beta.yml --repo mzalea/new-haven --ref "$CANDIDATE_REF"
```

This publishes a beta client and restarts beta. Confirm the resulting run's SHA
matches the pinned candidate, then repeat the beta checks. Documentation-only
commits do not need their own production promotion.

**Same source can reuse CI; changed pack bytes need new join evidence.** The
generator resolves some client-only dependencies dynamically. We encountered
exactly this with a 3D Skin Layers update during the September 17 release.

## 1. What is deployed?

### Default coordinates

| Component | Location |
|---|---|
| Beta data | Arcturus: `/home/michael/projects/new-haven/server/beta/data` |
| Beta Minecraft | `127.0.0.1:25566` when playing on Arcturus; use the established access route from another machine |
| Prod data | VPS: `/opt/new-haven/server/data` |
| Prod Minecraft | Configured player address: `mc.mzalea.com:25565` |
| Public pack checkout | Arcturus: `/home/michael/projects/new-haven-pack` |
| Dashboard | Arcturus: `http://127.0.0.1:8765` |

`NH_BETA_ROOT`, `PROD_ROOT`, and `PACK_REPO` repository variables supply deployment
paths. Check those if the installation has moved; do not substitute a runner's
temporary checkout for the permanent beta home.

### Read desired revisions from GitHub

Run anywhere with repository access:

```sh
gh api repos/mzalea/new-haven/branches/main --jq '.commit.sha'
gh api repos/mzalea/new-haven/branches/release/prod --jq '.commit.sha'
gh run list --repo mzalea/new-haven --workflow deploy-beta.yml --limit 5
gh run list --repo mzalea/new-haven --workflow deploy-prod.yml --limit 5
```

`main` is the beta target; `release/prod` is the production target. A branch
advancing does not prove its deployment succeeded. Filter runs by workflow so
high beta activity cannot hide an older production deployment.

### Read runtime and full-deploy evidence

On Arcturus:

```sh
docker inspect --format '{{.State.Status}} {{if .State.Health}}{{.State.Health.Status}}{{end}}' new-haven-beta
python3 -m json.tool server/beta/data/.newhaven-deploy.json
test ! -e server/beta/data/.newhaven-handoff-failure.json
```

The last command exits zero if there is no quarantine marker, nonzero if one
exists. If it exists, inspect it with `python3 -m json.tool` and use section 4.

For production, from Arcturus:

```sh
ssh -o BatchMode=yes -o ConnectTimeout=6 -o StrictHostKeyChecking=yes mzalea-mc \
  "docker inspect --format '{{.State.Status}} {{if .State.Health}}{{.State.Health.Status}}{{end}}' new-haven"
ssh -o BatchMode=yes -o ConnectTimeout=6 -o StrictHostKeyChecking=yes mzalea-mc \
  'python3 -m json.tool /opt/new-haven/server/data/.newhaven-deploy.json'
ssh -o BatchMode=yes -o ConnectTimeout=6 -o StrictHostKeyChecking=yes mzalea-mc \
  'test ! -e /opt/new-haven/server/data/.newhaven-handoff-failure.json'
```

Look for `source.sha`, source kind/dirty status, version, health-verification time,
and workflow URL. A marker records a completed full deployment; it is not a
continuous integrity check. Silent reloads can change datapacks after that marker.

### Read the public client evidence

```sh
curl --fail --silent --show-error https://pack.mzalea.com/beta/status.json
curl --fail --silent --show-error https://pack.mzalea.com/status.json
```

For an exact check, fill in the full SHA and version you intend to verify:

```sh
EXPECTED_SHA='<full 40-character source SHA>'
EXPECTED_VERSION='<pack version for that revision>'
python3 -B scripts/verify-client-pack.py \
  --base-url https://pack.mzalea.com/beta \
  --channel beta \
  --source-sha "$EXPECTED_SHA" \
  --version "$EXPECTED_VERSION" \
  --timeout 60
```

For prod, change the base URL to `https://pack.mzalea.com` and channel to `prod`.
The check compares channel, source SHA, version, and `pack.toml` SHA-256 against
the publication marker. It does not audit all referenced jars or test a join.

**Interpretation:** matching desired/server/client SHAs plus healthy runtime are
good full-deploy evidence. If they differ, first establish whether a run is active,
failed, a no-op, or a silent reload. Do not overwrite markers to make them agree.

## 2. Why is a workflow queued or blocked?

```sh
gh api repos/mzalea/new-haven/actions/runners \
  --jq '.runners[] | {name,status,busy,labels:[.labels[].name]}'
```

| Work | Required runner label | User service on Arcturus |
|---|---|---|
| CI | `nh-build` | `gh-runner-newhaven-build.service` |
| Beta deploy / prod client-join smoke | `nh-beta` | `gh-runner-newhaven-beta.service` |
| Prod deployment | `nh-prod` | `gh-runner-newhaven-prod.service` |

One eligible runner exists per role at the investigation baseline. A job can wait
behind another job, an offline runner, or its workflow concurrency group. A mod
matrix does not create additional runner capacity.

Inspect service state without printing service environment or credentials:

```sh
systemctl --user is-active gh-runner-newhaven-build.service
systemctl --user is-active gh-runner-newhaven-beta.service
systemctl --user is-active gh-runner-newhaven-prod.service
```

CI cancels superseded runs on the same ref. Deploy workflows use
`cancel-in-progress: false` to avoid interrupting active handoffs. That does not
promise every pending revision will deploy; GitHub concurrency can replace a
pending run with a newer one.

Promotion CI can legitimately show skipped mod/Compose/datapack/dashboard jobs.
Read the block-check job's reuse summary: it must link a successful main run for
the identical deployed beta tree and verified client publication. Only that proof
allows `ci complete` to pass without repeating the suite. Missing evidence runs
the full promotion suite. Wait for main CI and beta to finish before opening or
refreshing the promotion PR; otherwise it cannot reuse their results yet.

The persistent build runner already retains `~/.gradle`. CI no longer uploads and
downloads it per mod job. See [measured CI behavior](deploy-performance.md).

Operator blocks live in `~/.local/state/new-haven/pipeline-blocks.json`:

```sh
python3 -B scripts/check-pipeline-block.py deploy-beta
python3 -B scripts/check-pipeline-block.py deploy-prod
```

The five controls are `ci`, `deploy-beta`, `deploy-prod`, `publish-beta-client`,
and `publish-prod-client`. A block causes failure at a check, not a suspended job
that automatically resumes. A missing state file means unblocked; unreadable or
malformed state fails. Ask the release owner about an intentional block before
clearing it or rerunning a job.

For one run, replace the ID before executing:

```sh
RUN_ID='<numeric GitHub run ID>'
gh run view "$RUN_ID" --repo mzalea/new-haven
```

Start with step status. Logs can contain player or operational information;
inspect only what you need and do not paste raw logs into public channels.

## 3. The deploy is green, but a player cannot join

Check in this order:

1. **Channel:** is Prism using beta or prod? Beta uses `/beta/pack.toml`;
   production uses `/pack.toml`.
2. **Deployment mode:** did beta actually deploy, reload data, or skip?
3. **Publication:** run the exact client verification from section 1. Beta can
   return before Pages catches up; prod is intended to wait for public verification.
4. **Client update:** confirm the player relaunched and the packwiz pre-launch
   step completed, rather than reconnecting with an old running client.
5. **Failure class:** distinguish authentication/whitelist, connection failure,
   and mod/registry mismatch from the actual client/server messages.

Do not start by deleting the player's instance or map data. Preserve the evidence
and identify the mismatch first.

The public pack repo is `mzalea/new-haven-pack`. Check its hosting jobs separately:

```sh
gh run list --repo mzalea/new-haven-pack --limit 5
```

Check whether the production join gate is enabled:

```sh
gh variable get NH_CLIENT_JOIN_SMOKE --repo mzalea/new-haven
```

`off` skips the job. Other values do not activate that escape hatch. A failed
variable lookup is missing evidence, not proof of a value. The gate's script
creates an isolated server and client clone; it consumes shared resources and
refuses to compete with an interactive Minecraft client. Coordinate a test run.
When enabled, the workflow first requires the public beta client to match the
healthy beta deployment marker. That marker's source tree must equal the complete
production candidate tree; different merge SHAs are allowed, different content is
not. Promoting an older candidate after beta advances can therefore fail the gate.
Prism's GUI is not part of the smoke path; the credential-free cached-runtime
launch is documented in [Client-join smoke](client-join-smoke.md).

### Client publication internals

[`client-server-handoff.sh`](../scripts/client-server-handoff.sh) takes a
per-channel filesystem lock. Publication also locks the shared public pack
checkout so beta and prod cannot edit it simultaneously. A dirty pack checkout
blocks publication intentionally: inspect its changes instead of resetting it.

The public pack checkout supplies existing configuration; the source repo supplies
generation logic, selected settings, dependency pins, and custom jars. Recovery
can therefore rebuild different bytes at the same source SHA when floating
dependencies change. Preserve exact artifact evidence for reproducibility work.

## 4. A full handoff failed

**First determine the phase.** Use the run's failed step and the channel's
`.newhaven-handoff-failure.json` beside `.newhaven-deploy.json`.

| Evidence | Meaning | Next action |
|---|---|---|
| Build/staged-publication failure before prepare | Minecraft handoff has not begun | Repair the build/publication problem; inspect runtime before retrying |
| Countdown/save failure before quarantine boundary | Script aims to preserve live Minecraft and restore saves | Confirm container state and autosave; investigate the console error |
| Failure marker says client activation pending | Server was stopped; activation is incomplete | Keep it stopped while the operator repairs/reruns the target handoff |
| Runtime-swap/startup/marker failure | Target activation did not complete | Read marker action and failed step; verify quarantine actually stopped the server |

Production may already have synchronized files or adopted a bot before Minecraft
prepare begins. “Old Minecraft stayed running” does not imply every production
component was untouched.

Do not manually remove quarantine evidence and start the old server. Players may
already have the new client, and world changes may not support a code downgrade.
The implemented recovery strategy is repair-forward under an operator's control;
there is no proven universal one-command rollback.

### Client-only recovery

The **Publish Client Pack** workflow is manual recovery, not ordinary release
publication. It reads a healthy, non-quarantined server marker, checks out that
revision, builds client jars, and rechecks the server before activation.
It is not a way to select an arbitrary undeployed revision.

### Limits of the health checks

The shared restart library tests console responsiveness and observes restart
stability. Beta uses pipe writes, which are weaker evidence than a command result
or a client join. Inspect Docker health as well. Re-enabling autosave is
best-effort in the library; a logged `save-on` warning needs operator follow-up.
`docker compose stop -t` also has a timeout after which Docker can force-stop a
container; the “graceful” label is not proof every shutdown completed cleanly.

## 5. The dashboard disagrees with GitHub

Open `http://127.0.0.1:8765` on Arcturus. It runs as
`new-haven-dashboard.service` and aggregates GitHub, Docker, SSH, and public pack
observations.

```sh
curl --fail --silent --show-error http://127.0.0.1:8765/api/healthz
```

This endpoint proves the collector is fresh, not that a release is safe or healthy.

Known diagnostic cases:

- **“27 behind” after a squash promotion:** this can be commit ancestry with no
  file differences. Compare the exact commit trees below. A local dashboard fix
  now clears this display for identical trees, but that UI change is not yet in
  the shipped source baseline. Neither display is a substitute for runtime health.
- **“No run found for desired branch”:** the provider fetches the latest 40 runs
  across the repo. An older successful prod run can fall out of that window. Query
  `deploy-prod.yml` directly before diagnosing a failed deployment.
- **Desired SHA ahead of marker:** inspect active runs. Every classified mode now
  advances the marker — `full` through the handoff, `datapack` through the reload,
  `client` and `noop` in place — and every mode publishes the client pack at the
  same revision, so a lagging marker or pack means a run is active, failed, or never
  fired. The exception is a hand-run `silent-reload.sh`, which has no revision to
  record and says so.
- **Healthy container but failed/missing marker:** do not infer a completed
  handoff. Marker persistence is part of the deployment contract.
- **A stopped stage:** this is an operator block at script checkpoints, not a
  stopped Minecraft container.

Read-only source comparison (fill in the exact SHAs from section 1):

```sh
MAIN_SHA='<full main SHA>'
PROD_SHA='<full release/prod SHA>'
gh api "repos/mzalea/new-haven/git/commits/$MAIN_SHA" --jq '.tree.sha'
gh api "repos/mzalea/new-haven/git/commits/$PROD_SHA" --jq '.tree.sha'
```

Equal tree hashes mean equal repository files, not equal Git ancestry. If history
has diverged, the dashboard's fast-forward control may refuse the operation even
when a reviewed promotion PR is possible. Do not force-push or redeploy merely to
make an ancestry counter read zero.

Dashboard writes include PR approval/merge, rerun/dispatch, stage blocking, and
promotion. A main-PR merge checks fresh CI/mergeability state. The separate prod
promotion handler checks confirmation, block, player count, and fast-forward
ancestry; it does not enforce all candidate-readiness evidence.

The dashboard runs built JavaScript. Deploying Minecraft or merging dashboard
source does not automatically rebuild/restart that service. Its own
[README](../apps/pipeline-dashboard/README.md) covers the build and startup path.

## 6. Feedback or Discord is not working

Treat onboarding and feedback as separate flows:

| Flow | Dependencies |
|---|---|
| Link account / grant Settler | Discord permissions, Mojang resolution, bot SQLite, console FIFO, whitelist confirmation |
| Submit feedback to GitHub | Mod event outbox, consumer, persisted cursor, repo-scoped issue access |
| Read feedback status | Consumer-maintained projection file, UUID ownership, mod reader |
| Receive a lifecycle update | Explicit operator update, queued notification, fresh online-player snapshot |

Start with container/service presence. A running container alone does not prove
Discord login, intake, or projection publication succeeded. The bot can continue
after individual startup-step failures.

On Arcturus, `docker ps --format '{{.Names}}\t{{.Status}}'` shows whether a beta
consumer exists. Production's bot is `new-haven-discord-bot` on the VPS. Do not
print container environment or read `.env` files while diagnosing.

If `/feedback` says queued but no issue appears, investigate the consumer and
cursor. If `/feedback status` says unavailable, check projection publication and
whether that environment actually has the lifecycle version deployed.

### Feedback intake disabled

If the current bot startup log reports `feedback: intake blocked (no GITHUB_TOKEN
set)`, the issue-creation handler is disabled even if the bot and status projection
are healthy. This was observed in the [September 18 follow-up](history/operations-followup-2026-09-18.md).

The configuration owner must provision a fine-grained token for **only
`mzalea/new-haven`, Issues read/write**, as `GITHUB_TOKEN` in the existing private
`/opt/new-haven/server/discord-bot/.env` configuration. Do not paste the credential
into a terminal transcript, issue, or this document. The assistant does not read
or edit that file.

After provisioning, from `/opt/new-haven/server` on the VPS, the operator can run:

```sh
docker compose up -d --no-build --no-deps discord-bot
```

This recreates the sidecar when its environment changes; it does not restart
Minecraft. It can start processing retained reports, so preserve the outbox,
cursor, and SQLite state. Confirm the disabled-intake message is gone, then have
a real player submit a clearly identified verification note with `/feedback`.
Check the resulting GitHub issue and `/feedback status`; follow the validated
lifecycle interface for any further update/offline-delivery test.

The optional [`compose.feedback.yml`](../server/beta/compose.feedback.yml) worker
uses its own beta state and no Discord login. Enabling it requires operator-owned
configuration; it is not started by the base beta deploy.

Read [`FEEDBACK.md`](../server/discord-bot/FEEDBACK.md) before updating statuses or
recovering intake. In particular:

- Never reset the cursor/database to “unstick” a report. An ambiguous GitHub POST
  may have created the issue already; reconciliation avoids blindly posting twice.
- Issue closure, labels, and worker completion do not authorize “available live.”
  The lifecycle update interface requires explicit evidence for beta/live states.
- Keep projections, identity mappings, and raw event data private.
- Do not run a second onboarding bot against the production guild with a separate
  link database. [Incident #156](https://github.com/mzalea/new-haven/issues/156)
  explains the resulting role-removal race.

## 7. Backups and manual tools

### What the backup gate actually guarantees

Check non-secret settings:

```sh
gh variable get NH_BACKUP_MODE --repo mzalea/new-haven
gh variable get NH_PREDEPLOY_BACKUP --repo mzalea/new-haven
```

The current production workflow refuses the `NH_PREDEPLOY_BACKUP=off` setting,
despite older comments describing it as a toggle.

[`backup-prod.sh`](../scripts/deploy/backup-prod.sh) supports local tar or restic.
The local backend retains two deployment-class archives by default, prunes after
a new confirmed archive, and excludes regenerable Distant Horizons cache files.
It attempts a world flush, but continues after a flush failure and allows live
file changes during archiving. It briefly stops only the bot for its SQLite copy.

The archive check proves a nonempty, listable tar file. It does not prove a
consistent world, full host coverage, off-site protection, or a successful restore.
The [September 18 header inspection](history/operations-followup-2026-09-18.md)
found 11 zero-byte mod-jar placeholders and confirmed that operational data-root
files such as whitelist/ops/bans and the feedback outbox are outside its selection.
An isolated restore must provision the correct actual jars/Compose/configuration
and account for those files; extracting this tar alone is not a full service restore.
The restore command extracts to a separate directory; an operator must inspect
and plan any live replacement. No restore drill was established by this
investigation. See [the recovery proof plan](delivery-investigation-plan.md#3-prove-backup-coverage-and-recovery).

[`operations/backup-recovery.md`](operations/backup-recovery.md) details the versioned
recovery archive: what it includes, the private configuration it deliberately excludes,
and the read-only `plan` and isolated `restore` drills.

### Choose the tool by its effect

These are **mutating tools**, not first-day copy/paste exercises. Read the script
at the intended revision and coordinate use on a shared environment.

| Tool | Effect and boundary |
|---|---|
| `scripts/deploy/silent-reload.sh <channel>` | Changes configured live datapacks and reloads; no jar or config update. Also republishes the channel's `pack/datapacks` mirror (itzg re-copies it into the world on every start, so a reload that skipped this would be reverted by the next restart) and advances the deploy marker. Normally you do not invoke it — `deploy-beta.yml` and `deploy-prod.yml` run it for you on a datapack-only change. Run by hand it has no revision to record, so it warns and leaves the old marker, and the change reads as `pack/datapacks` drift until the next deploy |
| `scripts/deploy/snapshot-runtime.sh` | Runs on the VPS. `snapshot` hardlinks the runtime inputs a prod deploy overwrites (custom jars, `server/config-overrides`, `pack/datapacks`, `server/compose.yml`) into `$NH_PROD_ROOT/.newhaven-rollback`; `restore` puts them back; `verify` is read-only. Never reads or writes the world. `deploy-prod.yml` snapshots automatically before its first write — nothing to run by hand. A restore reverts the server's inputs only: it does not touch the published client pack, so run it only as part of a deliberate rollback |
| `scripts/reset-beta.sh` | Resets selected player/world state after backup; preserves feedback data; does not publish a new release |
| `scripts/clone-prod-player-to-beta.sh` | Copies a player and nearby overworld regions into beta; normal execution also sends save commands to prod |
| `scripts/hot-reload/` | Local development JVM/class-reload loop; does not deliver code to the shared Docker servers |
| `scripts/promote-when-empty.sh` | Waits on prod player counts, then pushes a pinned revision to the production branch |
| Publish Client Pack workflow | Republishes the client for a verified healthy deployed server |
| `server/config-overrides/build_structure_curation.py` | Regenerates the tracked CristelLib/Towns&Towers enable-toggle configs and the `zz_newhaven_structures` datapack from the curated list in the script; overwrites those files in the tree, changes nothing live until a deploy |
| `server/discord-bot/src/feedback-update-cli.ts` | Commits a feedback status change into the bot's live SQLite state and queues the player notification; run by hand, see [`server/discord-bot/FEEDBACK.md`](../server/discord-bot/FEEDBACK.md) |

`reset-beta.sh` and `scripts/hot-reload/` are present on the documented `main`
baseline; older feature checkouts may lack them. The clone script's `--dry-run`
still downloads player data to temporary storage. Review effect, not just naming.

## Source map and maintenance

| Mechanism | Implementation |
|---|---|
| CI and triggers | [`.github/workflows/`](../.github/workflows/) |
| Save/stop/start/quarantine and reload | [`lib-safe-restart.sh`](../scripts/deploy/lib-safe-restart.sh) |
| Client staging / activation | [`publish-client-pack-gate.sh`](../scripts/publish-client-pack-gate.sh), [`promote-client-pack.sh`](../scripts/promote-client-pack.sh) |
| Client generation | [`gen-client-pack.sh`](../scripts/gen-client-pack.sh) |
| Marker schema/writing | [`write-status-marker.py`](../scripts/deploy/write-status-marker.py) |
| Compose parity and its exceptions | [`check-compose-mirror.py`](../scripts/ci/check-compose-mirror.py) |
| Dashboard controls | [`server.ts`](../apps/pipeline-dashboard/src/server.ts), [`GitHub provider`](../apps/pipeline-dashboard/src/github.ts) |
| Onboarding and feedback | [`server/discord-bot/`](../server/discord-bot/) |

Quests and the Field Guide are excluded from both release channels. During a
stopped handoff, `park-reference-content.py` archives their old definitions,
datapack, and dependency jars; progress and player state are not migration targets.
See [parked feature details](parked-reference-features.md). Restoring a feature is
a new reviewed change, not removal of the earlier production-only hold.

On the documented `main` revision, `docs/deploy-performance.md` and
`docs/hot-reload.md` provide additional context. Performance measurements are dated;
older “promote PR” or “same artifact” prose is not stronger evidence than the
implemented controls. [`STATUS.md`](STATUS.md) points to the latest recorded
delivery evidence and remaining work; section 1 remains the live-state query.
Update this reference when changing operational contracts.
