# Delivery operations

A reference for checking a release and finding the next useful action.
Read [How we ship](delivery.md) first if the components are unfamiliar.

**Source baseline:** GitHub `main` at `40decedf`, September 16, 2026. Live values
below are discovered with commands, not assumed from a status document. The
[investigation plan](delivery-investigation-plan.md) preserves dated observations
and the proofs still missing.

**Jump to:** [Deployed state](#1-what-is-deployed) ·
[Queued jobs](#2-why-is-a-workflow-queued-or-blocked) ·
[Client join](#3-the-deploy-is-green-but-a-player-cannot-join) ·
[Failed handoff](#4-a-full-handoff-failed) ·
[Dashboard](#5-the-dashboard-disagrees-with-github) ·
[Feedback/Discord](#6-feedback-or-discord-is-not-working) ·
[Backups/tools](#7-backups-and-manual-tools)

## Before using the commands

For component-managed releases, start with
[Selective deployments](operations/selective-deployments.md). Read
`.newhaven-components.json` alongside the legacy full-deploy marker: unchanged
components intentionally retain older applied SHAs. Production restart-required
plans are held unless the owner approves the exact candidate SHA; world snapshots
default to `none`. Legacy mutating tools refuse component-managed runtimes.

- GitHub commands need `gh` authenticated for `mzalea/new-haven`. Use the team's
  access setup; never copy credentials into docs, issues, or command output.
- Local container and service commands run **on Arcturus**. Repository script
  examples run from the source repo root unless stated otherwise.
- Production inspection uses the existing `mzalea-mc` SSH alias. If access fails,
  resolve it with the operator rather than changing SSH trust or network exposure.
- Commands in sections 1–3 and 5 inspect state. Sections 4, 6, and 7 explain
  recovery decisions; the tool table explicitly identifies mutating tools.
- Inspect your branch/worktree before editing. The canonical checkout also holds
  beta runtime inputs. Use a separate working checkout for development as agreed
  with the maintainer; avoid resetting the shared runtime tree.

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
promoted SHA. Promoting an older candidate while beta has advanced can fail that
check even if the candidate previously worked.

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

- **“No run found for desired branch”:** the provider fetches the latest 40 runs
  across the repo. An older successful prod run can fall out of that window. Query
  `deploy-prod.yml` directly before diagnosing a failed deployment.
- **Desired SHA ahead of marker:** inspect active runs and beta mode. A docs-only
  no-op or silent reload can leave the full-deploy marker unchanged.
- **Healthy container but failed/missing marker:** do not infer a completed
  handoff. Marker persistence is part of the deployment contract.
- **A stopped stage:** this is an operator block at script checkpoints, not a
  stopped Minecraft container.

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
The restore command extracts to a separate directory; an operator must inspect
and plan any live replacement. No restore drill was established by this
investigation. See [the recovery proof plan](delivery-investigation-plan.md#3-prove-backup-coverage-and-recovery).

### Choose the tool by its effect

These are **mutating tools**, not first-day copy/paste exercises. Read the script
at the intended revision and coordinate use on a shared environment.

| Tool | Effect and boundary |
|---|---|
| `scripts/deploy/silent-reload.sh beta` | Changes configured live datapacks and reloads; no jar/config update or new full-deploy marker |
| `scripts/deploy/silent-reload.sh prod` | Same class of live mutation; intended to run on the VPS with the correct source tree |
| `scripts/reset-beta.sh` | Resets selected player/world state after backup; preserves feedback data; does not publish a new release |
| `scripts/clone-prod-player-to-beta.sh` | Copies a player and nearby overworld regions into beta; normal execution also sends save commands to prod |
| `scripts/hot-reload/` | Local development JVM/class-reload loop; does not deliver code to the shared Docker servers |
| `scripts/promote-when-empty.sh` | Waits on prod player counts, then pushes a pinned revision to the production branch |
| Publish Client Pack workflow | Republishes the client for a verified healthy deployed server |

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
| Dashboard controls | [`server.ts`](../apps/pipeline-dashboard/src/server.ts), [`GitHub provider`](../apps/pipeline-dashboard/src/providers/github.ts) |
| Onboarding and feedback | [`server/discord-bot/`](../server/discord-bot/) |

Current prod holds are expressed in **three places**: prod Compose omits the Field
Guide recipe, the workflow excludes new quest definitions from sync, and the prod
activation script disables the quest-chapter mirror. The parity checker permits
the intended Field Guide difference. Removing a hold requires reviewing all of
these and existing runtime state; a source omission does not remove previously
copied content by itself.

On the documented `main` revision, `docs/deploy-performance.md` and
`docs/hot-reload.md` provide additional context. Performance measurements are dated;
older “promote PR” or “same artifact” prose is not stronger evidence than the
implemented controls. Likewise, `docs/STATUS.md` is a dated work note, not a live
deployment query. Update this reference when changing operational contracts.
