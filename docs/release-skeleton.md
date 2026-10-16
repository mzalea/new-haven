# Build once, test on beta, promote

The replacement has one build runner, one automatic path and one manual action:

```text
Task branch → PR checks → main → tested release bundle → beta + client-join
                                          │
                                          └── explicit production promotion
```

`mise run setup`, `mise run check`, and `mise run mod:check <mod>` are the local
entry points. `mise run server:up` starts an independent LAN test world.

## What ships

A main build runs the repository checks, builds all active custom mods and runs
required GameTests. It produces one `release.tar.gz` containing tracked source,
runtime assets, and the built jars. `release.json` records source commit, tree,
workflow run, version and SHA256 of every included file. Deployment rejects
changed, missing, duplicate or unsafe archive entries before extraction.

Beta downloads that artifact; it never rebuilds jars. The existing save-safe
handoff publishes a staged client, stops beta, promotes the client, applies the
runtime and waits for health. Then the isolated headless client proves it can
apply the public pack and join. Only success produces a `beta-proof` artifact,
which binds the source/run, release archive hash and exact public pack hash.

Production is a manual Actions workflow, **Promote tested release**. Choose a
successful main **Build and Beta** run ID and enter `deploy-production`.
The workflow must run from main and rejects
PR runs, failed runs, foreign repositories and other workflows. It downloads
that run's release and beta proof, checks the beta marker/health/public pack,
and repeats the client-join test using the same jars. There is no promotion
branch, separate publication workflow, dashboard service or per-role runner.

Before downtime, production checks private configuration and recovery coverage,
and verifies an existing stopped-world recovery archive. It does not take a new
world backup during deployment. Under the channel lock, it publishes the client
stage, captures rollback runtime inputs, stops save-safely, and then syncs only
repository-owned paths. World data, secrets and bot SQLite state are preserved.
Runtime writers use replacement files, never rsync `--inplace`.

A failure after stopping leaves the channel stopped/quarantined for explicit
recovery. Reruns preserve the previous rollback capture. No automatic world
rollback, reset, release-branch update or production deployment occurs during
setup.

## Recovery

The release and beta proof artifacts are retained for 30 days. Preserve a copy
of important known-good releases before expiry. To roll back code, first deploy
the retained release to beta with `scripts/release/deliver.py beta`, verify its
public client and join, and promote its successful original run. The beta
runtime and public pack must match the selected candidate before production
accepts it. This reuses the previous jars and never rebuilds them.

For an interrupted production handoff, inspect the durable failure marker and
logs before rerunning. `.newhaven-rollback` contains the previous runtime, not
the world. Use `scripts/release/snapshot-runtime.sh verify|restore` on the VPS
only in a controlled stopped window, with the corresponding client pack. See
`docs/operations/backup-recovery.md` for world recovery, which is a separate
owner-directed operation.

## Host installation

One account: `newhaven`, home `/var/lib/new-haven`.
One runner: `/var/lib/new-haven/runners/main`, label `nh-runner`.
One unit: `new-haven-runner.service` (defined in systemd/new-haven-runner.service).
Beta sets `NH_SERVER_UID`/`NH_SERVER_GID` to the service account so its world and
deployment markers stay writable; production defaults remain UID/GID 1000.
Permanent beta: `/srv/new-haven/beta`; published pack checkout:
`/srv/new-haven/pack`. No automation uses Michael's working checkout.

Prerequisites: Docker + Compose, mise and the pinned project runtimes, native
npm compilation tools, rsync, GitHub CLI, packwiz, Xvfb, Mesa llvmpipe and the
service-owned New-Haven-Beta Prism cache. Set the service account Git author
identity, install its mise runtimes, and register a fresh runner. Inspect queued
jobs before enabling it; leave old runner registrations until the replacement
passes a feature PR and beta publication/client-join.

Client publication uses a dedicated write deploy key scoped only to
`mzalea/new-haven-pack`, installed as `/var/lib/new-haven/.ssh/pack` with mode
0600 and pinned GitHub host keys in the service account's known_hosts. No user
login token or new cross-repository Actions secret is needed. The scripts also
support `GH_TOKEN` when an operator explicitly supplies a scoped token. Existing production secrets are
`PROD_HOST`, `PROD_USER`, `PROD_DEPLOY_SSH_KEY`, `PROD_KNOWN_HOSTS`; `PROD_ROOT`
remains a repository variable. SSH uses strict host-key checking. The workflow
creates mode-0600 temporary SSH files and removes them on completion.

An operator may add a protected GitHub environment for additional review if
desired and supported by the repository plan. The default needs no environment
configuration: manual confirmation and all artifact, beta, join and recovery
gates are required. `NH_CLIENT_JOIN_SMOKE=off` is not an escape hatch in this
replacement.

## Omarchy and Herdr

Use Omarchy's existing **Super+Ctrl+Enter** shortcut for its default persistent
Herdr session. From a shell inside Herdr:

```sh
cd /home/michael/Work/new-haven
mise run workspace
```

The task creates one New Haven workspace with Agent and Shell / logs panes and
remembers its ID. It refuses to control Herdr from outside a managed pane.
Start your coding agent in Agent; run checks or `mise run server:logs` in the
shell pane. Repeating the task reuses its existing workspace. All builds remain
usable in an ordinary terminal.
