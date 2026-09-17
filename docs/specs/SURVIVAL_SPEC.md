# Survival Pressure — Mod Container (v0.1)

> **Frozen design reference.** A design-era spec the mods were built from, not current-state documentation. Where this and the code disagree, the code wins.

> Edit changelog: Agents making substantive edits should add a timestamped note here.
> 2026-07-06: Expanded rough survival notes into a merge-ready mod container for Lane 11.
> 2026-07-06: Reframed Epic Fight as a curated opt-in fight-mode experiment instead of a default launch cut.
> 2026-07-06: Elevated Dynamic Trees as the survival lane's living-world foundation and added relevant worldgen context.
> 2026-07-06: Added day length as a Lane 11 survival pacing lever, with Better Days compatibility still shared with Lane 03.
> 2026-07-06: Folded spike-brief outcomes back in (briefs in notes/survival/): day-length and night-pressure decisions, no-stamina-mod decision, grave-mod correction, cut candidates with no NeoForge 1.21.1 path.
> 2026-07-12: Added §6 Feel-Test Plan (priority order + per-candidate test cards + Cloth Config cross-lane note) off the pack-candidates boot pass; renumbered the pack-level Smoke Test Checklist to §7. Authors no decisions.

This is the holding container for New Haven's harder survival ideas: living
forests, day length, food pressure, night pressure, death recovery, gliding,
archaeology, and combat feel. It is **not** a locked launch mod list. It collects
mods we already carry in other containers, the decisions made for Lane 11 (§5),
and the candidates still being tested, so the set can be merged cleanly later.

Owns lane 11 (Survival Pressure). Touches lane 03 (food value), lane 04 (travel
hierarchy), lane 05 (structures/PvE loot), lane 08 (optional onboarding), and lane
10 (client/server packaging).

**Pack fit:** survival pressure should mean **preparedness**, not hardcore. Food,
shelter, death recovery, and night travel can matter more, but fishing, cooking,
building, and sailing must stay casual and cozy.

---

## 1. Container Rule

Nothing here graduates into the main pack unless it passes three gates:

1. **Cozy gate:** does not turn New Haven into a combat/difficulty pack.
2. **Loop gate:** reinforces fishing, cooking, settlement, or travel instead of
   replacing them.
3. **Server gate:** boots cleanly on NeoForge 1.21.1 dedicated server with clear
   client/server sides.

Default outcome for risky combat or travel creep is **Defer**.

---

## 2. Mods Already In Other Containers

These are already present in `modlist.md` or another lane. Lane 11 does not own
them, but survival decisions depend on them.

