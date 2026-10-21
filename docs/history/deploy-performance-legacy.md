> Historical measurements and procedures for the retired release-branch system.
> Do not execute these instructions. See [current performance notes](../deploy-performance.md).

# Deploy performance & the beta/prod speed model

## CI: reuse proven promotion results

A production-promotion PR should establish that it contains the tested release,
not spend another build queue testing identical source. The CI block-check job
now evaluates reuse before scheduling builds or dashboard tests.

Reuse requires all of the following:

- A same-repository pull request into `release/prod`. Ordinary PRs and pushes to
  main retain their normal CI behavior; they never reuse this proof.
- The proposed merge commit's **complete Git tree** equals the clean, healthy,
  non-quarantined deployed beta revision.
- The latest `CI` **push-to-main** run for that exact beta SHA completed
  successfully, including its `ci complete` job. Missing/partial job evidence,
  canceled/failed runs, another workflow, and PR runs do not qualify.
- The public beta client marker, version, and `pack.toml` hash match that source.
- Beta and the main CI run/attempt are rechecked before accepting the evidence.

When proven, the duplicate mod, datapack, Compose, and dashboard jobs are skipped;
`ci complete` reports verified reuse. The block-check job's summary links the
original main run and records both SHAs and the client-pack hash. API failure,
missing evidence, or a mismatch runs the **full promotion suite** instead. No
branch name such as `promote/*`, label, or typed assertion can authorize reuse.

The production workflow's client-join smoke, fresh backup, operator block checks,
and save-safe client/server handoff still execute. This is reuse of CI evidence,
not promotion of immutable build artifacts or automatic permission to deploy.

### Persistent Gradle cache, without Actions cache transfers

The `nh-build` runner keeps `~/.gradle` on disk. CI no longer restores/uploads that
whole tree using `actions/cache` for every mod job. Gradle's own dependency and
build caches remain available, and all selected builds/GameTests still run.

Measured before this change on September 17:

| Job | Build/tests | Cache transfer | Total |
|---|---:|---:|---:|
| Core, including Create integration | 60 s | 115 s | 181 s |
| Inventory | 5 s | 54 s | 65 s |

The reuse helper's read-only replay against promotion PR #244 took **2.1 seconds**,
using main CI run `35263760057`, beta `eab700f1`, and proposed merge `a71b2bd0`.
That measures the proof, not GitHub queue/checkout time. The first PR landing this
CI change still runs normal CI; only later promotions with matching successful
main evidence can use the fast path.

Implementation: [CI workflow](../../.github/workflows/ci.yml),
[reuse helper](../../scripts/ci/reuse-promotion-ci.py).

## Deployment performance

Beta is the rapid-development canary; production keeps stricter handoff gates.
They share build/deploy tooling but rebuild independently, with explicit
environment differences. Source-tree parity is not immutable-artifact promotion.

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
- [x] Mirror the three-way change detection onto prod. Done: `detect` classifies every
      promotion through `scripts/ci/classify-change.py`; `record-noop` refreshes the marker
      without touching the server; `reload-datapacks` mirrors datapacks and `/reload`s the live
      world with no restart and no kick, then advances the deploy marker so `pack/datapacks`
      does not read as drift; `publish-client` publishes a client-only change (after the join
      smoke) and records the revision with no restart. Fail-safe to full on any indeterminate
      diff.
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
