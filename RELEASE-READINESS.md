# Release Readiness — New Haven

Reconciliation of what's actually built against what release refinement still
needs. Current-state only; history is in git + `MERGE-QUEUE.md`. The lane detail
lives in `workstreams.md`; this is the launch-gate view.

## Status line

Building is effectively complete. **144 lane branches merged to `main`; every
`MERGE-QUEUE.md` entry reads `Status: landed`.** Shipped: 5 custom mods, 7
datapacks, a full worldgen tooling pipeline, and the delivery machine that
landed it all. What remains is mostly **captain feel-passes on a live server**,
a few untouched numeric dials, and one true content gap (a pack-wide item
census). The launch gate is human verification, not more building.

## Built + verified (landed to main)

- **Custom mods (5):** `hearthfolk` (server-side villager overhaul — 9 roles,
  brain-authority scheduling, data-driven stock tables, season overrides,
  articulated-arm renderer), `gooddog` (trainable wolves, Phases 1–4,
  live-verified), `foodeffects`, `tempo` (crop/baby/breed rate multipliers +
  gestation), `sleepatdusk`.
- **Datapacks (7):** `newhaven-cooking-v1`, `newhaven-crops-v1` (crop-death
  protection), `newhaven-declutter-v1`, `newhaven-fishing-v1` (catch loot),
  `newhaven-loot-firewall-v1` (RS netherite/debris strips), `newhaven-seasons-v1`
  (SS biome mapping), `newhaven-spacing-v1` (settlement-tier structure spacing).
- **Worldgen:** seed `424015194276`, spawn `-15811,-2055`, 40k border; champion
  climate iter-1707 (109/109 biomes, cozy blend heart) + volcanic_islands 2.2×;
  applied reproducibly via `scripts/apply-final-worldgen.py`. Optimizer + curator
  tooling landed and stopped.
- **Loot:** loot-table index (~5k tables), mob-entity index, RS overrides,
  loot-firewall modifier, Lootr curated copies, Alex's Caves currency override.
- **Create:** boot gate passed; declutter + food-cut trims landed.
- **Packaging:** 111-jar core boots clean; `INSTALL.md` with locked seed; client
  settings profile; client/server split; worldgen datapacks pinned.
- **Quests:** FTBQuests snbt authored; item-ID audit clean.
- **Survival:** grave mod resolved to GraveStone; Stardew Fishing cut.
- **Delivery infra:** `lane-land.sh`, merge queue, dynamic watchdog, slate
  chaining, hourly First Mate, verify floor.

## Next up — resume here

The launch gate is a set of **captain feel-passes on a live server** (nothing
else can advance these lanes):

1. **Worldgen map** — feel-pass the 40k×40k render at :8101 once spawn fills in
   (`server/render-launch-world.sh`, ETA ~4–5 days from 2026-07-16).
2. **Fishing** — client verify: override loot wins warm-vs-cold, vanilla fishing
   intact, Neptunium gone (`notes/loot-datapack-smoke-2026-07-12.md`).
3. **Seasons** — feel-pass seasons in-world; verify drink effects fire `Finish`.
4. **Create** — live train-route pass + 4 open config calls
   (`notes/create-smoke-2026-07-12.md`).
5. **Survival** — SURVIVAL_SPEC §6 play-pass → keep/cut/defer each candidate.
6. **Hearthfolk arms** — visual pass on the articulated-arm renderer
   (`feat/demo-showcase`; stale-jar trap — always `./gradlew jar` + redeploy+md5).
7. **Good Dog** — feel-pass Phase 4, then Phase 5 polish.

## Open threads / gaps (not yet started)

- **Boat speeds** — least-touched dial. `water-lane-boat-stuff-chat.md` exists,
  no config committed. Needs a captain feel number.
- **Vanilla ore rates** — netherite/debris clamped via loot, but no dedicated
  vanilla-ore distribution/rarity pass.
- **Pack-wide item census** — DONE (`lane-item-census`, `census/pack-registry.json` +
  `census/PACK-ITEM-CENSUS.md`): 6 328 registry entries across 54 mods from 109 jars.
  Gaps: 6 custom New Haven mods not in scan set (need server dump); stardew_fishing
  jar still in `server/data/mods/` (cut mod, flag in NEEDS-CAPTAIN). Prune pass = captain.
- **6 parked captain decisions** in `NEEDS-CAPTAIN.md`: Plasmo Voice UDP vs
  Cloudflare-tunnel ingress, OPAC claim limit + spawn-hub extent, RS
  diamond/emerald loot tables (need structure frequency), winter-only Hearthfire
  Stew gate, deferred recipe vehicles/food-effect ambiguities.

## Repo hygiene

- **69 untracked files** in the working tree (`systemd/*.service` mirrors,
  `preview-shots/`, `notes/exec-brief-*.md`, scale-AB scripts). Pre-existing
  scaffolding, not lost work — worth a decide-track-or-gitignore sweep.

## Resume commands

- Render progress: `sudo docker exec new-haven-still-life-view rcon-cli "chunky progress"`
  (warm RCON with a few `list` calls first).
- Re-verify worldgen overlay: `python3 scripts/apply-final-worldgen.py --verify`.
- Lane state truth: `MERGE-QUEUE.md` + `workstreams.md` Status Board.
- Landed-lane count: `git log --oneline --merges | wc -l`.
</content>