| Mod | Current owner | Survival role | Merge note |
|-----|---------------|---------------|------------|
| Farmer's Delight | Lane 03 Cooking & Seasons | Baseline food value, saturation, meal prep | Meal-effect tuning (§5.3) must make FD meals better, not mandatory |
| Ocean's Delight | Lane 02 / Lane 03 | Fish-to-meal bridge | Keeps harshness fair because fishing remains year-round food |
| Serene Seasons | Lane 03 Cooking & Seasons | Seasonal pressure, harsh winter | Winter already supplies the main survival arc |
| No Night Skip | Lane 03 Cooking & Seasons | Nights retain time pressure | Good fit if nights are tense but not oppressive |
| Better Days | Lane 03 / Lane 11 | Day-length lever: travel budget, workday rhythm, night pressure | Lane 03 owns season compatibility; Lane 11 owns pacing target |
| AppleSkin | Lane 09 Client Performance / UX | Hunger/saturation visibility | Load-bearing for §5.3: saturation visibility is the entire UI of the food system |
| Still Life + Lithosphere | Lane 01 Worldgen & Seed | Terrain as survival pressure: mountains, coasts, distance, caves, climate-readable regions | Do not add survival mods that flatten the need to read terrain |
| New Haven worldgen overlay | Lane 01 Worldgen & Seed | Final continent/island/climate tuning for the launch seed | Survival tuning must respect the frozen final seed/biome map |
| Dynamic Trees | Lane 01 Worldgen & Seed | **Staple survival foundation:** living forests, growth, spread, whole-tree felling | Bread-and-butter world feel; owns forest recovery outright (§2.1) |
| Dynamic Trees Plus | Lane 01 Worldgen & Seed | Dynamic cacti/mushrooms | Same compatibility check as Dynamic Trees |
| Distant Horizons | Lane 09 Client Performance / Lane 01 | Scale and exposure: players can see voyages, mountains, coasts, and weather coming | Survival pressure should use distance/terrain, not teleport friction |
| Realistic Bees | World & Time | Light wilderness consequence | Already adds small natural danger without becoming combat content |
| YUNG's Better Dungeons | Lane 05 Structures & Loot | PvE destination pressure | Keep as destination content, not constant overworld pressure |
| YUNG's Better Mineshafts | Lane 05 Structures & Loot | Cave/delve pressure | Coordinate loot and danger with Lane 05 |
| YUNG's Better Strongholds | Lane 05 Structures & Loot | Late-game destination pressure | No Lane 11 ownership |
| YUNG's Better Witch Huts | Lane 05 Structures & Loot | Small hostile landmark | Tune through structure density/loot lane if needed |
| YUNG's Better Jungle Temples | Lane 05 Structures & Loot | Exploration hazard | Tune through Lane 05 |
| YUNG's Better Ocean Monuments | Lane 02 / Lane 05 | Chosen ocean danger | Must not make ordinary sailing hostile |
| Spelunkery | Lane 05 Structures & Loot | Cave tools and depth feel | Good survival flavor if it supports exploration over grind |
| Friends & Foes | Lane 05 Structures & Loot | Ambient mobs and light hostility | Keep as world texture, not difficulty escalation |
| Aileron | QoL / Travel | No-firework elytra policy | Glider candidates must fit beside this, not undo it |
| Elytra Slot | QoL / Travel | Keeps elytra usable without armor tradeoff | Retained because Aileron handles propulsion limits |
| GraveStone (henkelmax) | QoL / Combat & Death | Death recovery safety net | Universal Graves is Fabric-only; GraveStone `neoforge-1.21.1-1.0.37` is the decided replacement — grave at death point, owner-only protection on, no expiry. No float-to-surface; recovery is dive-to-grave + Xaero waypoint (§5.4) |
| Vein Mining | QoL / Combat & Death | Enchantment pressure and mining convenience | Easy Magic owns enchanting friction; no alternative acquisition system planned |
| Comforts | QoL / Comfort & Utility | Sleeping bags/hammocks, expedition comfort | Fits survival-prep fantasy without forcing progression |
| Easy Magic | QoL / Comfort & Utility | Easier enchanting table re-rolls | Existing soft fix for enchanting friction |
| Wearable Lanterns | Atmosphere / World Feel | Safer night/cave travel | Good cozy-survival tool; no extra ownership needed |

---

### 2.1 Living-World Foundation

Dynamic Trees is not a side candidate for this lane. It is part of the pack's core
survival texture: forests grow, spread, fall, and recover in a way vanilla trees do
not. Lane 11 should treat it as the baseline and judge every forest/regrowth idea
against it.

Rules:

- Prefer Dynamic Trees behavior over adding another overlapping tree/regrowth system.
- Dynamic Trees alone owns forest recovery: no standalone regrowth mod exists for
  NeoForge 1.21.1 (see cut list in §3), and none should be sought.
- Fire/charcoal loops must not grief Dynamic Trees forests or player builds.
- Forestry pressure should feel like living wilderness, not resource chores.
- Optional biome add-backs need Dynamic Trees support or a clear reason to tolerate
  vanilla-tree pockets.

Relevant worldgen survival shape:

