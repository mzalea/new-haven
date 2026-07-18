# New Haven — Reproducible Install & Launch Checklist

> **Docs status:** Lane 10 Server Packaging (Planning → Authored).
> All fill-in-the-blank values are resolved. Captain flyaround pass still pending (§9.1 spacing fine-tune).
> Everything is decided and ready to apply.

---

## 1. Prerequisites

### Software

| Requirement | Version | Notes |
|-------------|---------|-------|
| Java | 21 (LTS) | NeoForge 21.1.x requires Java 21; use Eclipse Temurin or GraalVM |
| NeoForge | **21.1.235** | Exact version — matches pack-boot-smoke and all mod compatibility gates |
| Docker + Compose plugin | current | Required for the Orchard stack path; optional for bare-metal |
| RCON client (`rcon-cli`) | any | Used by the launch checklist smoke tests |

### Hardware (server — Orchard)

| Resource | Minimum | Notes |
|----------|---------|-------|
| RAM | 8 GB JVM heap | Use `-Xms4G -Xmx8G` or match itzg `MEMORY=8G` env var |
| CPU | 4-core | Orchard is headless Debian 13; Create contraptions and Chunky pregen are the peak loads |
| Disk | 20 GB for world + jars | Chunky pregen to a 15k-radius ring is the largest disk consumer |

### Network

**Ingress: Cloudflare Tunnel only. Zero port forwards.** This is a locked ship architecture decision.

- Game port 25565 reaches Orchard through the Cloudflare Tunnel — no firewall rule needed.
- **Plasmo Voice (UDP) cannot traverse the tunnel** — this is an open NEEDS-CAPTAIN decision. Do not smoke-test voice over the tunnel until resolved.

See `NEEDS-CAPTAIN.md` §"Lane 06 Economy Config" for the three open captain calls (claim count, spawn-hub extent, Plasmo Voice UDP).

### Repo checkout

```bash
git clone <new-haven-repo>
cd new-haven
```

All source-controlled datapacks, mod configs, and custom mod source are in the repo.
Assembled jar files (`server/pack/mods/`, `server/pack-candidates/mods/`) are gitignored — they live on Orchard's disk.

---

## 2. Mod Assembly

### 2a. Confirmed-core set (111 jars → 110 effective)

Source: `server/pack/mods/` (gitignored, assembled on Orchard from the pack-boot lane).

**One jar must be removed before shipping:**

| Jar | Reason |
|-----|--------|
| `stardew_fishing-3.7-1.21.1.jar` | modlist marks CUT — mandatory catch-failure minigame contradicts the vanilla-rhythm pillar; it rode along in the worldgen scanning set but must not ship |

**Worldgen: Still Life + Lithosphere (datapacks, wired into `compose.yml`).**

The launch worldgen is **Still Life + Lithosphere**, pulled as Modrinth **datapacks**
(`datapack:still-life`, `datapack:lithosphere` in `server/compose.yml` `MODRINTH_PROJECTS`)
— not jars. The retired Tectonic/Terralith/Terratonic stack was removed from `compose.yml`
on 2026-07-16: `tectonic`, `terralith`, `dynamic-trees-terralith`, `terrablender`, `biolith`,
`climate-rivers`, and `lithostitched` (nothing surviving depends on any of them). The locked
climate tuning lives in the `zz_new_haven_still_life_tuning` overlay — copy it into the
world's `datapacks/` before first launch (see `scripts/apply-final-worldgen.py` and
`server/render-launch-world.sh`, which does this for the launch-world bake).

**Version drift** (assembled jar vs modlist planning version — all drift is newer):

| Mod | modlist planned | assembled jar | Action |
|-----|----------------|---------------|--------|
| Create | 6.0.2 | 6.0.10 | Confirmed OK — boot-smoke used 6.0.10 |
| Better Days | 3.3.5.0 | 3.3.6.3 | Confirmed OK — config keys unchanged |
| Aquaculture 2 | 2.7.17 | 2.7.21 | Confirmed OK — version used in loot-datapack work |
| Small Ships | 2.0.0-b2.0 | 2.0.0-b2.1 | Confirmed OK |

