# Delivery operations

[Selective delivery](release-skeleton.md) defines classification and transaction
gates. This checklist applies to the artifact pipeline on main. The retired
release-branch and dashboard procedures remain only as historical evidence.

## What is deployed

Inspect the target's `.newhaven-runtime.json` at its checkout root: beta is
`/srv/new-haven/beta`, production is `/opt/new-haven` on the production host.
Compare its recorded source/run, `last_reload_source` when present, observed
managed files/image, client publication and compatibility proof. A data reload
advances data identity without pretending all runtime components were replaced.
The data-directory `.newhaven-deploy.json` is supporting handoff evidence, not a
substitute for the runtime receipt or fresh observation.

For a read-only candidate preview from a clean task checkout:

```sh
mise run release:plan --target beta
mise run release:plan --target prod --receipt /path/to/copied-prod-runtime.json
```

The default receipt paths are `/srv/new-haven/{beta,prod}/.newhaven-runtime.json`
on the machine running the planner; use `--receipt` for a separately obtained
production receipt. The planner does not fetch production state. Missing receipts
block the preview. `--base COMMIT` is historical replay, not deployment authority.
A copied receipt describes recorded state; actual delivery observes managed files
again and classifies the complete diff against that target.

Use Actions logs and `journalctl -u new-haven-runner.service` for automation,
`docker logs new-haven-beta` on the beta host, and production container logs via
the existing operator access. Compare actual container health and the public
client's source/version/hash with the receipt. The publication verifier is
[`scripts/verify-client-pack.py`](../scripts/verify-client-pack.py); supply an
expected source and version rather than trusting whichever pack is currently
served. Keep credentials and rendered Compose environments out of reports.

## Normal release

1. Develop on a task branch using `mise run check` and affected
   `mise run mod:check <mod>` checks, then review the PR.
2. After merge, wait for the entire shipping **Build and Beta** run to succeed.
   It packages immutable inputs and records beta/public-client compatibility
   proof. Docs-only runs produce no release and cannot supply promotion artifacts.
3. Review the production plan, exact release/beta-proof identities and recovery
   readiness. Unhealthy beta, drift, quarantine, invalid evidence or unavailable
   artifacts block delivery.
4. Only after an explicit production decision, dispatch **Promote tested release**
   from main with the successful shipping `run_id` and `confirm=deploy-production`.
   Review the input choices below before dispatching.
5. Inspect the completed run, runtime receipt, public client and health evidence.
   Record the source, version, tested run, promotion run and verification limits.

| Input | Default | Meaning |
| --- | --- | --- |
| `require_empty` | `false` | `true` requires positively confirmed zero players before publication/pre-stop and again after saving. Unknown/new players abort; empty-only tests do not kick players. |
| `rollback` | `false` | Explicitly permits older/divergent code or an inspected missing production baseline. It never rolls back world data. |

For an explicitly authorized empty-only promotion, the CLI equivalent is:

```sh
gh workflow run promote.yml --ref main -f run_id=RUN_ID -f confirm=deploy-production -f require_empty=true -f rollback=false
```

This dispatch mutates production; it is not a local validation step. Without
empty-only mode, online players receive the production warning before a restart.
The same promotion workflow selects client-only publication or bot-only service
update when the complete pending diff qualifies. Those actions keep Minecraft
running. Do not advance `release/prod` or publish a different client separately.

## Incident recovery

Preserve the failing run, receipt, proof, archive identity, marker files and
retained backups before choosing recovery. Do not clear a blocker merely to retry.

| Failure | Inspect and recovery boundary |
| --- | --- |
| Reload failure | Inspect `.newhaven-reload-blocked`, live and restart-mirror backups, error cursor and compensating reload. Failed compensation requires intervention; there is no automatic restart fallback. |
| Paused delivery | Inspect `.newhaven-auto-paused` and the operator reason before resuming. |
| Stopped handoff | Inspect `server/{beta/,}data/.newhaven-handoff-failure.json` and retained pre-stop runtime inputs. The handoff stays quarantined for explicit recovery. |
| Candidate installed, beta proof failed | The previous receipt deliberately remains. Retry is permitted only if all managed files and live datapacks match the incoming verified artifact; health, quarantine, publication and join checks still apply. |
| Receipt write failed or observed state differs | Treat as drift. Reconcile actual managed bytes and retained transaction evidence; do not edit the receipt to invent success. |
| Older code needed | Redeploy the retained known-good artifact to beta and establish its proof before explicit production rollback acknowledgment. `.newhaven-rollback` contains runtime inputs, not the world. |
| World recovery needed | Use the separate [backup recovery guide](operations/backup-recovery.md), with operator-approved recovery inputs and private configuration. Code rollback cannot restore player/world state. |

Release and beta-proof artifacts expire after 30 days. Current/previous successful
production bundles and receipts are retained under `/srv/new-haven/releases/prod`
on the runner host. Promotion checks existing recovery coverage; it does not
create a fresh world snapshot during downtime. See [decision reasons](delivery-decisions.md).

## Feedback intake evidence

A healthy bot and fresh status files do not prove GitHub issue intake works.
The [September inspection](history/operations-followup-2026-09-18.md#runtime-and-feedback-configuration)
recorded an unusable-token blocker; it is not a current credential check.
Use the [bot documentation](../server/discord-bot/README.md) and current startup
logs to inspect readiness without exposing secrets. Credential provisioning,
service changes and genuine submission-to-status acceptance are separate operator
work. This guide does not claim acceptance for proposed player-command changes.