| Worldgen piece | Survival pressure it already provides |
|----------------|----------------------------------------|
| Still Life + Lithosphere | Real distance, ridges, coasts, caves, exposed travel, biome mood, climate-readable terrain |
| New Haven worldgen overlay | Tuned continent scale, island density, and launch-region climate |
| Dynamic Trees stack | Living forests, meaningful woodcutting, settlement memory |
| Serene Seasons | Seasonal pressure and winter scarcity |
| Distant Horizons | The world reads as large enough that preparation matters |
| Spelunkery | Cave survival tools and underground texture |

---

## 3. Lane 11 Candidate Mods

Every candidate has been verified against NeoForge 1.21.1 availability
(triage: `notes/survival/00-mod-verification.md`). Mods with no viable build are
cut below, not carried as candidates.

| Mod | State | Why it is here | Risk | Dependencies / links |
|-----|-------|----------------|------|----------------------|
| Better Respawn | Shelved (verified: 1.21.1, server-only, maintained) | Sea-of-Thieves-style recovery fantasy | Would delete the sail-back — the only death consequence left once graves + waypoints work | Reopen only on the "boatless slog": die mid-ocean, 15+ min swim racing grave expiry |
| Natural Charcoal | Candidate (verified: 1.21.1, server-side, tiny) | Wildfire leaves useful charcoal; natural consequence/reward | Fire spread can grief builds or forests | Pair only with safe fire settings and Dynamic Trees checks |
| Gliders | Candidate (verified: Gliders, Hang Glider, and Paragliders all have 1.21.1 builds) | Low-tech movement that may feel better than elytra | Can displace ships, rail, and terrain travel; **Paragliders bundles a stamina wheel that would undo the no-stamina decision (§5.3)** | Must fit Aileron, Elytra Slot, and config.md travel hierarchy; blocks on Lane 04 |
| Sweety's Archaeology | Keep — datapack-gated (Lane 05 audit 2026-07-13) | Discovery flavor and world-memory loot | Loot pressure **confirmed**: dig tables drop emeralds/diamond/ores/ingots/tools/armor/food → firewall trip, but all in the mod's own tables → DATAPACK-FIXABLE via same-path override (STRUCTURES_SPEC §9.3, `notes/lane-05-sweety-archaeology-audit.md`) | Keep-with-datapack recommended (captain call); Lane 08 discovery quests unaffected |
| Epic Fight | Curated experiment (verified: maintained, but both-sided heavy overhaul — every client must install it) | Opt-in fight-mode fantasy for chosen danger: nights, caves, structures, and expeditions | Massive identity shift if always-on or mandatory; client burden applies even to players who never opt in | Only viable if ordinary play can stay vanilla-cozy by default |

Cut — no NeoForge 1.21.1 path (do not re-propose without new evidence):

- **Stamina mods** — Simple Stamina exists for 1.21.1 but is exactly the
  constant-maintenance drag this lane rejects; decision in §5.3 is no stamina mod.
- **Natural Regrowth** — the standalone mod does not exist; the only match is an
  addon hard-depending on ProtoManly's Weather (destructive storms), wrong fit
  next to Dynamic Trees.
- **Ancient Manuscripts** — abandoned at 1.20.1; Easy Magic keeps the enchanting slot.
- **3D Muskets** — it is a client resource pack, not a mod; the underlying Musket
  Mod has a 1.21.1 build but has been unmaintained since Oct 2024.

---

## 4. Dependencies From Other Containers

It is okay for this container to depend on other containers. Those dependencies
should stay owned where they already belong.

| Dependency | Owner | Why Lane 11 needs it |
|------------|-------|----------------------|
| Food value curve | TABLE_SPEC / Lane 03 | Meal effects (§5.3) only work if meals have a clear value ladder |
| Winter severity | TABLE_SPEC / Lane 03 | Existing survival arc; Lane 11 should not pile on unfairly |
| Fishing reliability | SEA_SPEC / Lane 02 | Harsh winter and food pressure are only fair if fishing remains productive |
| Day-length pacing | Lane 11 + Lane 03 | Longer days change travel, hunger, night threat, and season cadence |
| Travel hierarchy | config.md / Lane 04 / Lane 10 | Gliders must not replace ships and rail as preferred long-distance travel |
| Structure density + loot | Lane 05 | Archaeology and YUNG structures can flood progression |
| Quest onboarding | Lane 08 | Survival pressure needs optional teaching, not forced gates |
| Client/server split | Lane 09 / Lane 10 | Epic Fight, gliders, and visual/combat mods may carry client requirements |

