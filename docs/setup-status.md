# Setup status — October 16, 2026

Dated installation and proof record. Later production evidence is in
[Delivery status](STATUS.md); current procedures are in
[Delivery operations](delivery-operations.md). Holds and blockers below describe
the recorded observation, not a fresh operator-state check.

Tracking: [#389](https://github.com/mzalea/new-haven/issues/389).
Implementation: [merged PR #390](https://github.com/mzalea/new-haven/pull/390).

## Current design

One runner, two workflows, one immutable release artifact:
PR checks → selective main build → beta proof → optional declarative-data reload;
other production changes use explicit promotion. Automatic reload is disabled.
See [release-skeleton.md](release-skeleton.md). The replacement is merged to main. The previous release branch remains
unchanged; production promotion is a separate explicit action. The dashboard source is retained for optional manual use, with no
replacement dashboard service.

## Verified locally

- Working checkout `/home/michael/Work/new-haven`, task branch `work/local-setup`.
- Installed mise pins: Temurin `21.0.12+101.0.LTS`, Node `22.23.3`, Python
  `3.12.15`; npm lockfiles and pinned PyYAML in `.dev/venv`.
- Replacement check suite: 454 Python tests (one existing skip), 61 dashboard
  tests, 106 Discord bot tests, typechecks and application builds, manifest,
  datapack, Trees, Compose mirror/isolation and generated-modlist checks.
- The old suite also passed alongside the new safety tests before cutover;
  retired workflow-layout assertions were replaced with behavioral release,
  authorization, stopped-window and private-state tests.
- Both new workflows pass actionlint 1.7.12; all new shell entrypoints parse.
- All six Gradle mods and the 69 manifest-required GameTests passed during local
  setup. The replacement main-build entrypoint is also exercised before handoff.
- Trees retains its tracked prebuilt jar. Development Compose has independent
  data, the manifest jars, 8 GB heap, online authentication, game 25567/map 8102,
  and localhost-only RCON 25577. Startup rejects missing jars/unavailable Docker,
  occupied ports, shell-password override and a redirected world directory.
- Clean-worktree setup/checks passed before cutover; final replacement checks
  are repeated from the independent `/home/michael/Work/new-haven-verify` tree.
- No active Paperclip integration was found. Archived history is not imported.

## Recovery and credentials

Read-only SSH to `mc.mzalea.com` authenticated with the archived key and pinned
known_hosts. Remote hostname: `new-haven`; login: `mz`; observed live checkout
HEAD: `65b1525e33cb9d4b5758f6a6cdf67da3ccbec58e`. Temporary mode-0600 credential
files were removed after each check. This initial inspection changed no production service; the later authorized
promotion is recorded below.

Selected newest existing recovery archive:
`/opt/new-haven/backups/new-haven-prod-manual-20261010-195504-9a2427de.tar`.
Its manifest timestamp is `2026-10-10T19:55:05.516632+00:00`. The repository's
validator verified schema 2, stopped-world consistency, safe/unique paths,
required roots, artifact hashes and SQLite hash. No new snapshot was taken.
World-only transfer completed: 15,458 entries, 6.3 GiB staged at
`.dev/recovery/beta-world-final/world`. No credentials, bot state or delivery
markers were copied. The incomplete transfer attempts were removed.

The migration `new-haven-data.tar.zst` also matched its recorded SHA256
`59e2afde8c37311fe54853d051ef0afff8853594259aee063bb2694417810fad`.
It was not selected over the newer verified production recovery archive.

A credential-free Prism cache and Java runtime are installed under the service home,
with New-Haven-Beta components/pack files and service-account Java paths.
No Prism accounts, maps, screenshots or player saves were copied.

The pack-only SSH write deploy key (ID `166676200`, title
`new-haven-service-pack-publication`) is registered on `mzalea/new-haven-pack`
with explicit owner approval. Its private file is service-owned mode 0600 at
`/var/lib/new-haven/.ssh/pack`; pinned hosts are in the adjacent `known_hosts`.
SSH publication from `/srv/new-haven/pack` succeeded. It grants no source-repo access.
Production continues to use the existing Actions SSH secret names. The new flow
has no join-gate disable switch and never deploys by advancing release/prod.

`release/prod` was observed at `9ec25a19439cd8636431ccade5fab20346cc5e14` and has
not been advanced by this work.

## Selective pipeline verification

Historical replay covers bookshelves and bucket recipes (reload), dye pack
registration, worldgen and slab Java (manual), plus the pending-Java/recipe guard.
Filesystem fault tests cover runtime drift, exact resource attribution, new and
generic reload errors, mirror failure compensation and operator-pack preservation.
Countdown tests verify empty-server skipping and a full 60-second warning for
players or an unknown count. Proof tests invalidate changed compatibility inputs;
build tests invalidate Good Dog dependants and corrupt/missing test evidence.
See [historical simulation](pipeline-replay.md).

Read-only production inspection confirmed a healthy container and its image digest:
`sha256:985e79a251d1506aa919908cc06ace5e6d88e235e3bafa53728accc06a7dc8c8`.
Both Compose definitions pin this already-running image. No image was pulled or
production service changed. Fresh all-mod builds and all 69 GameTests passed. Prepared-client generation
passed with 123 pinned Modrinth entries and 11 raw jars; both publication dry runs
consume identical prepared files. The seed clone remains clean. The local packwiz
Linux artifact came from official run `38494029406`, source
`170b22d785959dda5876b54b7f16e1b807a57fb6`, and its downloaded archive matched
GitHub's SHA256 `c88e82070783d46dd38bb37be2157998a0fcc60f0c7db681bd194186c98268ad`.
The immutable local-verification bundle for code revision `4230bba` verified all
4,730 inputs and prepared-client compatibility after extraction. Archive SHA256:
`bdbac33d07200b2affb7ed0d4476d67b11b32a81865defefb86fdba7fd163fa5`.
Using that bundle as a local verification baseline, all six tested jars reused in
1.724 seconds and the prepared client reused in 1.404 seconds, with no Gradle
build or client regeneration. This does not exercise GitHub baseline retrieval
or live delivery; the bundle's `local-4230bba` run ID cannot authorize production.

The completed beta and production artifact handoffs are recorded below. Human
LAN join/persistence and automatic reload canary timing remain unverified.
Do not enable `NH_AUTO_RELOAD` yet.

## Host installation and remaining proof

The dedicated `newhaven` account, Docker access and service directories are now
installed. Michael's Docker permissions were not changed. The GitHub runner
`arcturus-new-haven` (ID 24, label `nh-runner`) is online under
`new-haven-runner.service`. Its official v2.338.0 archive matched SHA256
`af4b794c1bc41d73d40535e3fe092a39f9679cd8d965954c2aca25a05ca41d32`.
The first live feature-PR run `38856411956` passed. The three obsolete offline registrations (IDs 2, 22 and 23) were retired only
after the replacement passed beta and production validation; obsolete queued CI runs `38848024196` and `38847860866`
were cancelled before enabling the replacement.

Service-owned mise tools, packwiz, GitHub CLI, the credential-free Prism cache,
Xvfb and software rendering are installed. Docker access and llvmpipe rendering
passed as `newhaven`. Only public Gradle dependency caches/wrapper distributions
were seeded; personal Gradle config, credentials and daemon state were not copied.
The stock runner's `bin/runsvc.sh` must also be installed as `runsvc.sh` in the
runner root, with `.service` naming `new-haven-runner.service` for its lifecycle.

The isolated beta checkout and selected world are installed at `/srv/new-haven/beta`
with a newly generated private RCON password and service-account UID/GID. The
separate pack checkout is `/srv/new-haven/pack`. `NH_BETA_ROOT`, its legacy secret
counterpart and `PACK_REPO` now consistently reference those paths. Production
root remains `/opt/new-haven`; automatic production reload remains disabled.

Production was healthy and reported zero players at the connection preflight.
The owner authorized a test production/client promotion only if empty. Promotion
therefore has a `require_empty` input: it checks RCON before publication, before
pre-stop work and after saves, refuses unknown/occupied counts, and never kicks
players in that mode. The new reviewed prepare script executes from the remote
temporary release so this guard also protects the first deployment from legacy
production scripts. Client activation in the stopped window verifies that the container is actually
stopped rather than trying RCON against a stopped process. Five fault tests cover
occupied/unknown counts, SSH failure, players joining during saves, and false
stopped-state claims. A fresh player-count check is still required at deployment.

The initial main beta handoff failed because Docker created the fresh `mods`
mount parent as root. Repair run `38925983075` verified beta was stopped, renamed
the original cache to `.newhaven-bootstrap-mods-20261016-114133`, and copied it
into a service-owned writable directory. World data was not touched. A subsequent full-log inspection found the same
Docker ownership issue in `config`, followed by secondary Modrinth HTTP 429s from
the restart loop. Repair run `38929942034` preserved eight foreign-owned entries
under `.newhaven-bootstrap-config-20261016-121119` and created a service-owned
copy, again without touching the world or private environment files. PRs
[#391](https://github.com/mzalea/new-haven/pull/391) and
[#392](https://github.com/mzalea/new-haven/pull/392) passed live CI and merged:
beta and development startup now prepare nested mount targets before Docker,
while preserving existing read-only targets. The final local suite passed 454 tests
(one skipped). Failed beta runs now include filtered container diagnostics.

Beta now boots and answers Minecraft status, and the matching public beta client
verifies. Run `38927674323` attempt 2 exposed a timing gap between the responsive
console and Docker's first health probe; merged PR
[#393](https://github.com/mzalea/new-haven/pull/393) adds a bounded wait for
`starting` to become `healthy` while rejecting unhealthy/unknown states.

Run `38931151619` verified a save-safe beta restart, public client identity, and
the isolated client join: SmokeBot applied pack hash
`e61ad93ffd5994f03a420886e21cdb0317d6d460e42b7bdb13d7cd5372afc4b3`
and stayed connected for ten seconds. The smoke process tore down successfully.
The final exact-runtime receipt rejected a retired Xaero function retained in the
recovered world by Docker's non-deleting datapack copy. PR
[#394](https://github.com/mzalea/new-haven/pull/394) reconciles configured authored
datapack directories during the stopped window and retains replaced/removed files
under `.newhaven-managed-pack-backups`; operator packs and world data are preserved.
The same correction applies to production handoffs. PR
[#395](https://github.com/mzalea/new-haven/pull/395) tests both real Compose files
and excludes documentation comments from mount discovery.

## Completed live delivery test

- Successful main build/beta proof:
  [38933843872](https://github.com/mzalea/new-haven/actions/runs/38933843872),
  source `9cb54bb2083db92a0c004f872d91192563c33648`.
- Exact release archive SHA256:
  `f2d496facc3af0d10319afdab65c14e18a4f805c4a849f26142fa987cef2edd6`.
- Beta restarted with the recovered world, reconciled managed datapacks, verified
  public client identity, and passed an isolated join with a ten-second dwell.
  The final exact-runtime receipt and beta-proof artifact both succeeded.
- Authorized empty-only production test:
  [38934751907](https://github.com/mzalea/new-haven/actions/runs/38934751907),
  completed 2026-10-16 at 16:51:56 UTC. It promoted those exact server/client bytes
  without rebuilding, verified existing recovery coverage, captured managed
  runtime inputs only, saved/flushed/stopped safely, and restored autosave after
  health verification. Zero players were required before publication and stopping;
  no players were kicked. The missing initial runtime receipt was explicitly
  acknowledged using the documented baseline/rollback checkbox; world data was
  never rolled back.
- Production Minecraft is healthy with zero restarts and reported zero players
  after delivery. The Discord bot is running. Private environment files and bot
  state are preserved by the handoff allowlist/exclusions.
- Independent public production client verification passed for
  `0.4.0-midsummer.23`, source `9cb54bb`, pack hash
  `e61ad93ffd5994f03a420886e21cdb0317d6d460e42b7bdb13d7cd5372afc4b3`;
  this equals the beta-tested hash. Production receipt names the same source.
- `release/prod` remains `9ec25a19439cd8636431ccade5fab20346cc5e14`.
  `NH_AUTO_RELOAD` is unset and the production enable marker is absent.
- Measured one-shot promotion: 3m57s including startup, safe saves, publication
  and final verification. This is not a warm data reload measurement. The final
  beta handoff took 46.23s and its isolated join took 78.72s.
- Current/previous successful production bundles and receipts live in
  `/srv/new-haven/releases/prod`. Temporary diagnostic workflow branch was removed.

PR [#396](https://github.com/mzalea/new-haven/pull/396) keeps docs-only successful
main runs from hiding the latest shipping baseline. Recent trusted main runs are
searched for an unexpired release; archive and input evidence are still verified
before reuse. Absence or download failure falls back to a fresh build.

Michael was added to the Docker group with explicit owner approval. Docker
29.7.2 access and all `mise run doctor` checks passed in a refreshed group shell.
Existing desktop/Herdr processes retain their old groups: log out and back in,
or run `newgrp docker` in a shell before local `server:*` tasks.

Remaining interactive proof: open the workspace inside Herdr, create the separate
Prism development instance, join the LAN development server with an authenticated
account, and confirm placed-block persistence across restart. The isolated
headless client proof does not substitute for that human LAN check. Automatic
production data reload remains disabled until its separate canary and opt-in.

## Omarchy's default Herdr

The standard **Super+Ctrl+Enter** binding already launches Herdr. No terminal
keybinding or Herdr config replacement is needed. From inside Herdr run:

```sh
cd /home/michael/Work/new-haven && mise run workspace
```

This creates Agent and Shell / logs panes, starts Codex, and remembers/reuses the workspace.
The current agent is outside Herdr; the installed Herdr skill forbids controlling
its focused session from outside. That guard is honored by the setup task.
