# Pack Boot Smoke — Lane 10 Server Packaging

**Question this answers:** does New Haven's confirmed-core mod set co-load in one
dedicated-server JVM and reach **"Done"**? Until now the load-bearing mods lived
in purpose-built dirs (`server/data/mods` = 109 jars, `sea/mods`, `table/mods`,
`gooddog-test`, `hearthfolk-test`) and had never booted together.

- **Toolchain:** MC 1.21.1 / NeoForge 21.1.235 (matches `compose.still-life.yml`).
- **Assembled set:** `server/pack/mods` (gitignored, NEW dir — the active
  `server/data/mods` scanning set was left untouched).
- **Compose:** `server/compose.pack-boot.yml`, itzg image, pinned ports
  **host game 26100 / host RCON 26110**.
- **Date:** 2026-07-12.

---

## 1. Confirmed-core definition (this pass)

Per the lane brief: modlist rows with a pinned version and no
`candidate`/`feel-test`/`verify 1.21.1` flag, **unioned with** the load-bearing
gameplay set (worldgen `server/data/mods`, Small Ships, Create, Good Dog,
Hearthfolk, Farmer's Delight + core cooking addons).

Resolved outcome: the worldgen `server/data/mods` set (**109 jars**) already
contains every pinned load-bearing row — Create, Small Ships, Farmer's Delight +
Cooking for Blockheads + Ocean's Delight + the Let's Do addons, Serene Seasons,
Better Days, Aquaculture, Aileron, Dynamic Trees (+Plus), Distant Horizons,
FTB Quests/Teams/Library, YUNG's suite, etc. The union therefore adds only the
two custom mods:

- **gooddog-0.1.0.jar** (`gooddog/build/libs`, built 2026-07-06 — pre-dates the
  Phase 4 gameplay landings; loads the mod, adequate for a boot smoke).
- **hearthfolk-0.1.0.jar** (`hearthfolk/build/libs`, built 2026-07-06 — same
  staleness caveat; boot smoke only).

**Assembled total: 111 jars.** No duplicate library basenames in the set (the
109-set is already single-copy: one architectury, one balm, one caelus, one
geckolib, etc.), so no dedup was required.

### Client-only mods left in the set
The 109-set includes client-facing mods (Distant Horizons, Plasmo Voice,
Camerapture, BlueMap is server-side). On a NeoForge dedicated server these load
harmlessly or self-skip; they are not removed (quarantine-only rule). Flagged
here so a later client/server split lane knows they rode along.

## 2. Resolved version manifest

The concrete NeoForge-1.21.1 jar actually assembled for each row. Drift from
`modlist.md`'s planning versions is noted (modlist is a planning index, not a
lock file):

| Mod | modlist says | assembled jar | note |
|-----|--------------|---------------|------|
| Create | 6.0.2 | create-1.21.1-**6.0.10** | drift (newer) |
| Better Days | 3.3.5.0 | betterdays-1.21.1-**3.3.6.3** | drift (newer, flagged in brief) |
| Aquaculture 2 | 2.7.17 | Aquaculture-1.21.1-**2.7.21** | drift (newer) |
| Small Ships | 2.0.0-b2.0 | smallships-…-2.0.0-**b2.1** | drift (newer) |
| Farmer's Delight | 1.3.2 | FarmersDelight-1.21.1-1.3.2 | match |
| Serene Seasons | 10.1.0.3 | SereneSeasons-…-10.1.0.3 | match |
| Aileron | 1.1.4 | aileron-…-1.1.4 | match |
| Dynamic Trees | 1.7.2 | dynamictrees-…-1.7.2 | match |
| Dynamic Trees Plus | 1.3.2 | DynamicTreesPlus-…-1.3.2 | match |
| Distant Horizons | 3.1.2-b | DistantHorizons-3.1.2-b-… | match |
| FTB Quests | 2101.1.27 | ftb-quests-…-2101.1.27 | match |

Full assembled manifest (111 jars) is the file list in
`server/pack/mods/` — see the git-tracked list at the end of this note.

## 3. Boot result

_(filled in below as boot rounds run)_

## 4. Quarantine log

_(each entry = one captain decision line: jar, crash excerpt, suspected cause)_

## 5. Captain decision list

- **Stardew Fishing present in the load-bearing set but modlist marks it CUT**
  (`stardew_fishing-3.7-1.21.1.jar`; modlist §Cut — "mandatory catch-failure
  minigame contradicts the vanilla-rhythm pillar, SEA_SPEC §9). It rode along in
  the `server/data/mods` scanning set. Quarantine-only rule kept it in for the
  boot; **captain: cut from the real pack.**
- **Worldgen stack is the retired Tectonic/Terralith jars, not Still Life.** The
  109-set carries tectonic/Terralith/Biolith/Lithostitched/ClimateRivers/
  TerraBlender/dtterralith; the active launch worldgen (Still Life + Lithosphere)
  is delivered as *datapacks*, out of this lane's scope. This smoke boots the
  jar-set worldgen. **Captain: the confirmed-core-vs-Still-Life worldgen
  reconciliation is a Lane 01 call, not a boot call.**
- **gooddog/hearthfolk jars are 2026-07-06 builds** (pre-Phase-4 / pre-roster
  gameplay). Fine for co-load proof; **captain: rebuild from merged main before a
  real pack ships.**

## 6. Second pass (candidates) — NOT this lane

Candidate/feel-test/verify-1.21.1 rows (Fishing Real, Fish of Thieves, Alex's
Caves, Epic Fight, etc.) are an explicit second pass once confirmed-core boots
clean.
