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

**Full beta deploy: ~4m38s → ~1m44s** (measured, run 34714444755). What's left is all
real work — the artificial silos are gone:

| Phase | Time | Silo or real work? |
|---|---|---|
| setup + checkout + detect + JDK | ~6s | real |
| build mod jars (gooddog + set) | ~18s | real (warm daemon) |
| packwiz regen | ~30s | real (rebuilds the pack index) |
| git stage/push + **local** integrity verify | ~3s | was a Pages round-trip — killed |
| player countdown | ~3s | was **60s** — the biggest silo |
| save-safe world stop | ~22s | real (world save on shutdown) |
| server boot + stability | ~23s | real (was 30s stability → 8s) |

The client-pack publish is **load-bearing for prod safety**: `client-server-handoff.sh`
refuses to deploy unless the pack stage is verified first (`publish-client-pack-gate.sh`).
We kept that guarantee — beta just verifies the stage **locally** instead of waiting on
GitHub Pages. Git/pack were never the bottleneck (the pack repo is ~18M, 315 files; git is
~3s). The bottlenecks were: a self-inflicted Gradle cache, two Pages round-trips, and a 60s
countdown.

## Shipped (beta)

- Dropped `--no-daemon`; removed the `actions/cache` step (net-negative on a self-hosted
  runner with a persistent shared `~/.gradle` — it added ~4.5 min tarring the cache in/out).
- Three-way change detection: full deploy / **datapack-only → silent-reload** / no-op → skip.
- **Beta-only, intentional canary relaxations** (prod keeps the strict versions):
  - **Publish gate verifies the stage locally**, not via GitHub Pages (killed the largest wait).
  - Final publish verify is non-blocking on Pages propagation (best-effort 15s, non-fatal).
  - Player countdown 60s → **3s**; restart-loop stability window 30s → **8s**.

## TODO — extend to prod when we get there (parity)

Keep prod's safety gates (backup gate, promote-PR, public-stage verify, SSH custody). Apply
only the pure-efficiency parity items:

- [ ] `deploy-prod.yml`: drop `--no-daemon` in all 4 gradlew spots (lines ~75, 91, 140, 156);
      keep `nice -n 10` on the smoke job. Do **not** add an `actions/cache` step.
- [ ] Mirror the three-way change detection onto prod (a datapack-only promote → prod
      silent-reload = zero-downtime; `silent-reload.sh prod` already exists). Fail-safe to full.
- [ ] **Do NOT copy the beta canary relaxations to prod** (deliberate divergence, not drift):
      prod keeps the public Pages gate + non-skipped publish verify, the full 60s player
      countdown, and the 30s stability window. Prod players must sync before reconnecting and
      deserve a real warning; beta is the fast/loose canary.

## What's left (diminishing returns)

The silos are gone; ~1m44s is real work. The only softish target is the ~30s packwiz
regen, which runs every deploy — it could be skipped when no client-relevant input
changed, but that's narrow (our custom mods are client-facing) and complex. Not worth it
yet. `git`/pack churn was a red herring (repo is tiny; git is ~3s).

**True near-real-time is not the pipeline** — it's `silent-reload.sh beta` (~10s, data) and
`scripts/hot-reload/server.sh <mod>` (instant, Java method bodies). The pipeline exists to
publish to the *shared* server; ~1m44s is about its floor with build + world-save + boot
intact.