Full assembled manifest: `notes/pack-boot-smoke.md` §2. For source URLs, use the Modrinth pattern:
```
https://modrinth.com/mod/<project-slug>/version/<version-number>
```

### 2b. Candidate additions

Source: `server/pack-candidates/mods/` — an overlay on top of confirmed-core. The candidates below passed the 122-jar co-load boot smoke (`notes/pack-boot-candidates.md`); keep/cut decisions are captain calls that gate their inclusion in the real pack:

| Candidate jar | Boot status | Keep condition |
|---------------|-------------|----------------|
| Fishing Real | Booted clean | feel-test pass |
| Fish of Thieves + Cloth Config | Booted clean (needs Cloth Config dep) | verify 1.21.1 NeoForge; Cloth Config becomes a pack dep |
| Unusual Fish Mod | Booted clean | feel-test pass |
| Aquaculture Delight | Booted clean | keep if Aquaculture Delight bridges FD better than tags |
| Naturalist | Booted clean | Mob Removal config pass (disable hippo/lion/elephant/giraffe/rhino/zebra before launch) |
| Animal Feeding Trough | Booted clean | |
| Natural Charcoal | Booted clean | SURVIVAL_SPEC §6 feel-test pass |
| Sweety's Archaeology | Booted clean | captain keep/cut call after datapack override verified (audited DATAPACK-FIXABLE, override shipped) |
| Alex's Caves (Unofficial Port) | Boot gate CLEARED 2026-07-12 | already kept; loot-firewall override shipped |
| Epic Fight | Booted clean | SURVIVAL_SPEC §6 feel-test pass — cut if it changes everyday cozy play |
| Gliders / Hang Glider / Paragliders | **Not in overlay** — held out | blocked on Lane 04 travel hierarchy; Paragliders stamina wheel conflicts with no-stamina decision |

Do not copy candidates into `server/pack/mods/` until their keep/cut is resolved.

---

## 3. Custom Mods

Five in-house mods must be built from source and copied into `server/pack/mods/` (and the client pack for both-sided mods). Build from the branch that will be landed on `main` before the real pack ships. The jars in `server/pack/mods/` from the boot smoke are 2026-07-06 builds; rebuild from merged main.

| Mod | Side | Build command | Output jar |
|-----|------|---------------|------------|
| GoodDog | **Both** | `cd gooddog && ./dev.sh build` | `gooddog/build/libs/gooddog-0.1.0.jar` |
| Hearthfolk | Server | `cd hearthfolk && ./dev.sh build` | `hearthfolk/build/libs/hearthfolk-0.1.0.jar` |
| Tempo | Server | `cd tempo && ./dev.sh build` | `tempo/build/libs/tempo-0.1.0.jar` |
| SleepAtDusk | Server | `cd sleepatdusk && ./dev.sh build` | `sleepatdusk/build/libs/sleepatdusk-0.1.0.jar` |
| FoodEffects | Server | `cd foodeffects && ./dev.sh build` | `foodeffects/build/libs/foodeffects-0.1.0.jar` |

Copy each output jar to `server/pack/mods/` (and the client pack for GoodDog).

**Note on GoodDog:** GoodDog is both-sided — it registers items (collar, whistle, biscuit) and must be present on the client for item rendering. All other custom mods are server-only and do not need to be in the client pack.

---

## 4. Datapack Assembly

Copy all datapacks to the server's world `datapacks/` folder **before the first launch** that creates the world. Order does not matter; all use `"replace": false` or full same-path overrides that compose cleanly.

### 4a. Gameplay datapacks (repo: `datapacks/`)