---

## 5. Decisions and Remaining Leans

Spike briefs behind each decision live in `notes/survival/00`–`04`.

| Area | State | Outcome |
|------|-------|---------|
| Day length | **Decided** | Better Days, 25-min day / 5-min night, both sides (§5.1) |
| Night pressure | **Decided** | Vanilla Normal, no spawn changes at launch; scope-not-density escalation path (§5.2) |
| Food / stamina | **Decided** | No stamina mod; AppleSkin + Farmer's Delight effects are the system (§5.3) |
| Death recovery | **Decided** | Grave mod + Xaero death waypoint; Better Respawn shelved with reopen trigger (§5.4) |
| Gliders | Keep testing | Fits no-firework elytra fantasy; blocks on Lane 04 travel hierarchy |
| Natural Charcoal | Keep testing | Nice texture if fire safety is solved |
| Sweety's Archaeology | Keep testing | Discovery flavor fits the world-memory pillar |
| Epic Fight | Curated experiment | Worth testing only if it behaves like a mode players intentionally enter for danger; both-sided client burden weighs against it |

### 5.1 Day-Length Lever

Day length is a survival-pressure control, not just a comfort setting. It decides
how much meaningful work fits between nights: sailing distance, fishing sessions,
farm chores, building time, cave runs, and how often players face darkness.

Ownership split:

- Lane 11 owns the **feel target**: how long a day should feel for survival pacing.
- Lane 03 owns the **season interaction**: Better Days must not break Serene Seasons.
- Lane 10 owns the **launch config step**: whatever value ships must be reproducible.

Decided config (brief: `notes/survival/01-day-length.md`):

- Better Days with `speedMethod = MINUTES`, day = 25 real minutes, night = 5
  (vanilla is ~10/10). Sized so a sail-out/fish/return loop (~8+10+8 min) fits one
  day without panic, while a short 5-min night keeps darkness present without a long
  unskippable wait; the day/night cycle turns over about every ~30 real minutes.
  (Night was shortened from the original 10 to 5 by the Lane 10 config directive —
  a short night is more pleasant now that No Night Skip makes it unskippable.)
- Unskippable night is owned by **No Night Skip** (zero-config); Better Days'
  own sleep feature is turned off (`enableSleepFeature = false`) so the two don't
  fight. Do not also set `gamerule playersSleepingPercentage 101` — that is the
  fallback lever only. Sleep still heals, sets spawn, and clears phantoms; it just
  no longer skips to morning.
- Ship on server **and** clients; server config is authoritative, but modless
  clients get stuttery skies between time-sync packets.
- Never use Better Days' `SEASON` speed mode — that is the latitude/day-length
  override that conflicts with Serene Seasons.
- Serene Seasons 1.21.1 advances seasons by world dayTime delta (`day_duration =
  24000`), so stretched days count correctly: TABLE_SPEC's 24-day seasons need no
  config change. Set `progress_season_while_offline = false`.
- If pacing feels off, tune night length first; do not use day length to solve
  every pacing problem.

Smoke questions:

- Can a player sail out, fish, and return before night without feeling frantic?
- Does a builder get a satisfying outdoor work session before darkness?
- Does night still arrive often enough to make shelter, lanterns, and preparation matter?
- Does a longer day distort hunger recovery or winter timing?
- Does Serene Seasons still advance predictably?

### 5.2 Night-Pressure Lever

Night tension comes from levers the pack already has — No Night Skip, day-length
cadence, Serene Seasons winter, terrain distance, and YUNG structure/cave danger —
not from a spawn-tuning mod added on speculation
(brief: `notes/survival/02-night-pressure.md`).

