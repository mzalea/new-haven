# Hearthfolk — behavior detail pass (2026-07-10)

Fleshes out the locked roster (docs/specs/HEARTHFOLK_SPEC.md §4–§5, roster ruling
`notes/hearthfolk-roster-2026-07-10.md`) one level deeper: full-day
choreography, the generic job-site beat as a buildable data spec, per-role
behavior sheets with exact particle/sound/held-item IDs, and first-draft
datapack stock tables. Spec stays the authority; when a lane implements a
role, promote the relevant sheet into the spec section and keep one copy.

All prices, stock counts, and intervals are **§8.2-style placeholders** —
tune on a live village, same as `FisherStock.TABLE`.

---

## 1. The village day (band choreography)

Bands are `DayClock.Band` (vanilla ticks; Better Days day-length override is
disabled): DAWN 0–2000, MORNING 2000–6000, MIDDAY 6000–9000, AFTERNOON
9000–11000, DUSK 11000–13000, NIGHT 13000–24000.

| Band | Farmer | Fisher | Butcher | Shepherd | Lumberjack | Herbalist | Tinker | Cartographer | Millwright* | Ambient/Nitwit |
|---|---|---|---|---|---|---|---|---|---|---|
| DAWN | walk to fields | walk to fishing spot | market walk (dock/fields) | barn→pen commute | walk to grove edge | berry round | commute to smithing POI | job-site commute | walk to mill | wander out |
| MORNING | tend/harvest | cast cycle at spot | hearth loop (smoker) | shear + tend flock | planting round / fell trip | brew loop | anvil beat | survey idle (waterside) | mill circuit | work-watch / waterside idle |
| MIDDAY | deposit trip | fish on | meal display at meeting point | deposit trip | trip return, deposit | deposit trip | deposit trip | job-site beat | station-master idle | waterside idle |
| AFTERNOON | tend/harvest | fish on | hearth loop | tend flock | planting round | brew loop | anvil beat | job-site beat | mill circuit | work-watch |
| DUSK | vanilla MEET | deposit catch → MEET | MEET | pen→barn → MEET | MEET | MEET | MEET | MEET | MEET | MEET (fireside-first in winter) |
| NIGHT | REST | REST | REST | REST | REST | REST | REST | REST | REST | REST |

\* Millwright stays a gated candidate (Lane 04). Winter compresses MORNING/
AFTERNOON work bands and inserts the shared fireside idle (§5).

The table is the payoff shot: at dawn the whole village *disperses with
purpose*, at dusk it converges. Any player standing at the bell for one day
cycle should be able to point at each villager and say what their job is.

## 1b. Environment contract (pragmatism rule — applies to every beat)

The only world features a village guarantees are what the POI system
guarantees: each professioned villager has a claimed job-site block and a
bed. **Everything else — docks, pens, fences, bells, water, berry bushes,
nearby trees — is a maybe.** Every beat below therefore specifies three
things, and a beat that doesn't is under-specified:

1. **Qualifying predicate** — a block/entity test the behavior runs itself
   (never "the dock", always "solid block adjacent to water ≥2 deep,
   planks preferred").
2. **Fallback chain** — what it does when the predicate finds nothing,
   ending at the generic job-site beat (§2) at the villager's own POI.
3. **Clean skip** — if even the fallback is impossible, the beat skips this
   band without erroring, re-tests next day (daily revalidation), and the
   villager still MEETs/RESTs. Village layout must never break a villager.

Consequence for the economy: production that depends on a missing feature is
honestly zero (no water → no catch; no crops → no harvest — same shape as
the planted-crop ruling). The village a player builds features *into* gets
visibly better — that's the design, not a failure mode.

## 2. Generic job-site beat (the ambient floor)

One behavior implementation + one data row per profession. Applies to every
professioned villager that has no working role; working roles override it.

**Lifecycle** (WORK-activity behavior, same slot FarmWork occupies):

1. MORNING start: walk-target the villager's claimed job-site POI (vanilla
   memory `JOB_SITE`, already maintained — zero scanning).
2. At the block: face it, then loop — `swing(MAIN_HAND)` every 60–100 ticks,
   emit the row's particle at the block face every 2–3 swings, play the row's
   sound (positional, at the POI) on the row's interval with ±25% jitter so
   two smiths don't clang in phase.
3. Hold the row's `held_item` for the whole band (equipment sync; restore
   empty hand outside WORK).
