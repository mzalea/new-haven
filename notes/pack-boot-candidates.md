# Pack Boot Candidates — Lane 10 Server Packaging (second pass)

**Question this answers:** do New Haven's candidate / feel-test / verify-1.21.1
mods co-load on top of the proven 111-jar confirmed-core set and reach
**"Done"** in one dedicated-server JVM — and which must be quarantined?

This is the explicit second pass the confirmed-core boot deferred
(`notes/pack-boot-smoke.md` §6). The confirmed-core is not re-opened: it is the
same 111-jar layer, unchanged, with candidates layered on top.

- **Toolchain:** MC 1.21.1 / NeoForge 21.1.235 (matches the confirmed-core pass).
- **Confirmed-core layer:** a *copy* of the 111-jar set (109-jar worldgen
  `server/data/mods` + gooddog-0.1.0 + hearthfolk-0.1.0, the same 2026-07-06
  custom-mod builds used in the confirmed-core pass — kept identical so the
  only variable is the candidates). The confirmed-core `server/pack/mods` was
  **not mutated**; work happened in a new gitignored overlay
  `server/pack-candidates/mods`.
- **Compose:** `server/compose.pack-candidates.yml`, itzg image, pinned ports
  **host game 26100 / host RCON 26110**.
- **Date:** 2026-07-12.

---

## 1. Resolved candidate manifest

Modlist rows flagged `candidate` / `feel-test` / `verify 1.21.1` across the
fishing (§Fishing), ocean (§Ocean), Lane 07 animal keeps (animals-spike), and
Lane 11 survival (§Candidates) sets. For each: the concrete NeoForge-1.21.1 jar
pinned, or a "no build / not layered" reason.

| Candidate | modlist flag | Source | Resolved jar | Layered? |
|-----------|--------------|--------|--------------|----------|
| Fishing Real | feel-test (Lane 02) | Modrinth `fishing-real` | `fishingreal-neoforge-1.21.1-1.9.1.jar` | yes |
| Fish of Thieves | verify 1.21.1 (Lane 02) | Modrinth `fish-of-thieves` | `fish_of_thieves-mc1.21.1-v21.1.2.0-neoforge.jar` | yes |
| Unusual Fish Mod | feel-test (Lane 02) | Modrinth `unusual-fish-mod` | `unusualfishmod-1.21.1-1.1.13.jar` | yes |
| Aquaculture Delight | candidate (Lane 02) | Modrinth `aquaculture-delight` | `aquaculturedelight-1.2.0-neoforge-1.21.1.jar` | yes |
| Naturalist | curated keep (Lane 07) | Modrinth `naturalist` | `naturalist-1.0.2-neoforge-1.21.1.jar` | yes |
| Animal Feeding Trough | keep (Lane 07) | Modrinth `animal_feeding_trough` | `animal_feeding_trough-1.1.2+1.21-neoforge.jar` | yes |
| Natural Charcoal | candidate (Lane 11) | Modrinth `natural-charcoal` | `naturalcharcoal-1.21.1-1.1.jar` | yes |
| Sweety's Archaeology | candidate (Lane 11) | Modrinth `sweety-archaeology` | `sweety_archaeology-1.0.9b-neoforge-1.21.1.jar` | yes |
| Alex's Caves (Unofficial Port) | hard boot gate (Ocean) | Modrinth `alexs-caves-(unofficial-port)` | `alexscaves-2.0.10.jar` | yes |
| Epic Fight | curated experiment (Lane 11) | Modrinth `epic-fight` | `epic-fight-21.17.3.1-mc1.21.1-neoforge.jar` | yes |

### Pulled-in dependency (fix-before-quarantine)
| Dependency | Why | Resolved jar |
|-----------|-----|--------------|
| Cloth Config | Fish of Thieves hard-requires `cloth_config ≥ 15.0`; not in the confirmed-core set. Added and re-booted before any quarantine call (see §3, round 1). | `cloth-config-15.0.140-neoforge.jar` |

Naturalist's GeckoLib, Animal Feeding Trough's Architectury, and Alex's Caves'
Citadel required-deps are all already in the confirmed-core layer — no extra
libraries needed for those three.

### Not layered — by design (no boot attempt)
| Candidate | modlist flag | Why not resolved |
|-----------|--------------|------------------|
| Gliders / Hang Glider / Paragliders | candidate (Lane 11) | Design-blocked, not build-blocked: SURVIVAL_SPEC §5.3 — Paragliders' bundled stamina wheel would undo the no-stamina decision, and the travel-hierarchy call sits on Lane 04. Held out of the boot pending that decision, not quarantined. |

### No 1.21.1 NeoForge build
None. Every candidate that was in-scope to layer had a resolvable NeoForge
1.21.1 jar. (The official `alexs-caves` project has no 1.21.1 build — only the
community **Unofficial Port** does, which is what was pinned; the modlist row
already names the unofficial port.)

**Overlay total assembled: 122 jars** = 111 confirmed-core + 10 candidates + 1
Cloth Config dependency.

## 2. Boot result

**CLEAN BOOT — all candidates co-loaded, nothing quarantined.**

```
[Server thread/INFO] [minecraft/DedicatedServer]: Done (39.168s)! For help, type "help"
```

- All **122** jars discovered (one `Found mod file` each, no duplicate/rejected/
  invalid-mod line) and loaded in one NeoForge 21.1.235 JVM.