- Launch posture: vanilla Normal difficulty, untouched spawn density. Measure first.
- If tuning becomes necessary, the lever is **scope, not density**: first a NeoForge
  `biome_modifier` datapack (built-in, zero mods) for per-biome tweaks; second
  In Control (verified for NeoForge 1.21.1) for rule-based control by light level,
  biome, height, and distance — "settled land safe, wilderness and depth dangerous."
  Global mob-cap mods are rejected: uniform density flattens that gradient.
- Revisit triggers: players walling in every night or abandoning outdoor building
  (too hard → soften settled areas); nights feeling like a skippable pause where
  lanterns and shelter feel pointless (too soft → biome-scoped wilderness additions).
- Wearable Lanterns stays a comfort item, never mandatory gear. Death cost stays at
  "corpse run, not progress loss" (§5.4), so Normal-difficulty deaths are right-sized.

### 5.3 Food and Stamina

No stamina mod (brief: `notes/survival/03-food-stamina.md`). Vanilla saturation is
already a hidden stamina system; the decision is to make it visible and rewarding
rather than add a meter.

- AppleSkin on server and clients — server sync is what makes saturation visible
  and is the entire UI of the system.
- Top-tier meals buy **time and resilience, not capability**: 5–10 min of
  Nourishment/Comfort per plate (~15 for a Feast Spread), full hunger + saturation
  in one item, an afternoon of work or a long sail without re-eating.
- Plain cooked fish remains fully adequate; no activity requires a buff meal and
  skipping a "proper meal" never applies a debuff.
- Simple Stamina gets a trial only if playtests show meals still feel pointless,
  limited to sprint/swim drain, with a hard cut condition.

### 5.4 Death Recovery

Grave at the death point plus Xaero's automatic death waypoint is the complete
recovery loop (brief: `notes/survival/04-death-recovery.md`).

- Grave mod: **GraveStone (henkelmax)** `neoforge-1.21.1-1.0.37`. Owner-only grave break on
  (off by default), no expiry, obituary on. No float-to-surface — recovery is dive-to-grave
  + Xaero waypoint. Corail Tombstone rejected: not on Modrinth for NeoForge 1.21.1
  (`notes/lane-11-grave-mod-swap.md`).
- Better Respawn is shelved: stacked on graves + waypoints it would delete the
  sail-back, the only remaining consequence. Reopen only on the "boatless slog" —
  die mid-ocean, boat gone, 15+ minute swim racing grave expiry — and consider
  lengthening expiry before adding the mod.
- Hard case to smoke test: night death in deep ocean with a vanilla-ish client;
  verify grave position and diveability, full item + XP capture, waypoint at the
  grave surviving relog, and full retrieval.

### 5.5 Epic Fight Guardrails

Epic Fight becomes plausible under one narrow interpretation: **fight mode is a
chosen stance for chosen danger**. The fantasy is not "New Haven is a combat pack";
it is "when you go out at night, into a cave, or into a structure, combat has teeth."

Keep conditions:

- Ordinary fishing, cooking, farming, building, shopping, and sailing still feel normal.
- Players can clearly choose when to enter/leave the combat stance.
- The mod does not force a new animation/control scheme onto every casual interaction.
- Vanilla tools/weapons remain understandable; no mandatory weapon-skill progression.
- Hostile pressure stays scoped to nights, caves, structures, depth, and expeditions.
- Dedicated server and baseline clients handle it cleanly.

Cut conditions:

- It changes the feel of all movement/interactions all the time.
- It makes early nights so punishing that outdoor settlement life collapses.
- It creates a weapon meta that overshadows food, boats, rail, shops, or structures.
- It requires a long combat onboarding chapter.
- It breaks server/client side expectations or modest-client performance.

---

## 6. Feel-Test Plan

The four "Keep testing" candidates (Gliders, Natural Charcoal, Sweety's
Archaeology, Epic Fight) all co-load and reach "Done" on the dedicated server —
the 122-jar pack-candidates boot proved it (`notes/pack-boot-candidates.md`).
Boot is not feel. This section turns that boot pass into a concrete captain
play-agenda: which candidate to test, in what order, with what to look for, and
what single observation kills each. It authors **no** decisions — every card
below surfaces the open questions the captain must answer live against the §1
gates (cozy / loop / server) and the per-mod guardrails in §5.