4. Winter (via the §5 season-override data): replace one work band with the
   shared fireside idle. Dusk: release to vanilla MEET.

**Data row** (`data/hearthfolk/ambient_beats/<profession>.json`):

```json
{
  "profession": "minecraft:librarian",
  "particle": "minecraft:enchant",
  "sound": "minecraft:item.book.page_turn",
  "sound_interval_ticks": 160,
  "held_item": "minecraft:book",
  "extra": null
}
```

`extra` is an optional enum hook reserved for beats that ever need more than
swing+particle+sound. **No launch values — sitting is cut from the MVP**
(captain 2026-07-10): all beats are standing beats; the librarian stands at
the lectern with the page-turn sound, which reads the same from 20 blocks.

**Launch rows** (professions not carried/absorbed by a working role):

| Profession | Particle | Sound | Held item | Notes |
|---|---|---|---|---|
| Librarian | `enchant` | `item.book.page_turn` | `minecraft:book` | stands at the lectern, book in hand — the Scholar's salvaged reading beat |
| Mason | `crit` | `block.grindstone.use` | `minecraft:brick` | Holds until/unless Millwright lands and takes the skin |
| (fallback row) | `smoke` | `block.furnace.fire_crackle` | — | Any profession without a row (incl. modded professions from structure mods) gets furnace-crackle generic — no villager is ever inert |

Absorbed professions don't get rows — RoleInstaller maps Leatherworker →
Shepherd and Weaponsmith/Armorer → Tinker, so those villagers run the real
role.

**At-leisure (Nitwit)** — the no-job-block case, all reuse:

1. **Waterside idle** — predicate chain, best first: (a) standing spot on a
   block within 3 blocks of surface water — reads as loitering at the dock
   or shore where one exists; (b) a spot within ~8 blocks of the village's
   meeting point or bell; (c) none found → work-watch instead. Stand, hold
   nothing, look at the water if present else at the nearest villager.
   (Sitting is cut from the MVP — captain 2026-07-10; no seat entity
   exists. A standing waterside loiter reads nearly as well and costs
   nothing.)
2. **Work watcher** — query the village registry for a villager currently in
   a WORK beat, walk to within ~6 blocks, stand, `LookTarget` at them.
   Re-pick every band. No working villager right now → wander near the
   meeting point (vanilla stroll). Watching makes *both* parties read alive.
3. **Fireside-first** — in winter, first to the fire idle (heat-seek reused),
   last to leave; no campfire/fire POI in the village → ordinary indoor
   idle, no error. Outside winter, weight waterside-idle > work-watch 60/40
   when a spot qualifies, else 100% work-watch.

**Unemployed stays untouched** — vanilla job-block acquisition IS the
behavior; a custom idle would fight profession pickup. Zero code.

## 3. Working-role behavior sheets

Shared beats every sheet assumes: `DepositToStores` (the Farmer's deposit
commute — walk to the village center/claimed container point, brief stand,
poof), winter fireside idle, dusk MEET / night REST from vanilla schedule.
The honesty rule from the 2026-07-10 farming ruling applies to every
producer: awake theater banks what was *actually* produced; asleep formula is
gated on surveyed real capacity.

### 3.1 Farmer (built — gap-fill only)

- **Held-item honesty** (free): carry `minecraft:wheat` (or the dominant
  harvested crop of the day) during the deposit walk — the walk narrates the
  harvest to anyone who missed it.
- **Composter idle**: already specced; keep as the between-bands filler.

### 3.2 Fisher (half-built — gap-fill only)

- **Catch reveal** (one equipment swap): on the catch moment, hold the rolled
  fish item for ~30 ticks before it goes to inventory — sells the "rare catch
  everyone reacts to" fantasy from vision.md.
- **No-water case (must be built, not assumed away):** `LocateFishingSpot`'s
  predicate is "solid block adjacent to water ≥2 deep within the leash" —
  planks *preferred*, never required, so docks are emergent, not assumed.
  If **no water at all** qualifies (inland village), the Fisher degrades to
  the generic job-site beat at his barrel POI, catch production is honestly
  zero, and the spot search re-runs on daily revalidation (a player digging
  a 2-deep pool upgrades him for real). GameTest the no-water village.
- Everything else is specced (§4.2.2); bobber mixin remains the open spike,
  v1 ships particle/sound stagecraft.