| Datapack | What it does |
|----------|-------------|
| `newhaven-fishing-v1/` | Aquaculture loot table overrides: restricts fish to correct biomes (§4.7 outlier fixes), empties neptunium table (Neptune swap) |
| `newhaven-crops-v1/` | Appends FD/vanilla/Vinery crops to `sereneseasons:unbreakable_infertile_crops` (hibernate-not-die in winter) |
| `newhaven-cooking-v1/` | 4 item tags (deep_fish, reef_fish, cave_fish, wetland_fish) + 4 recipe overrides gating signature dishes on rare-fish ingredient slots |
| `newhaven-loot-firewall-v1/` | Loot firewall item tags + Sweety's Archaeology + Alex's Caves loot overrides; the `LootFirewallModifier` GLM in foodeffects.jar strips `#newhaven:loot_firewall` items from every loot roll |
| `newhaven-seasons-v1/` | Biome→season-band overrides for Serene Seasons: 12 tropical Still Life biomes promoted + 17 blacklisted biomes excluded from crop-death (§6.5) |
| `newhaven-spacing-v1/` | Settlement-tier structure spacing: villages 56/14 (vanilla 34/8 widened), Tidal Towns 80/20 (landmark), Ribbits 80/20 (landmark). Flyaround-adjust §9.1 pending captain |

### 4b. Worldgen tuning overlay (repo: `server/datapacks/`)

| Datapack | What it does |
|----------|-------------|
| `zz_new_haven_still_life_tuning/` | New Haven's continent scale, island placement, and climate tuning for Still Life + Lithosphere. **Must be frozen before final world creation.** Copy this to world datapacks alongside the gameplay set. |

**Copy command (adjust server path as needed):**

```bash
# From repo root
cp -r datapacks/newhaven-fishing-v1       /path/to/server/world/datapacks/
cp -r datapacks/newhaven-crops-v1         /path/to/server/world/datapacks/
cp -r datapacks/newhaven-cooking-v1       /path/to/server/world/datapacks/
cp -r datapacks/newhaven-loot-firewall-v1 /path/to/server/world/datapacks/
cp -r datapacks/newhaven-seasons-v1       /path/to/server/world/datapacks/
cp -r datapacks/newhaven-spacing-v1       /path/to/server/world/datapacks/
cp -r server/datapacks/zz_new_haven_still_life_tuning /path/to/server/world/datapacks/
```

For the Docker/itzg stack, the world datapacks directory maps to `./data/world/datapacks/` relative to the compose working directory.

**Structure spacing datapack:** `newhaven-spacing-v1/` ships 3 structure-set overrides (STRUCTURES_SPEC §4.1, lane-05-structure-spacing). Initial values — villages 56/14, Tidal Towns 80/20, Ribbits 80/20 — are committed and included above. Captain flyaround §9.1 may fine-tune these numbers before the first player joins; if so, re-copy the updated datapack.

---

## 5. Server Config

Apply these values before the first launch. Config files are generated at first boot — run the server once without players, then shut it down and edit.

### 5a. `server.properties`

| Key | Value | Reason |
|-----|-------|--------|
| `spawn-protection` | `0` | Replaced by OPAC server claim over the spawn/market hub; vanilla spawn-protection blocks legitimate interactions (shops, doors) inside the hub for non-ops |
| `level-seed` | `424015194276` | Locked Lane 01 seed (iter-1707 climate, 2.2× islands, spawn -15811/-2055) |

### 5b. `config/betterdays-common.toml`

| Key | Value | Reason |
|-----|-------|--------|
| `speedMethod` | `"MINUTES"` | Never `"SEASON"` (conflicts with Serene Seasons) or `"RATIO"` (mod default) |
| `daySpeedMinutes` | `25.0` | 25-minute real-time day |
| `nightSpeedMinutes` | `5.0` | 5-minute unskippable night |
| `enableSleepFeature` | `false` | No Night Skip owns sleep behavior; setting this true would let a single player fast-forward through the night |

### 5c. `config/sereneseasons/seasons.toml`

| Key | Value | Reason |
|-----|-------|--------|
| `sub_season_duration` | `8` | 24-day seasons (~72 MC days to first winter); generous runway, shorten after playtest |
| `progress_season_while_offline` | `false` | Seasons don't advance while the server is empty |
| `day_duration` | `24000` | Leave at default — one full 25/5 cycle is still 24000 dayTime ticks, so no season-config change needed for the day-length stretch |

### 5d. Open Parties and Claims config

