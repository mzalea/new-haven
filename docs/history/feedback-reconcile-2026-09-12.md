# Feedback reconciliation — 2026-09-12

> **Historical snapshot.** A dated, point-in-time record kept for provenance. It is **not** live status — query the running system (see [`../delivery-operations.md`](../delivery-operations.md)) before acting on anything here.

Reconciles open, stage-labeled GitHub feedback issues (`mzalea/new-haven`) against
what actually landed on `main`, inspecting this worktree plus merged PRs **#199–#225**.

- **Scope:** all 23 open issues carry a `stage:` label; all are covered below.
- **Method:** code inspection in this worktree + `git log`/`git show` for PRs #199–#225.
- **Constraint:** this is a read-only audit. No code was changed and no `gh` mutation was run.
  The command checklist at the bottom is for a human to run later.
- **Authorization note:** #174 (saddle-fishing) is pre-authorized to close per the roadmap.

## Verdict table

| Issue | Stage | Shipped? | Verdict | Evidence (PR# / path) |
|---|---|---|---|---|
| **#174** Add saddles to fishing treasure | ready | **Yes** | **close** (authorized) | Saddle entries present in `pack/datapacks/zz_newhaven_loot_cleanup/data/minecraft/loot_table/gameplay/fishing/treasure.json` (lines 13, 78); landed via `76a0ad29` "integrate … fishing treasure" (PR #203). Datapack-gated in CI. |
| **#175** Stop axes costing extra combat durability | ready | **No** | **still-pending** | No attack-durability mixin. `mods/newhaven-core/.../NewHavenCoreConfig.java:787` explicitly states durability/wear is a deliberate **no-op** (defers to #59). Feature not implemented. |
| **#176** Trim what Jade shows by default | explore | **No** | **still-pending** | No `jade-client.toml` anywhere (`find` empty). Jade appears only in docs/modlists, not in `client/config/` or `server/config-overrides/`. No default shipped. |
| **#177** Creeper wild-magic surprise | explore | **No** | **still-pending** | No `CreeperExplosionEvents` class; no explosion/detonate handler in newhaven-core. Nothing built. |
| **#178** Cats/birds come home after death like dogs | explore | **Partial** | **advance-stage** (keep open) | Good Pets (#211, #216) added a shared companion roster covering `naturalist:bird` + vanilla cat: `mods/gooddog/.../PetRoster.java`, `PetSlot`, `PetCapRules`. **But** the headline ask is unmet — `PetDeathEvents.java` only *clears the cap slot* when a cat/bird dies ("dead pets don't permanently block the cap"); it does **not** cancel death or bring them home frail next morning (that path is wolf-only, in `RunawayEvents`). The keep/cut decision (shared roster vs per-species) is effectively resolved; death-cancel homecoming still pending. |
| **#179** Improve Good Dog pathing, mode switching, recall | explore | **Partial** | **advance-stage** (keep open) | Pathing + mode-switching largely landed: `FollowPathing.java` (lead-aim, corner-cutting) + `AnticipatingFollowOwnerGoal.java` (#211/#213), whistle sit/stand toggle in `PetWhistleEvents.java` (#211/#216). **Recall-to-player NOT shipped** — the Pet Whistle is a park/deploy *toggle*, and `/gooddog bringhome` sends a dog *home*, not to the player. Live goat-horn-style recall still pending. |
| **#180** Give combat more depth (light) | decide | **No** | **still-pending** | No combat mod added to `server/compose.yml`/client pack; no combat-tweak mixins. Decision not recorded. (#175 is its ready-now subset, also unshipped.) |
| **#181** Manage parties/claims from in-game commands | explore | **No** | **still-pending** | No `/party` or `/claim` command class. `OpacBridge` exists for wildlife only; no command wrapper specced or built. |
| **#182** Understand Camerapture photos/frames | explore | **No** | **still-pending** | Pure research issue; no writeup in `docs/`. Not started. |
| **#183** Make modpack feel like a cohesive community server (parent) | explore | **Partial** | **advance-stage / comment** (keep open as tracker) | Several children landed: Getting Settled onboarding (#208/#217), compact `/help` + `/color` chat polish (#205), Patchouli Field Guide (#218, `pack/datapacks/newhaven_field_guide/`). Other named children still open (#176 Jade, #182 Camerapture, #70 Controlify, #81 Q&A). This is a tracking issue — keep open, note progress. |
| **#197** Slim local-only Tom's Simple Storage profile | explore | **No** | **still-pending** | No Tom's Simple Storage in manifests/compose; no recipe-removal datapack. Research/decision only. |
| **#144** Catch up Dynamic Trees growth on chunk reload | explore | **No** | **still-pending** | `mods/newhaven-core/.../CatchupEvents.java` has no DT/tree handling (crop-only). Neither phase built. |
| **#117** Small Ships distinct voyage roles | decide | **No** | **still-pending** | PR #224 (`53d66185`) tuned **vanilla** rowboats (`VanillaBoatSpeedMixin`) + horses (`HorseRideSpeedMixin`) and **explicitly excludes** `Ship.controlBoat`. Small Ships hull config untouched; role differentiation not decided/implemented. |
| **#151** Wildlife feel lane: post-merge ops checklist | ready | **No** | **still-pending** | Remaining items (persist authority/enforce/reset arming to config; fold beach-retune datapack into mod source) not addressed by #199–#225. Still armed in-memory only per memory. |
| **#62** Teach land claims on first join | ready | **No** | **still-pending** | Onboarding infra shipped (Getting Settled #208/#217, Field Guide #218) but neither teaches the claim flow: `getting_settled.snbt:44` only mentions claims in passing ("a waypoint … doesn't claim land"); no claim/party entry in `newhaven_field_guide`. First-join claim teaching not built. |
| **#66** Ambience-only birdhouse | explore | **No** | **still-pending** | Bird work in #219 is a *pet companion* (BirdScout/minimap), not a placeable ambience birdhouse block. Prototype not built. |
| **#61** Claim-safe pathmaker boots | explore | **No** | **still-pending** | No path-wear item/equipment hook in any mod. Not started. |
| **#67** Replenish non-tree frontier forage | explore | **No** | **still-pending** | Evidence-trigger issue; no depletion measured, no reseeding system. Correctly still waiting on evidence. |
| **#70** Optional Controlify profile | decide | **No** | **still-pending** | No Controlify in client generator/manifests; no reference-device matrix. Not started. |
| **#85** Walkable decks on stationary Small Ships | explore | **No** | **still-pending** | No deck-walkability spike in code. Not started. |
| **#81** Curated in-game Q&A after docs authoritative | explore | **No** | **still-pending** (precondition now met) | No Q&A prototype. Note: its stated precondition — authoritative player docs — is now closer with the Field Guide (#218) shipped; candidate to re-scope/advance. |
| **#76** Upstream one validated packmaker hook | explore | **No** | **still-pending** | No packmaker-hook upstreaming in #199–#225. Not started. |
| **#107** Smallest resource envelope for a fresh container | explore | **No** | **still-pending** | No container resource-envelope measurement/artifact. Not started. |

### Summary counts
- **close:** 1 (#174, authorized)
- **advance-stage:** 3 (#178, #179, #183 — partial work landed; keep open)
- **still-pending:** 19

Only #174 has shipped to a closeable state. #178/#179 have real groundwork from the
Good Pets / follow-pathing work but their headline asks (death-cancel homecoming;
recall-to-player) are not implemented, so they stay open with a stage bump.

---

## Command checklist (run later — NOT executed by this audit)

### Authorized now

```bash
# #174 — saddle-fishing shipped (treasure.json + PR #203); pre-authorized to close.
gh issue close 174 --repo mzalea/new-haven \
  --comment "Shipped: saddle added to fishing treasure loot (pack/datapacks/zz_newhaven_loot_cleanup/.../fishing/treasure.json) via PR #203 (76a0ad29). Datapack-verify green. Closing per roadmap."
```

### Suggested stage advances (review before running — partial work landed)

```bash
# #178 — Good Pets shared roster (cats + naturalist birds) landed via #211/#216, resolving
# the roster-vs-per-species decision. Death-cancel + next-morning-frail homecoming still
# pending (PetDeathEvents only frees the cap slot). Bump explore -> decide, leave open.
gh issue edit 178 --repo mzalea/new-haven \
  --remove-label "stage: explore" --add-label "stage: decide"
gh issue comment 178 --repo mzalea/new-haven \
  --body "Partial: Good Pets (#211/#216) added the shared companion roster covering vanilla cats and naturalist birds (PetRoster/PetSlot/PetCapRules), so the roster-vs-per-species question is settled. Still pending: PetDeathEvents currently only clears the cap slot on a cat/bird death; it does not cancel death or return them frail next morning (that path is wolf-only, in RunawayEvents). Remaining work is porting the death-cancel/homecoming loop to cats+birds."

# #179 — Follow pathing (FollowPathing/AnticipatingFollowOwnerGoal) and whistle mode toggle
# landed via #211/#213/#216. Recall-to-player still pending. Keep in explore or bump as you see fit.
gh issue comment 179 --repo mzalea/new-haven \
  --body "Partial: lead-aim follow pathing (FollowPathing + AnticipatingFollowOwnerGoal) and sit/stand mode toggle via the Pet Whistle landed in #211/#213/#216. Still pending: a recall that brings owned dogs TO the player — the whistle is a park/deploy toggle and /gooddog bringhome sends dogs home, not to the player. Goat-horn-style live recall remains the open piece."

# #183 — parent/tracker: record child progress, keep open.
gh issue comment 183 --repo mzalea/new-haven \
  --body "Progress on children: Getting Settled onboarding (#208/#217), compact /help + /color chat polish (#205), and the Patchouli Field Guide (#218) have shipped. Still-open children: #176 (Jade defaults), #182 (Camerapture), #70 (Controlify), #81 (in-game Q&A). Keeping this open as the tracker."

# #81 — precondition (authoritative player docs) now met via Field Guide #218; consider re-scoping.
gh issue comment 81 --repo mzalea/new-haven \
  --body "Precondition update: the Patchouli Field Guide (#218) is now the authoritative player-docs surface this issue was waiting on. Ready to re-scope the curated in-game Q&A against it."
```

### No action (still-pending, correctly open)

`#175 #176 #177 #180 #181 #182 #197 #144 #117 #151 #62 #66 #61 #67 #70 #85 #76 #107`
— features not yet in `main`; leave labels/stages as-is. (#175 note: axe durability is an
intentional no-op per `NewHavenCoreConfig.java:787`, so it is stalled-ready, not shipped.)