### 3.3 Butcher

The first stores-consuming producer: `dishYield = min(rawAvailable, cookCap ×
seasonMult)`; no raw input → no dishes.

| Beat | Band | Primitives |
|---|---|---|
| `MarketWalk` | DAWN | Walk-target the Fisher's `FISHING_SPOT` or the Farmer's field centroid (whichever villager exists; alternate days if both; **neither exists → walk to the meeting point; no meeting point → skip the beat**, start HearthLoop early). Stand 100 ticks, one swing, walk home. Pure flavor in v1; becomes barter theater when v2 barter lands. |
| `HearthLoop` | MORNING + AFTERNOON | Stand at smoker POI. Swing every ~80 ticks; `minecraft:campfire_cosy_smoke` above the smoker every 2 swings; `minecraft:block.smoker.smoke` sound interval ~120 ticks. Held item alternates on a ~400-tick cycle: raw in (`minecraft:cod` / `minecraft:beef` — pick from what stores actually hold, honesty in the hand) → cooked out (the dish the ledger just credited). |
| `MealDisplay` | MIDDAY | Carry the most recently produced dish item to the meeting point and hold it (no meeting point → display beside his own smoker; no dish produced yet → skip). Pull, never push — displayed, not offered. |
| `DepositToStores` | MIDDAY (after display) | shared |

Failure cases: no smoker POI claimed → falls back to ambient furnace row (he
still reads as a butcher); stores empty of raw input → skip HearthLoop swings
that band, MarketWalk still runs (he "goes looking") — the village visibly
runs out of food inputs, which is the economy being legible.

### 3.4 Shepherd

"Pen" is a predicate, not an assumption: try to detect a fence-enclosed
region around the job site (detected once, cached, revalidated daily —
fishing-spot pattern); **no fence loop found → the flock is simply "animals
within the leash radius"** and all flock work uses that scan instead. The
**population cap is load-bearing either way** (roster ruling) and is
enforced on the flock count, pen or no pen: never breed above cap; ledger
must show feed surplus. **No animals within the leash at all → ShearFlock
and TendFlock skip cleanly and the Shepherd runs the generic job-site beat
at his loom** — production honestly zero until animals exist (a player
walking two sheep into the village turns him on for real).

| Beat | Band | Primitives |
|---|---|---|
| `PenCommute` | DAWN / DUSK | Walk barn (bed/job POI) → pen centroid, reverse at dusk. Brackets the day with road-visible motion. |
| `ShearFlock` | MORNING | Nearest `Shearable`-and-ready sheep in pen → walk, swing, `minecraft:poof`, `minecraft:entity.sheep.shear`, sheep actually sheared, wool to inventory. One sheep per ~600 ticks. |
| `TendFlock` | MORNING + AFTERNOON | Stand among animals, hold `minecraft:wheat`. Breeding: only in spring bands (§5), only under cap, only with ledger feed surplus — feed two adults (real vanilla breeding), decrement feed from stores. Lane 07 animals join the flock scan by entity tag (data, not code). |
| `DepositToStores` | MIDDAY | shared — carry `minecraft:white_wool` on the walk |

### 3.5 Lumberjack (specced §4.3 — gap-fill only)

- **Axe out, log home** (one held-item swap at trip midpoint): carry
  `minecraft:iron_axe` on the outbound leg, a log item on the return —
  narrates the whole trip to anyone who only sees the return.
- One tree per trip, real DT fell + replant, already specced.
- **No fellable tree within the leash** (plains/desert village): fell trips
  skip, planting rounds still run where saplings can go (that IS the
  recovery path — he plants his own future stock); nowhere plantable either
  → job-site beat at the fletching table, wood production honestly zero.

### 3.6 Herbalist