File: `config/openpartiesandclaims/`

| Key | Value | Reason |
|-----|-------|--------|
| `maxPlayerClaims` | **144** *(NEEDS-CAPTAIN — confirm or adjust)* | ~12×12-chunk homestead per player; 500 (upstream default) is sprawl on a 5–10 player server |
| `maxPlayerClaimForceloads` | `0` | Player forceloads bypass the admin-gated Create Power Loader policy; keep chunk-loading a server-ops decision |
| `partyOwnedClaims` | `true` | Change from upstream `false` — enables co-building inside shared party claims |
| `claimBonusPerPartyMember` | `100` | Upstream default — parties get proportional extra room |
| *(server claim over spawn hub)* | *(apply via OPAC `/opac admin claim` after hub is built)* | **NEEDS-CAPTAIN** — exact hub chunk extent depends on the market square build; placeholder until built |

### 5e. FTBQuests config

File: `config/ftbquests-common.toml`

| Key | Value |
|-----|-------|
| `open_book_on_new_player` | `true` |

On server quest entries in the `.snbt` files: set `team_data_only: true` for The Harvest Feast and The Full Catalog.

### 5f. Aileron config

| Setting | Value | Reason |
|---------|-------|--------|
| Disable firework boosting | off | Per config.md long-distance transport section |
| Disable Cloudskipper enchantment | off | Would restore sustained high-speed long-distance flight |

### 5g. Small Ships config

| Setting | Value | Reason |
|---------|-------|--------|
| `shipGeneralCannonDestruction` | `0` | Cannons stay cosmetically fun without enabling structural grief |
| Sail + ship recipes | Override lead costs → FD rope or string | Default recipes require 4 leads (slime/trader gate); override at assembly via KubeJS or recipe datapack |

### 5h. GraveStone (henkelmax) config

Mod: `neoforge-1.21.1-1.0.37` — All-Rights-Reserved, user download (not bundled); see §3.

| Setting | Value | Reason |
|---------|-------|--------|
| Owner-only grave break | on | Off by default; prevents other players looting a grave |
| Grave expiry | disabled (default) | Graves do not expire — no drop-on-expiry needed |
| Obituary | on (default) | Shows death coords + item list in chat; pairs with Xaero waypoint |
| Float-to-surface | off | Recovery loop is dive-to-grave + Xaero waypoint; no surface-float needed (SURVIVAL_SPEC §5.4) |

### 5i. Naturalist config (if kept)

Mob Removal: disable hippo, lion, elephant, giraffe, rhino, zebra before any player joins. Hippo attacks boats — this is a launch blocker. Biome spawn also tunable via `tags/worldgen/has_<mob>.json` datapack if config alone is insufficient.

### 5j. Create config

Apply after first boot generates the config files:
- Raise generator output modestly so small water wheels / windmills power a cozy build without large stress arrays (exact values pending a live config dump — see `notes/create-smoke-2026-07-12.md`).
- Power Loader: disable player crafting or admin-gate until TPS cap testing confirms a safe player-facing limit.

### 5k. SleepAtDusk config

File: `config/sleepatdusk-common.toml`

All per-kind flags default `false` (vanilla-neutral). **NEEDS-CAPTAIN** — which kinds to enable and the on/off decision for launch.

---

## 6. World Setup Sequence

Execute these steps in order. Do not open the whitelist until step (f) is complete.

### (a) Generate the world

Set `level-seed=424015194276` in `server.properties`. Start the server. Let it generate the spawn area and reach `Done`. Shut it down.

All gameplay datapacks and the `zz_new_haven_still_life_tuning` worldgen overlay must be in `world/datapacks/` **before this step** — datapacks loaded after initial generation do not retroactively change generated terrain.

### (b) Chunky pregen

Start the server. Run via RCON:

```bash
# Set the world border first, then pregen to that radius
rcon-cli --port <rcon-port> --password <rcon-password> \
  "chunky radius [PREGEN-RADIUS]"
rcon-cli ... "chunky start"
```