All four already booted clean, so none is build-blocked. The ordering below is
by **risk, cozy-gate exposure, and captain time required**, cheapest and safest
first so a bad card is cut before the expensive one is set up.

### Priority order

1. **Natural Charcoal** — smallest surface, server-side, one config knob, one
   short controlled-burn session. Lowest risk, least captain time.
2. **Sweety's Archaeology** — both-sided but additive; the only real question is
   loot pressure, answerable by inspecting a few dig sites.
3. **Epic Fight** — heavy both-sided overhaul; the biggest identity risk and the
   most captain time (it must be judged across *all* ordinary play, not one
   scene). Last of the testable three.
4. **Gliders** — **design-blocked on Lane 04 travel hierarchy** (§4, §5.3), held
   out of the pack-candidates boot by design. Do not schedule a feel pass until
   Lane 04 sets the travel hierarchy. Goes last regardless of risk.

### 6.1 Natural Charcoal — test card

- **Config step (isolate safely):** run it in a throwaway world with the mod's
  own fire settings at their most conservative preset and vanilla
  `doFireTick` left on only long enough to watch a single controlled burn.
  Set up the burn next to a Dynamic Trees stand **and** a wooden player build so
  the griefing case and the reward case are in the same frame. (Ignore the
  cosmetic `naturalcharcoal:charcoal_from_campfire_cooking` recipe-parse skip
  noted in the boot log — that is a config-verify data chore, not a feel input.)
- **Questions the pass must answer:** (a) does turning burned logs into charcoal
  read as a satisfying natural reward, or as a nuisance? (b) does fire stay
  contained — no cascade through a Dynamic Trees forest (§2.1 fire rule)? (c) is
  the loop discoverable without a tutorial?
- **Cut trigger:** one uncontrolled fire reaching a player build or cascading
  through a Dynamic Trees forest in ordinary play. That single observation fails
  the §1 cozy gate and the §2.1 "must not grief Dynamic Trees forests or player
  builds" rule — cut, or hold for a fire-safety config the config-verify lane
  can prove.

### 6.2 Sweety's Archaeology — test card

- **Config step (isolate safely):** run it against a fresh world and walk a
  handful of its dig sites, reading exactly what items its loot tables inject and
  at what frequency. Keep Lane 05 loot context in mind but do not stack other
  candidate loot mods in the same session — the item flood, if any, must be
  attributable to this mod alone. (The cosmetic `obtain_climbing_axe` advancement
  skip from the boot log is a data chore, not a feel input.)
- **Questions the pass must answer:** (a) does digging add discovery / world-memory
  flavor that reinforces exploration (§1 loop gate, §4 quest/discovery)? (b) does
  its loot flood or bypass the shop/cooking economy — does it hand out food or
  currency-grade items that undercut Lane 03 meals or Lane 06 shops? (c) do any
  tools it adds (e.g. the climbing axe) bend the travel or tool hierarchy?
- **Cut trigger:** dig-site loot regularly yields food or currency-grade items
  that undercut cooking or shops. That fails the §1 loop gate (must reinforce,
  not replace, cooking/settlement) and the §4 "structures can flood progression"
  guard — cut, or gate behind a Lane 05 loot-firewall datapack.

### 6.3 Epic Fight — test card

- **Config step (isolate safely):** hardest to isolate — it is a both-sided
  overhaul every client installs even when never opted into (§3, §5.5). Test on
  the dedicated server with a **baseline modest client** (the client-burden case)
  and run two contrasting sessions in one world: first a pure cozy session
  (fish, cook, build, sail, shop) to judge everyday feel, then a deliberate
  night / cave / structure run to judge whether chosen danger has teeth. The
  guardrails to check against are the full keep/cut lists in §5.5, not a fresh
  set.