| Beat | Band | Primitives |
|---|---|---|
| `BerryRounds` | DAWN | Perimeter walk (Lumberjack's planting-round logic) targeting **regrowing targets only**: sweet-berry bushes at age ≥2 → swing, `minecraft:happy_villager`, berries actually picked (bush drops to age 1, honest, regrows). Flower stops: walk + poof, nothing taken — the world is never stripped. 3–5 stops per round; **zero qualifying flora → skip the round** (gather production honestly zero), brew loop still runs from stored stock. |
| `BrewLoop` | MORNING + AFTERNOON | Stand at brewing-stand POI. `minecraft:bubble` + occasional `minecraft:witch` particles; `minecraft:block.brewing_stand.brew` every ~200 ticks; hold `minecraft:glass_bottle`, swap to `minecraft:potion` (water-bottle NBT is fine visually) for the band's last quarter. One batch per work band credited to stores; capacity surveyed from flora in village radius (§3.5 pattern). |
| `DepositToStores` | MIDDAY | shared |

Sells convenience only (night vision, water breathing — the diving comfort
line from modlist.md); never combat power (Law 5).

### 3.7 Tinker

| Beat | Band | Primitives |
|---|---|---|
| `AnvilBeat` | MORNING + AFTERNOON | Stand at smithing POI. Swing every ~70 ticks; `minecraft:crit` sparks at the anvil face; alternate `minecraft:block.anvil.use` (interval ~160 ticks, ±25% jitter) with rare `block.anvil.land`. The clang carries 20+ blocks and IS the beat. |
| `ToolDisplay` | all WORK bands | Hold the tool "being worked," rotating through a small display list (`iron_pickaxe`, `iron_axe`, `iron_shovel`, `shears`) every ~1200 ticks. |
| `DepositToStores` | MIDDAY | shared |

Repair-by-trade stays watch-scoped: if durability math × offer-rebuild fights
back, v1 Tinker is stock table + clang, and that earns the slot.

### 3.8 Cartographer

| Beat | Band | Primitives |
|---|---|---|
| `SurveyIdle` | MORNING | Predicate chain: (a) waterside standing spot (Fisher's spot predicate, no depth gate); (b) else highest walkable claimed-POI block in the village; (c) else skip — job-site beat at the cartography table covers the band. Hold `minecraft:map`; LookTarget the horizon (a far look-at point at eye height). |
| ambient job-site beat | AFTERNOON | cartography-table row: `minecraft:crit` sparse, `minecraft:ui.cartography_table.take_result`, held `minecraft:map` |

Chart offers built at interact time with vanilla exploration-map machinery
(structure locate + map decoration), cached per village so locate cost stays
bounded. Watch item: `/locate` cost vs the pack's widened structure spacing.

### 3.9 Millwright (gated — do not build before Lane 04 pass)

Beats sketch only: mill walk circuit + crank swing + Create millstone
particles/sound; station-master idle at a rail station if present. Guardrail
stands: no village economy number may depend on the mill.

## 4. Stock tables & buy lists — datapack draft

Schema (`data/hearthfolk/stock_tables/<role>.json`) — supersedes the
hardcoded `StockTable` entries once the data-driven ruling (§3.2) is
implemented; the Java `StockTable.Entry(item, price, stock, ?)` shape maps
1:1 onto `sells` rows:

```json
{
  "role": "butcher",
  "sells": [
    { "item": "farmersdelight:fish_stew", "price": 4, "restock_per_day": 2 }
  ],
  "buys": [
    { "item": "minecraft:cod", "price_each": 1, "daily_cap": 16 }
  ],
  "season_mult": { "winter": 0.8 }
}
```

Buy faucets remain treasury-funded and daily-capped at the ledger (§3.5);
`daily_cap` here is the per-item theming cap inside that budget.

Draft tables (all numbers placeholders; FD item IDs to be verified against
the pack's installed FD version when the Butcher lane fires):

| Role | Sells (draft) | Buys (draft) |
|---|---|---|
| Farmer | bread, produce per FarmPlan (built) | crops — live v1 faucet |
| Fisher | `FisherStock.TABLE` as-is + tackle candidate (`aquaculture:iron_fishing_rod`, worm bait) — decide at data-driven cutover | — |
| Butcher | mid-tier FD dishes cooked from real stores input: `farmersdelight:fish_stew`, `baked_cod_stew`, `grilled_salmon`, `barbecue_stick`, `bacon_and_eggs`, `mutton_wrap` — mid-tier ONLY; signature buff-dishes stay player territory (TABLE_SPEC §3) | raw meats AND fish — **the headline faucet**: `minecraft:cod/salmon/beef/porkchop/mutton/chicken` + Aquaculture raw fish by tag `#aquaculture:fish`? (verify tag exists; else enumerate from catch matrix) |
| Shepherd | `minecraft:white_wool` (+ dyed from flock colors), `minecraft:leather`, modest `minecraft:mutton` (feeds the Butcher's conversion later) | `minecraft:wheat` as feed — small, low priority |
| Lumberjack | logs/planks of local DT species | — |
| Herbalist | night-vision + water-breathing potions, `minecraft:sweet_berries`, glow-berry candidate | — |
| Tinker | iron-tier tools: `iron_pickaxe/axe/shovel/hoe`, `shears`, `flint_and_steel` — never beats player effort or enchanting | modest `minecraft:coal`/`raw_iron` — keep tiny or skip |
| Cartographer | sea charts by distance tier (near wreck / far monument / island set) — chart target list is data | — |

Buy-list doctrine (spec §5): producers don't buy their own product; services
don't buy at all; too many faucets dilute the read of who-buys-what.

## 5. Seasonal override matrix (consolidated)

All via season-override data rows, not new code. Serene Seasons through
`SeasonBridge` (null/unknown → SPRING).

Schema (`data/hearthfolk/season_overrides/<role>.json`, loaded on server
start and `/reload` like the stock tables; parsed by `SeasonOverrideCodec`,
read via `SeasonOverrides`). A file states only its exceptions — an absent
season means no idle bands and 100%:

```json
{
  "role": "fisher",
  "seasons": {
    "winter": { "idle_bands": ["dawn", "midday"], "work_mult_percent": 80 }
  }
}
```

- `idle_bands` — lowercase `DayClock.Band` names the role sits out that
  season (schedule overrides: the Fisher's shorter winter hours). Role logic
  asks `SeasonOverrides.idles(role, season, band)`.
- `work_mult_percent` — positive integer production multiplier (the
  Butcher's autumn 120 / winter 80 cook mult). Role logic asks
  `SeasonOverrides.workMultPercent(role, season)`; 100 = no override.
- Malformed rows/bands/mults are logged and skipped, the rest of the file
  survives; a role with no file runs flat with one logged warning.
- New seasonal rows for the matrix below are data files plus a
  `SeasonOverrides` read in the role's plan — not a mod rebuild. Shipped so
  far: `fisher.json` (winter idle bands), `butcher.json` (cook mult),
  `herbalist.json` (spring brew mult). The Lumberjack/Shepherd winter rows
  stay in their plan code: their seasonal behavior is action ordering and
  cooldown halving, which this shape deliberately does not express.
- Distinct from the stock-table `season_mult` field, which is reserved for
  seasonal *stock/economy* skew and stays dormant until something applies it.

| Role | Spring | Summer | Autumn | Winter |
|---|---|---|---|---|
| Farmer | replant priority (incl. post-frost-kill, from held seed stock — ruling §1) | normal | harvest rush: longer bands, extra deposit trip | fireside; no field work; sells stored |
| Fisher | normal | normal ×1.0–1.1 | longer hours ×1.2 | **fishes anyway** — shorter hours, midday fire warm-up, stock skews cooked |
| Butcher | normal | normal | glut cooking: longer hearth hours | hearth IS the fire; cooks larder down all winter |
| Shepherd | breeding priority (cap-gated) | shearing steady | shearing rush | shelter at barn; no breeding; sells stored wool/leather |
| Lumberjack | planting priority | normal | normal | no fell trips; fireside |
| Herbalist | flora peak — richest rounds | normal | normal | no rounds; brews stored stock |
| Tinker | normal | normal | normal | fireside midday band; anvil in the short bands (clang over snow is the shot) |
| Cartographer | normal | normal | normal | survey idle moves indoors → job-site beat only |
| Ambient/Nitwit | normal | normal | normal | fireside-first, last to leave |

Autumn village-wide read: everyone works longer and deposits more — the
village visibly preparing. Winter read: fires, short days, the Butcher and
Fisher carrying the season.

## 6. Watch items

- FD item-ID verification against installed FD version at Butcher-lane time;
  Aquaculture raw-fish tag existence for the buy list.
- Sound-event IDs above are 1.21.1 names — verify `block.smoker.smoke` and
  `ui.cartography_table.take_result` exist at implementation (fallbacks:
  campfire crackle, `ui.loom.take_result`).
- Work-watcher target query needs the registry to know who's mid-beat — small
  addition to `TheaterDriver` state.
- Every fallback chain above needs its no-feature GameTest (no water, no
  fence, no flock, no flora, no meeting point) — the environment contract
  (§1b) is only real if the degraded cases are tested, not assumed.
- Generic-beat sound jitter is per-villager seeded so a two-smith village
  doesn't phase-lock.