`[PREGEN-RADIUS]` is a Lane 01 call — set to the agreed pregen radius once the spawn and world border are confirmed. Pregen fully completes before players join; Distant Horizons LOD generation also benefits from pre-genned chunks.

Monitor progress via `chunky status` until complete. Shut the server down after pregen finishes.

### (c) Set Serene Seasons starting season to last day of winter

This prevents the first winter from arriving before players have had a full farming year. Start the server, then via RCON:

```bash
rcon-cli ... "sereneseasons setseason winter"
rcon-cli ... "sereneseasons setsubseason 3"   # sub-season 3 = last sub-season of winter
```

Verify: `sereneseasons season` should read winter, near end. Shut down.

*(If the `/sereneseasons` command does not resolve over RCON, apply the season via the in-game command on first operator join before the whitelist opens.)*

### (d) Place OPAC server claim over the spawn hub

After the market/spawn hub is built (this is a pre-launch world-building step, not a code step):

```bash
rcon-cli ... "opac admin claim <x1> <z1> <x2> <z2>"
```

**NEEDS-CAPTAIN** — exact chunk extent depends on the market square footprint, which isn't built yet. Record the claimed chunk coordinates in this checklist once set.

Confirm `spawn-protection = 0` is set in `server.properties` at this point — OPAC claim replaces vanilla spawn protection.

### (e) Set up the spawn area

Per `quests.md` §First-Session Walkthrough, the spawn area requires:

- **Fishing dock** — functional fishing spot with open-sky water, within ~10 blocks of the market hub
- **Small Ships cog or boat** at the dock, usable day one
- **Hearthfolk market villager** already trading (no player action to spawn it; ensure census runs and the village record is established)
- **Cooking pot** in or immediately adjacent to the market building, usable by anyone
- **Spawn chest** containing: vanilla fishing rod × 1, Aquaculture iron hook × 1, small amount of food (FD bread or fish), quest book link (or auto-open via FTBQuests config)
- **Signs** pointing to: fishing dock, market, quest book — nothing else

Place these before opening the whitelist.

### (f) Verify readiness

Run the launch checklist (§7) before opening the whitelist.

---

## 7. Launch Checklist

Run each item after the world is generated and the spawn area is set up. All checks via RCON unless noted.

### RCON smoke

```bash
RCON="rcon-cli --port <rcon-port> --password <rcon-password>"
$RCON list
# Expected: "There are 0 of a max of <N> players online"

$RCON datapack list
# Expected: all five datapacks enabled:
#   file/newhaven-fishing-v1
#   file/newhaven-crops-v1
#   file/newhaven-cooking-v1
#   file/newhaven-loot-firewall-v1
#   file/zz_new_haven_still_life_tuning

$RCON time query daytime
# Measure delta over ~30 seconds: day should tick at ~8 t/s (25-min day)
# Matching notes/config-verify-daynight.md evidence

$RCON time query gametime
# World time advancing confirms the server is running
```

### Spawn and world

- [ ] Server reaches `Done (NNs)!` in logs — no ModLoadingException
- [ ] Spawn area generated (not at world origin — Lane 01 chose spawn on a good coast)
- [ ] Fishing dock has water with open sky above
- [ ] Small Ships cog / boat present at dock

### Hearthfolk economy

- [ ] Hearthfolk market villager is present and trading — right-click shows trade offers
- [ ] Trade offers include at least one fish buy and one dish sell row (Hearthfolk butcher stock tables confirmed in `hearthfolk/src/main/resources/data/hearthfolk/stock_tables/`)
- [ ] Cooking pot is accessible in the market building

### Quest book

- [ ] FTBQuests is loaded — `datapack list` shows it or quest book opens in-game
- [ ] `open_book_on_new_player = true` is confirmed in config
- [ ] Fishing chapter is the default view on first join
- [ ] First Cast quest is visible with no prerequisite

### Loot firewall

```bash
$RCON give @s minecraft:cod
# Then confirm cod is NOT present in vanilla structure chest loot
# (LootFirewallModifier strips #newhaven:loot_firewall items from all tables)
```