- **Questions the pass must answer:** (a) does ordinary fishing / cooking /
  building / sailing / shopping still feel vanilla-normal with Epic Fight
  installed (§5.5 keep condition #1)? (b) can the player clearly choose to enter
  and leave the combat stance, or is a new animation / control scheme forced onto
  every casual interaction (§5.5 keep #2–#3)? (c) does a modest client stay
  smooth and the dedicated server behave (§1 server gate, §5.5 last cut)?
- **Cut trigger:** it changes the feel of all movement and interaction all the
  time — i.e. casual play no longer feels vanilla-cozy by default. That single
  observation is §5.5's first cut condition and fails the §1 cozy gate outright —
  cut. (Given the both-sided client burden even on players who never opt in, the
  bar for a keep is high; a "works but only if everyone tolerates it" result
  leans cut.)

### 6.4 Gliders — test card (blocked; do not schedule yet)

- **Blocked on Lane 04.** Gliders was deliberately held out of the pack-candidates
  boot (`notes/pack-boot-candidates.md` §1): it is design-blocked, not
  build-blocked. Do **not** run this card until Lane 04 sets the travel hierarchy
  (§4) — testing feel before the hierarchy exists would answer the wrong question.
- **Config step (isolate safely, once unblocked):** pick **Gliders or Hang
  Glider**, not Paragliders — Paragliders bundles a stamina wheel that would undo
  the no-stamina decision (§5.3). If Paragliders must be the one tested, its
  stamina wheel has to be disabled first, or it is a cut on that ground alone.
  Test alongside Aileron and Elytra Slot so the elytra policy (§2 QoL/Travel) is
  in frame.
- **Questions the pass must answer:** (a) does gliding stay a low-tech,
  situational tool rather than displacing ships and rail as preferred
  long-distance travel (§4 travel hierarchy)? (b) does the chosen glider avoid
  re-introducing any stamina meter (§5.3)? (c) does it coexist with Aileron's
  no-firework elytra policy and Elytra Slot?
- **Cut trigger:** gliding becomes the preferred way to cross distance, displacing
  ships and rail. That fails the §4 travel hierarchy and the §1 loop gate (must
  reinforce travel, not replace it) — cut, or clamp speed/range/acquisition so it
  stays situational.

### 6.5 Cross-lane dependency surfaced by the boot — Cloth Config

The pack-candidates boot found that **Fish of Thieves** (Lane 02, `verify 1.21.1`)
hard-requires `cloth_config ≥ 15.0`, which is absent from the confirmed-core
111-jar set; the boot added `cloth-config-15.0.140-neoforge.jar` to reach Done
(`notes/pack-boot-candidates.md` §1, §3). This is not a Lane 11 candidate, but
the dependency is a live cross-lane decision the feel pass surfaces: **if Fish of
Thieves is kept, Cloth Config becomes a confirmed pack dependency**; if it is
cut, Cloth Config drops unless another kept mod pulls it. Owned by Lane 02 (keep
Fish of Thieves?) with the dependency tracked at Lane 10 packaging.

## 7. Smoke Test Checklist

Per-decision smoke tests with concrete commands live in the `notes/survival/`
briefs; this is the pack-level pass.

- New player can fish, cook, build, and sail casually with no meter ever stopping
  them and no debuff for skipping a proper meal.
- Food feels more valuable, but no activity requires a buff meal.
- Day length gives enough time for fishing/building/sailing without erasing night pressure.
- Death at sea is recoverable without becoming consequence-free.
- A normal night is tense enough to respect, not so punishing that settlement life
  moves indoors forever.
- Epic Fight, if tested, behaves like a chosen combat stance and does not change
  ordinary fishing, building, shopping, or sailing feel.
- Fire and regrowth do not destroy player builds or destabilize Dynamic Trees forests.
- Gliders do not replace ships, rail, or elytra policy.
- Archaeology loot does not flood or bypass the shop/cooking economy.
- Dedicated server boots with every retained mod and no client-only classloading crash.
