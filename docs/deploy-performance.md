# Deploy performance & the beta/prod speed model

How we keep iteration fast without weakening the path to prod. Beta is the **rapid-dev
canary**; prod is the **solid release**. The deploy *mechanism* is shared (parity — same
build, same jars, same client pack); the difference is only operational strictness.

## Near-real-time iteration (bypass the pipeline)

The pipeline is for *publishing to the shared server*, not for your own fast loop. For
iteration use:

- **Data** (loot / recipes / tags / quest JSON / wildlife rulesets) → `scripts/deploy/silent-reload.sh beta` → `/reload`, **~10s**, no restart, no kick.
- **Java method bodies** (dog/bird feel, etc.) → `scripts/hot-reload/server.sh <mod>` → **instant**, no pipeline. See `docs/hot-reload.md`.

## Where a full beta deploy's time goes (measured, run 34712095728)

| Phase | Time | Notes |
|---|---|---|
| Build mod jars | ~15s | warm Gradle daemon (dropped `--no-daemon`) |
| **Client-pack publish** | **~2–3 min** | the floor for *client-facing* changes — git-pushes the per-SHA pack stage so players' launchers sync via GitHub Pages |
| Save-safe restart | ~45s | server boots in ~15s + stability window |

Build and restart are already cheap. The client-pack publish dominates, and it's
**load-bearing for prod safety**: `client-server-handoff.sh` refuses to deploy unless the
immutable pack stage is *publicly verifiable first* (`publish-client-pack-gate.sh`). Don't
gut it for speed.

## Shipped (beta)

- Dropped `--no-daemon` + removed the `actions/cache` step (net-negative on a self-hosted
  runner with a persistent shared `~/.gradle` — it added ~4.5 min tarring the cache in/out).
- Three-way change detection: full deploy / **datapack-only → silent-reload** / no-op → skip.
- **Beta-only, intentional canary relaxations** (prod keeps the strict versions):
  - Don't block the deploy on GitHub Pages propagation (best-effort 15s, non-fatal).
  - Restart-loop stability window 30s → 8s (beta boots in ~15s).

## TODO — extend to prod when we get there (parity)

Keep prod's safety gates (backup gate, promote-PR, public-stage verify, SSH custody). Apply
only the pure-efficiency parity items:

- [ ] `deploy-prod.yml`: drop `--no-daemon` in all 4 gradlew spots (lines ~75, 91, 140, 156);
      keep `nice -n 10` on the smoke job. Do **not** add an `actions/cache` step.
- [ ] Mirror the three-way change detection onto prod (a datapack-only promote → prod
      silent-reload = zero-downtime; `silent-reload.sh prod` already exists). Fail-safe to full.
- [ ] Decide on prod's Pages-verify + stability: **keep strict** (prod players must sync
      before reconnecting) — this is a deliberate beta/prod divergence, not drift.

## Bigger lever (careful future project, both channels)

The ~2–3 min client-pack publish is per-SHA full-tree git churn. Making it incremental
(without breaking the stage-public-before-promote safety model) is the real remaining win —
profile git add/commit/push vs Pages first, then decide (async handoff prune, or move the
public-verify off the hot path). Not a quick tweak; touches player distribution.
