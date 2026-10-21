# Selective delivery

One runner (`nh-runner`) executes one main job: selected checks, verified build
reuse, immutable packaging, beta, then an optional production data reload. A
second workflow provides explicit production promotion. Production automation is
**off by default**. Setup never deploys production or advances `release/prod`.

```text
branch → PR checks → main checks/build evidence → durable release → beta proof
                                                         │             │
                                    manual promotion ────┘             │
                           opted-in declarative data reload ←──────────┘
```

## Planning and runtime identity

`mise run release:plan --target beta|prod` is a read-only preview. It reads that
target's `.newhaven-runtime.json`; without one it reports a blocker. `--receipt`
can inspect a copied production receipt. `--base COMMIT` is historical replay,
never deployment authorization. Preview lists the complete pending diff, checks,
action and reasons. Actual delivery observes managed files again; a receipt alone
cannot authorize mutation. Source commits, installed files, client publication,
mod test evidence and compatibility proof have separate identities.

| Complete pending change | Beta | Production |
| --- | --- | --- |
| Documentation/nonshipping | Checks only | No delivery |
| Existing configured recipes, loot, item/block tags, predicates, reward-free advancements | Reload | Optional automatic reload |
| Client only | Publish beta candidate and prove join | Manual client publication; Minecraft stays running |
| Bot only | Application checks; Minecraft stays running | Manual bot service update; preserves `.env` and SQLite |
| Mods, config, worldgen, new pack, control files, unknown/mixed inputs | Build/test and beta handoff | Manual save-safe handoff |

A description-only `pack.mcmeta` edit can accompany eligible data. Functions,
advancement rewards, mod-defined data and new pack registrations require review.
A recipe merged after unpromoted Java **cannot** automatically promote the Java:
production classification uses production's full observed baseline.

## Build and client reuse

The reusable baseline is the most recent successful trusted main workflow with
an unexpired release artifact among the latest 100 successes. Docs-only runs are
skipped; no available artifact falls back to a fresh build.
Its immutable archive is verified before extraction. Each mod records input,
jar, build and GameTest evidence. Inputs include tracked build/test files,
wrapper, exact mise tools, manifest entry, shared build scripts/workflows and
vendored dependencies. Good Dog invalidates Core. Missing, corrupt or mismatched
evidence rebuilds and tests; Trees remains tracked and structurally verified.
Gradle uses its persistent daemon and local cache; no Gradle cache upload.

Cheap repository checks run regularly. npm install/typecheck/tests/build run only
for affected apps or shared tooling. Docs-only commits produce no release.
A main shipping commit generates the client only when actual client inputs change,
then includes its prepared tree in the hash-locked release. Both publications use
those prepared indexed game files. Existing pin/dependency and launcher quoting
checks remain in place. Application checks and builds remain available locally
with `mise run check` and `mise run mod:check NAME`.

A fresh isolated client join is required when the exact compatibility key changes:
server mods/config, client payload, loader, container image or smoke verifier.
Otherwise beta carries forward its successful trusted main proof. Production
checks the candidate archive, beta's observed runtime, public client identity and
matching proof before delivery; it does not rerun an unchanged join. The image is
pinned to the digest observed healthy on production on 2026-10-16:
`itzg/minecraft-server@sha256:985e79a251d1506aa919908cc06ace5e6d88e235e3bafa53728accc06a7dc8c8`.

## Reload transaction and enabling automation

The target lock covers pause checks, live baseline observation, complete-diff
classification, health checks, file writes and reload verification. A
`.newhaven-auto-paused` file stops delivery. A prior failed transaction leaves
`.newhaven-reload-blocked`; inspect compensation and retained backups before
removing it. There is no automatic restart fallback.

Both live datapacks and affected restart-time mirror packs are backed up before
writing. Only configured managed packs are synced; operator packs are preserved.
Reload completion must appear after a nanosecond log cursor, and the console must
remain live. New errors, generic reload failures and changed-resource errors fail
closed. A receipt's `known_reload_errors` may contain reviewed normalized messages
for unchanged resources; matching uses full namespaced IDs, never leaf names.
Failure restores both copies and verifies a compensating reload. Unverified
compensation retains backups and requires intervention. Receipts advance after
success; a receipt-write failure leaves drift that blocks subsequent delivery.

First validate a beta canary, its restart persistence, public client and isolated
join. Then validate a nonproduction copy of the production transaction. Only
after that, an operator can set repository variable `NH_AUTO_RELOAD=enabled` and
create `/opt/new-haven/.newhaven-auto-enabled` on production. Both are required;
neither is enabled by this implementation. Removing either disables automation.
Warm data reloads target under 90 seconds excluding queue; **live timing remains
unmeasured**. Main jobs are never cancelled during mutation; superseded PR checks
are cancelled and queued main runs coalesce through workflow concurrency.

`mise run dev:reload` operates only on the isolated `new-haven-dev` LAN server.
It cannot target shared beta or production. Worldgen still needs a restart.

## Manual promotion and recovery

Use **Promote tested release** from main, enter a successful shipping main run ID
and `deploy-production`. For a test only while empty, select `require_empty`:
RCON must positively report zero players before publication and pre-stop work.
It is checked again after saving; unknown counts or new players abort while
autosave/live preservation remains armed. Empty-only tests never kick players.
Selecting older/divergent code also requires the explicit
rollback checkbox. A missing production baseline also requires this explicit
acknowledgment after inspection, rather than guessing release order. That never
rolls back the world. Release and beta proof
artifacts are retained 30 days. The runner retains current/previous successful
production bundles and receipts under `/srv/new-haven/releases/prod`.

Manual restarts preserve verified recovery coverage, pre-stop runtime capture,
Chunky pause, queued save/drain/flush, stopped-window swaps and health checks.
Production gives online players a 60-second warning; a confirmed empty server
skips the countdown. Unavailable player counts retain the warning. Unchanged
clients and bots skip publication and rebuilding. Bot-only updates preserve
private configuration/state and touch only that Compose service.

After beta installs a candidate, it verifies managed files and live datapacks against
that candidate, while retaining the previous receipt until compatibility proof
succeeds. A retry after an interrupted proof may proceed only when every managed
file and live datapack already matches the incoming verified artifact exactly;
missing, extra or changed files remain blockers. This does not waive health,
quarantine, publication or client-join checks, and production still requires a
completed beta receipt.

A failed stopped-window handoff remains quarantined for explicit recovery.
`.newhaven-rollback` contains runtime inputs, not the world. See
[backup recovery](operations/backup-recovery.md) for separate world recovery.
No new production snapshot is taken to bootstrap beta.

## Host and desktop

Service account `newhaven`, home `/var/lib/new-haven`; runner directory
`/var/lib/new-haven/runners/main`; unit `new-haven-runner.service`. Beta lives at
`/srv/new-haven/beta`, pack publication at `/srv/new-haven/pack`. Automation never
uses Michael's checkout. Install service-owned mise, Java, Docker/Compose,
packwiz, Xvfb, software rendering and the credential-free New-Haven-Beta Prism
cache. Use a pack-only write deploy key and pinned host keys. Existing production
SSH secrets retain their names. Inspect pending jobs before enabling the runner;
retain obsolete registrations until replacement PR/beta validation succeeds.

Omarchy's stock **Super+Ctrl+Enter** opens Herdr. From inside its shell:
`cd /home/michael/Work/new-haven && mise run workspace`. The task creates/reuses
Agent and Shell / logs panes and starts Codex. Builds and tests work without it.
See [setup status](setup-status.md) for host authorization and live-proof blockers.
