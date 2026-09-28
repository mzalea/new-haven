# How we ship New Haven

**Start here. About a ten-minute read.** You need basic Git knowledge; Minecraft
server experience is optional. By the end, you should be able to follow a change
to players and know which evidence says it actually arrived.

New Haven is a Minecraft server plus the matching software players install.
Shipping means updating both while preserving the world people have built.
That persistent world is why deployment takes more care than replacing a website.

For commands and troubleshooting, use [Delivery operations](delivery-operations.md).
For open engineering questions, use [the investigation plan](delivery-investigation-plan.md).

> **Source baseline:** GitHub `main` at
> [`7a5216f9`](https://github.com/mzalea/new-haven/tree/7a5216f990d34310bccfb5e8ef1fbb20049ee9c2),
> reviewed September 18, 2026. The September 17 production promotion has the same
> source tree; its [deployment receipt](history/production-deployment-2026-09-17.md)
> records the verification.
> An older feature branch may contain older workflows. Runtime settings can change
> independently; the operations reference shows how to check them.

## The system in one picture

```text
                          new-haven (private source repo)
                                       |
                                  PR into main
                                       |
                        +--------------+--------------+
                        |                             |
                       CI                        Deploy Beta
                    nh-build                       nh-beta
                                                      |
                                              beta on Arcturus

                     operator approves a production candidate
                                       |
                              advance release/prod
                                       |
                                  Deploy Prod
                         client-join smoke (enabled)
                                       |
                                    nh-prod
                                       |
                               SSH to production VPS

        Full deploys also publish to new-haven-pack (public pack repo)
                                       |
                                  GitHub Pages
                        pack.mzalea.com[/beta]/pack.toml
                                       |
                           players' Prism launchers
```

**Arcturus** is the shared development machine. It hosts beta, all three GitHub
Actions runners, and the delivery dashboard. A **runner** is a process that accepts
workflow jobs. Three runners here means three workers on one machine, not three
independent machines.

The **VPS** is the remote production host. Players' persistent production world
lives there. Access uses the existing SSH alias `mzalea-mc`.

## Follow one change: fix a crafting recipe

Suppose players report that a recipe uses the wrong ingredient.

### 1. Find the source and describe the expected behavior

A **datapack** is Minecraft's data-driven content: recipes, loot tables, tags,
functions, and more. Our recipe is likely under `pack/datapacks/`.
A **mod** is executable Java code, packaged as a `.jar`. Changes needing new game
logic usually belong under `mods/` instead.

Use an issue to capture what players experience and what would count as fixed.
The issue labels describe the next kind of work:

| Label | Meaning |
|---|---|
| `stage: explore` | Gather evidence or investigate an approach |
| `stage: decide` | Make a product or scope decision |
| `stage: ready` | The useful scope is defined and ready to build |
| `stage: verify` | Implementation exists; technical or player proof is still needed |

An issue's label is a work signal, not a deployment record.

### 2. Open a PR and read the relevant CI results

**CI** means automated checks of a proposed change. It runs on PRs and pushes to
`main`. Changed paths select the mod builds, GameTests, datapack validation, and
Compose checks. Dashboard checks, Python script tests, and generated modlist
checks also run. `ci complete` aggregates the required jobs for that run.

A production-promotion PR can reuse those results instead of repeating them.
The gate must prove the proposed merge has the same complete Git tree as healthy
beta, the latest main CI for that beta revision passed, and its public client
publication matches. Otherwise it runs the full promotion suite. An operator CI
block still applies, and production's join/backup/handoff gates still run.

For a recipe-only PR, expect datapack validation rather than every Java mod being
rebuilt. **GameTests** exercise game logic in a test server; they do not prove that
a real player can launch the pack and join.

The custom-mod build/shipping inventory is
[`mods/manifest.toml`](../mods/manifest.toml). Good Dog must build before Core,
which compiles against its local jar. New Haven Trees ships a prebuilt jar
instead of a Gradle build.

### 3. Merge to main and inspect the beta path

A `main` push starts CI and Deploy Beta **independently**. Beta does not wait for
that push's CI result. Review both results.

Beta and prod choose one of four paths:

| Change | Behavior |
|---|---|
| Eligible datapack-only change | Copy changed, configured packs into the live world and run `/reload` |
| Client-only change (client configs, client-only jars, pack version) | Publish the client pack and record the revision; no restart. Prod runs the join smoke first |
| Docs/dashboard/workflow-only change | No server deployment; republishes the unchanged client pack so it names the same revision as the marker |
| Code/config/other changes, or an unknown diff | Build and perform a full client/server handoff |

Our existing recipe is a candidate for silent reload. The script only updates
configured packs already present in the world. It backs up affected packs,
checks reload logs, and attempts rollback if the reload fails. Adding a new pack,
changing Java/config, or changing world-generation definitions needs more than
this path. A restart also does not regenerate terrain in existing chunks.

**A green Deploy Beta run does not always mean a restart or a new deployment
marker.** Inspect the selected mode. Silent reload does not rewrite the normal
full-deploy marker.

### 4. Verify the player experience on beta

Use the beta client channel and check the recipe in-game. Record the revision,
environment, and result. For a silent reload, retain the workflow/reload evidence
as well as the older full-deploy marker.

For a code change, also check that the matching client publication is available.
**Packwiz** manages the client pack; **Prism** is the launcher that runs packwiz
before starting Minecraft. Restarting the launcher lets it fetch changed files.

Beta allows GitHub Pages publication to finish propagating after the server
returns. A fresh beta server can therefore briefly be ahead of its public client.

### 5. Promote deliberately to production

Production follows `release/prod`, not `main`. Advancing that branch triggers the
production workflow. Use a reviewed, pinned promotion PR for the normal release
path; follow the [release checklist](delivery-operations.md#normal-release-checklist).
The owner merges it during an empty-player window. Prefer **Create a merge commit**
for promotion PRs so main's ancestry is retained.

Squash-merging creates a different commit ID. The deployment gate permits that
only when the complete source tree matches verified beta. GitHub can then show
"ahead/behind" even when the files are identical; that count is not a release backlog.

The dashboard also has a direct fast-forward control behind typed confirmation,
an operator block, and player-count/ancestry checks. It is a separate operational
path, not a substitute for the PR checklist.

**The promotion contract is the machine-checkable policy.** Every promotion
path — the dashboard's promote control and `promote-when-empty.sh` — evaluates
`scripts/verify-delivery.py contract --candidate <sha>` and refuses on any
failing check: identical-tree healthy beta, green main CI for that tree, no
unexplained beta drift, no operator block, backup pipeline readiness, a fresh
isolated-restore proof, and an armed join gate. Where this contract and older
prose differ, the contract wins; changing policy means changing the contract.

**Identity is source-tree equality, not commit ancestry.** Squash promotion
rewrites commit IDs without changing the deployed files, so every identity
decision compares Git trees: the dashboard's promotion panel and promote handler
treat identical trees as in sync, and a promotion PR may reuse green main CI only
under the fail-closed identical-tree + healthy-beta proof
([`reuse-promotion-ci.py`](../scripts/ci/reuse-promotion-ci.py), detailed in
[`deploy-performance.md`](deploy-performance.md)). These are the same rule applied
at different gates; consolidating them into one machine-checkable promotion
contract is investigation item 2.

**Fast-forward** means the target includes the existing branch history. It says
nothing about whether the candidate works. The dashboard promotion handler does
not itself require green CI, beta acceptance, or a reviewed promotion PR.

The separate `promote-when-empty.sh` tool pins a candidate and waits through
repeated empty-player polls. Neither path reserves the server against players
joining while the later deployment work runs. Follow the release owner's approval
and evidence requirements; do not treat a clickable button as proof of readiness.

Production builds on Arcturus, backs up on the VPS, syncs runtime inputs, and
performs a full handoff. At this source baseline, prod has no automatic
datapack-only fast path. The Java mods are built on Arcturus; the Discord bot's
Docker image is built on the VPS.

## What a full handoff does

A **client/server handoff** coordinates the pack players download with the server
they can join:

1. Generate and push a staged client pack for the target source revision.
2. Verify the stage: publicly for prod, locally for beta.
3. Warn players, flush the world to disk, disable saves, and stop Minecraft.
4. Activate the client channel. Prod waits for public verification; beta's public
   check is best-effort.
5. Start the target server and check responsiveness/stability.
6. Re-enable saves, write the deployment marker, and clear the failure marker.

Production defaults to a 60-second countdown and 30-second stability observation;
beta defaults to three and eight seconds respectively. These are script defaults,
not service-level guarantees.

If the handoff fails after crossing the stop boundary, it leaves a **quarantine
marker** and tries to keep Minecraft stopped. This avoids reopening an old server
against the new client. Before a completed save/freeze, failures aim to preserve
the running server. See [failure diagnosis](delivery-operations.md#4-a-full-handoff-failed).

This transaction covers the Minecraft handoff, not every production change:
runtime input synchronization and bot adoption happen earlier in the workflow.

## Know which source of truth to use

| Question | First place to look |
|---|---|
| Which custom mods build, test, and ship? | [`mods/manifest.toml`](../mods/manifest.toml) |
| Which server dependencies and mounts are intended? | [`server/compose.yml`](../server/compose.yml), [`server/beta/compose.yml`](../server/beta/compose.yml) |
| How are client files generated? | [`scripts/gen-client-pack.sh`](../scripts/gen-client-pack.sh) plus the public pack checkout's existing configuration |
| Which revision should each environment run? | GitHub `main` / `release/prod` |
| Which full deployment last completed? | Server `.newhaven-deploy.json` |
| Which client is published? | Public channel `status.json` and `pack.toml` |
| What is actually running now? | Container health, mounted artifacts, logs, and relevant runtime checks |
| What do mod names and install sides mean? | [`modlist.md`](modlist.md) |

The server image is `itzg/minecraft-server`; its startup scripts resolve/download
third-party mods and copy configured content into persistent data. A **bind mount**
exposes a host file or directory inside a container. Replacing host files is
therefore operationally significant even if Git HEAD stays unchanged.

Beta's permanent home is also the canonical development checkout. Deployment
copies selected runtime inputs there without checking out the deployed commit.
**Local `git log -1` is not a reliable answer to “what is beta running?”**

## What “done” proves

| Evidence | What it proves — and where it stops |
|---|---|
| PR merged | Source changed; no runtime proof |
| CI green | Selected automated checks passed; no player join proof |
| Full deploy succeeded | Script reached its completion/health checks; no complete artifact audit |
| Client marker/hash verified | `status.json` agrees with `pack.toml`; not every referenced file was downloaded and checked |
| Client-join smoke passed | Tested client joined an isolated offline server; not Microsoft authentication or the production world |
| Human playtest passed | The recorded behavior worked in the tested environment/revision |

The join smoke uses an isolated copy of Prism's cached runtime, runs packwiz,
checks the exact pack hash and installed mod bytes, and joins a loopback offline
server. It avoids Prism's account dialog without reading account credentials.
Keep an interactive Minecraft client closed while it runs. See
[the smoke runbook](client-join-smoke.md) for setup and limits.

CI, beta, and prod rebuild jars separately. Some client-only dependencies resolve
to latest compatible versions, and the client generator preserves configuration
from the public pack repository. A source SHA or pack version is useful provenance,
but not a guarantee of identical bytes on a later rebuild.

Beta/prod Compose parity has explicit environment exceptions. Quests and the
Field Guide are now [parked outside both release channels](parked-reference-features.md),
including their FTB/Patchouli dependencies. Beta success is evidence for the
tested beta configuration, not proof of every production-world behavior.

## Where Discord fits

Discord is the player onboarding entry point. The production bot links a Minecraft
account, updates the whitelist, grants the Settler role, sends install steps, and
tracks invites. Its SQLite database is persistent state.

The bot writes Minecraft commands through a shared **FIFO**, a named pipe. It
does not need the Docker socket or **RCON**, Minecraft's remote console interface.
Deployment and monitoring use console access separately.

In-game `/feedback` writes an event to `events.jsonl`. A sidecar consumer reads it
and creates a GitHub issue. Newer lifecycle code tracks player-visible status and
offline notifications, but needs a running consumer and explicit operator updates.
Closing an issue or changing its label does not automatically tell the player
that a fix is live.

A beta onboarding bot must not share production Discord authority with a separate
database: that previously caused role removal. Beta's optional feedback-only
worker avoids Discord login entirely. See [feedback diagnosis](delivery-operations.md#6-feedback-or-discord-is-not-working).

## Your first useful task

Use [the read-only checks](delivery-operations.md#1-what-is-deployed) to answer:

1. What are the desired beta/prod SHAs?
2. Do each environment's server and public client markers agree?
3. Did the latest beta run do a full deploy, reload, or no-op?
4. Is the client-join gate enabled?

Being able to explain a disagreement is more useful than memorizing deployment
commands. Once you can do that, pick a small issue and follow its change to beta.