- Server reached **"Done"** in 39.168s (ModernFix full-JVM: 53.474s), generated
  spawn, RCON answered `list` (`0 of a max of 20 players online`), container
  `healthy`.
- **No `ModLoadingException`, missing-dependency constraint, version
  incompatibility, or crash report** after the Cloth Config fix.
- **Alex's Caves' hard boot gate (SEA_SPEC §9): PASSED** — the unofficial port
  generated + booted clean on the dedicated server. This clears the modlist's
  "boot clean or it's cut" condition (a *boot* pass, not a keep/cut call).

### Non-fatal noise (311 ERROR lines — characterized, all benign)
Every ERROR is a data-parse skip, none blocks boot. The confirmed-core pass had
303; the candidates added ~8, all cosmetic:
- **~303 × `[minecraft/LootDataType]`** — carried over from the confirmed-core
  pass: Create: Steam 'n' Rails / addon loot tables referencing items from
  absent mods (TFC/BYG/Twilight). Standard cross-mod compat noise.
- **1 × `RecipeManager` `naturalcharcoal:charcoal_from_campfire_cooking`** —
  recipe references the `#minecraft:logs_that_burn` tag in a spot the parser
  wants an item; the single recipe is skipped, the mod loads. Cosmetic; chase
  in the config-verify lane if Natural Charcoal is kept.
- **1 × `AdvancementTree` `sweety_archaeology:obtain_climbing_axe`** — one
  advancement failed to load; mod loads fine. Cosmetic.
- **fairylights / createdeco `RecipeManager`, `DataMapLoader modid:example`,
  4 × `RuntimeDistCleaner` client-class-on-server** — all pre-existing from the
  confirmed-core pass (§ `notes/pack-boot-smoke.md` 3), not candidate-caused.

**Verify command (reproduce):**
```
cd server && docker compose -f compose.pack-candidates.yml up -d
docker logs -f new-haven-pack-candidates            # watch for 'Done ('
docker exec new-haven-pack-candidates rcon-cli --port 25575 --password packboot list
docker compose -f compose.pack-candidates.yml down
```
(The overlay `server/pack-candidates/mods` is gitignored; reassemble it by
copying the confirmed-core layer per `notes/pack-boot-smoke.md` §1 and adding
the §1 candidate jars above.)

## 3. Quarantine log

**One transient fix, zero final quarantines.**

- **Round 1 (candidates, no Cloth Config):** crashed at
  `ModLoadingException: Mod fishofthieves requires cloth_config 15.0 or above …
  is not installed`. Per the fix-experiment-before-workaround rule this is a
  missing-dependency line, not an incompatibility — added
  `cloth-config-15.0.140-neoforge.jar` and re-booted rather than quarantining
  Fish of Thieves.
- **Round 2 (Cloth Config added):** clean boot to Done (§2). No mod moved to
  `server/pack-candidates/quarantine/`.

## 4. Captain decision list

Boot proved co-load; these are keep/cut/tune calls the boot lane does not make.

- **Cloth Config becomes a confirmed pack dependency** if Fish of Thieves is
  kept (it hard-requires `cloth_config ≥ 15.0`, absent from the confirmed-core
  111-jar set). If Fish of Thieves is cut, Cloth Config can drop unless another
  kept mod needs it.
- **Alex's Caves cleared its hard boot gate** — the unofficial port boots clean
  on the dedicated server. The remaining keep/cut is a feel/scope/loot-pressure
  call (SEA_SPEC §9, Lane 05), not a boot call. It is also by far the heaviest
  candidate (72 MB jar) and pulls large generated dimensions — worth a
  performance look before a real keep.
- **Naturalist hippo/Small-Ships conflict is unresolved by this boot.** Boot
  proves the mod loads; it does **not** exercise the Mob Removal config that
  animals-spike requires (disable hippo/lion/elephant/giraffe/rhino/zebra before
  launch). Config-verify lane must apply and confirm that config; the hippo↔boat
  conflict is a live-play check, not a boot check.
- **Two cosmetic data errors to chase if kept:** Natural Charcoal's
  campfire-cooking recipe (`#minecraft:logs_that_burn` parse) and Sweety's
  Archaeology's `obtain_climbing_axe` advancement. Both are single-entry skips,
  not launch blockers; belong to the config-verify / data pass.
- **Epic Fight loaded clean but is a both-sided heavy combat overhaul**
  (SURVIVAL_SPEC §5.5: "cut if it changes everyday cozy play"). Co-load proof
  says nothing about that feel gate — a deliberate play-test call.
- **Inherited confirmed-core lines still stand** (`notes/pack-boot-smoke.md`
  §5): Stardew Fishing stays CUT; the jar-set worldgen is the retired
  Tectonic/Terralith stack and its reconciliation with Still Life is a Lane 01
  call; gooddog/hearthfolk are 2026-07-06 pre-Phase-4 builds and should be
  rebuilt from merged main before a real pack. This pass reused those same
  stale custom jars on purpose, to keep the confirmed-core layer identical.

## 5. What this lane did NOT do

- **No keep/cut** — quarantine-only; every candidate that booted stays in.
- **No config balancing / tuning** (Naturalist Mob Removal, Natural Charcoal
  fire settings, Epic Fight opt-in scoping) — that is the config-verify lane.
- Did not mutate the confirmed-core `server/pack/mods`, `server/data/mods`, or
  any active runtime path — assembled into a separate gitignored overlay.
- Did not touch Still Life worldgen datapacks or seed paths (Lane 01).