The foodeffects mod's `LootFirewallModifier` strips items tagged `#newhaven:loot_firewall` from every loot roll. Spot-check: open a vanilla chest in a generated structure and confirm no chef fish (tuna, arapaima, etc.) are present.

### Day/night cycle

- [ ] Day runs 25 minutes, night runs 5 minutes (RCON-verified in lane-config-verify, `notes/config-verify-daynight.md`)
- [ ] Sleeping does not skip the night — No Night Skip is loaded and authoritative

### Custom mods

- [ ] GoodDog jars are the merged-main builds (not the 2026-07-06 boot-smoke builds)
- [ ] Hearthfolk jars are the merged-main builds
- [ ] All five custom mod jars (`gooddog`, `hearthfolk`, `tempo`, `sleepatdusk`, `foodeffects`) appear in the server mod list

### Cross-reference

For the full boot smoke command and evidence baseline, see `notes/pack-boot-smoke.md` §3.

---

## 8. Post-Launch Gates

Items that cannot be verified before first session because they require live players, final captain decisions, or follow-on lane deliverables.

### NEEDS-CAPTAIN before opening to players

| Item | Status | Reference |
|------|--------|-----------|
| Exact per-player OPAC claim count | Recommended 144 chunks/player; confirm or adjust | `NEEDS-CAPTAIN.md` §Lane 06 Economy Config |
| Spawn/market hub server-claim extent | After hub is built, claim the chunk set | `NEEDS-CAPTAIN.md` §Lane 06 Economy Config |
| Plasmo Voice UDP transport | Cannot smoke-test over Cloudflare Tunnel; rule: stand up relay, accept LAN-only, or cut | `NEEDS-CAPTAIN.md` §Lane 06 Economy Config |
| Stardew Fishing removal | Confirm jar is not in `server/pack/mods/` | `notes/pack-boot-smoke.md` §5 |
| Worldgen overlay in world datapacks | Copy `zz_new_haven_still_life_tuning` into the world's `datapacks/` before first launch (Still Life + Lithosphere already wired into `compose.yml`) | `scripts/apply-final-worldgen.py` |
| gooddog/hearthfolk rebuilt from main | Boot smoke used 2026-07-06 jars; rebuild before a real pack ships | `notes/pack-boot-smoke.md` §5 |
| SleepAtDusk kinds on/off | All per-kind flags default false; decide which kinds to enable | `sleepatdusk/NEEDS-CAPTAIN.md` |

### Post-launch (first session or after)

| Item | When | Reference |
|------|------|-----------|
| Plasmo Voice UDP smoke | After Cloudflare tunnel decision resolved | config.md §Multiplayer economy |
| Settlement spacing flyaround §9.1 | After captain feel pass on the locked seed world — may nudge the 56/14 / 80/20 numbers in `newhaven-spacing-v1/` | `workstreams.md` §05, `STRUCTURES_SPEC.md` §9.1 |
| Client-side profile assembly | Recommended client settings authored in [CLIENT_SETTINGS.md](docs/specs/CLIENT_SETTINGS.md); Lane 10 assembles the client pack from it + `modlist.md` Side = Client rows | `CLIENT_SETTINGS.md`, `workstreams.md` §09 |
| Serene Seasons biome-mapping pass for Still Life | After final seed and biome set are locked (Lane 01) | config.md §Biomes & seasons |
| Steam 'n' Rails live route test | Before quest Full Steam Ahead ships | `workstreams.md` §04 |
| Create config dump + stress-nudge | After booted server writes generated configs | `notes/create-smoke-2026-07-12.md` |
| Structure density datapack | After final seed confirmed; build `newhaven-structure-density-v1/` | config.md §Structure density |
| Candidate mod keep/cut resolutions | After SURVIVAL_SPEC §6 captain feel pass | `workstreams.md` §11 |
| FTBQuests `.snbt` chapter files | Build step (19 MVP quests, `quests.md` is the design input) | `quests.md` §FTBQuests Structure Notes |
| The Deep Catalog quest content | After Lane 01 final seed + Lane 05 structure spacing lock | `quests.md` §Ocean — The Deep Catalog |
