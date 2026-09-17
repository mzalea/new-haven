# Structures & Loot — design spec (v0.1)

> **Frozen design reference.** A design-era spec the mods were built from, not current-state documentation. Where this and the code disagree, the code wins.

The customization layer for New Haven's **found world**: the settlements, dungeons,
ocean landmarks, and the loot they hand out. Not a mod — a **config + loot/structure
datapack layer authored on top of stock mods** (YUNG's suite, Alex's Caves, Tidal
Towns / Towns & Towers / Villages & Pillages / Ribbits, Repurposed Structures, Let's
Do Structures, YUNG's Better Ocean Monuments, vanilla shipwrecks/ocean ruins, Sweety's
Archaeology, Lootr). Downstream of [vision.md](vision.md); when a call is unclear, the
vision is the tiebreaker. Owns lane 05 (Structures & Loot); touches lane 01 (worldgen
placement), 02 ([SEA_SPEC.md](SEA_SPEC.md) ocean structures + fishing loot), 06
(Hearthfolk shop economy), 08 (quests), 11 (survival pressure).

**Status:** design direction. Two authoring jobs: the **spacing/density tiering (§4)**
and the **loot-pressure contract (§5)** — the launch-critical half, since Lane 05 owns
the cross-lane Loot-pressure rule ([LANES.md](../../ops/LANES.md) Cross-Lane Contracts) that
02/03/06/11 consume. The settlement-density datapack already has a starting target in
[config.md](config.md) §Structure density; this spec resolves the full tier model and
the loot rules the datapack enforces.

**Pack fit (hard constraints this layer respects):**
- **Landmarks, not clutter.** Settlements, structures, and loot are things you *find*,
  and wilderness outweighs civilization so there's always an untouched coast to claim
  ([vision.md](vision.md); config.md §Structure density). Variety is good; frequency is
  the danger.
- **Loot points outward, it doesn't cash you out.** A found chest should send you
  somewhere (a map lead), let you build (materials/decor), or give a keepsake — not
  hand you the food, rare ingredients, or emeralds that the fishing/farming/cooking/
  shop loops are supposed to earn.
- **Coherence over maximalism.** Cull before you cram. This lane keeps the structure
  set that reads *New Haven* (coastal, cozy, exploratory) and thins or cuts the rest.
- **NeoForge 1.21.1, server-authoritative.** All spacing and loot logic is server-side
  structure-set / loot-table datapack + mod config; clients just render.

---

## 1. Design pillars

1. **Frequency is the dial, variety is free.** A structure mod that adds *variants into
   existing pools* costs nothing — each town you find is unique. A mod that adds
   *standalone spawns on top of* vanilla is what crowds the map. Separate the two and
   only ever turn down frequency (config.md §Structure density).
2. **Spacing is the first loot lever.** Half of loot pressure is solved by there simply
   being fewer chests to open. Rarer structures = less free loot *and* longer pristine
   coastlines (config.md side benefit). Table curation (§5) does the other half.
3. **The rare-ingredient firewall.** The named chef fish, Vinery/Meadow prestige
   inputs, and signature crops that [RECIPE_BOOK.md](RECIPE_BOOK.md) gates behind
   fishing/farming/prestige must **never leak into incidental structure loot.** A
   deliberate single-dish "structure gate" is allowed (RECIPE_BOOK scarcity-gate
   options include `structure`); a chest *flood* of the same ingredient is not.
4. **Structures are destinations.** Ocean monuments, shipwrecks, and caves are places
   you *choose* to sail or dig to ([SEA_SPEC.md](SEA_SPEC.md) §6 travel hierarchy) —
   their spacing serves "long voyages are desirable", not "a monument every 500 blocks".
5. **Author the placement and the tables, not the buildings.** Mods supply the towns,
   dungeons, monuments, and caves. We author *how far apart they sit, which stack on
   top of vanilla, and what their chests are allowed to contain.*

## 2. Non-goals (v1)

- No custom structure mod, no bespoke dungeon, no hand-placed landmarks.
- No rewrite of any mod's buildings — we retune spacing and loot tables, not geometry.
- No worldgen/biome placement (Lane 01 owns the Still Life path; this lane reads it,
  does not touch scanner/seed paths).
- No new hostile-density system; structure mobs stay as the mods ship them, scoped by
  SEA_SPEC §7 for ocean cells only.
- The fished-up **crate** jackpot is authored in [SEA_SPEC.md](SEA_SPEC.md) §5, not
  here — this lane only guarantees structure chests don't become a parallel crate faucet.

---

## 3. The mod set — keep / cut / defer

Decisions that follow clearly from the locked contracts are **taken here**; genuine
keep/cut/number calls are escalated in §9 (NEEDS-CAPTAIN) rather than guessed.

### 3.1 Settlements (the density problem)

| Mod | Call | Reason | Density treatment |
|-----|------|--------|-------------------|
| Towns & Towers | **Keep** | Variants into existing village/outpost pools | Leave full (variety only) |
| Villages & Pillages | **Keep** | Village/pillager variants into existing pools | Leave full (variety only) |
| Repurposed Structures | **Keep (split)** | Biome variants are free variety; standalone extras stack on vanilla. Loot audited (2026-07-16): no rare-fish/prestige leakage; netherite/ancient-debris faucets in 6 Nether tables → **overrides shipped** (§10.6), diamond/emerald tables deferred (NEEDS-CAPTAIN). | Variants full; **thin/disable redundant standalone extras** in RS config (config.md how-#2) |
| Tidal Towns | **Keep, turn down** | Additive ocean villages — new spawns on top of vanilla | Landmark-tier spacing (§4.1) |
| Ribbits | **Keep, turn down** | Additive swamp settlements — new spawns | Landmark-tier spacing (§4.1); on-theme (frog-villager coastal-wetland fit) |
| Let's Do Structures | **Blocked — CUT/defer (captain)** | Audited additive (all 12 sets standalone `random_spread`, §10.4) → would take landmark spacing, **but no NeoForge 1.21.1 build exists** (tops out at MC 1.20.1 forge/fabric/quilt) → can't ship as-is | Additive → landmark-tier spacing **if** ported; else no entry (nothing to space). Resolved 2026-07-15 (§10.4) |

### 3.2 Dungeons & underground

| Mod | Call | Reason | Density treatment |
|-----|------|--------|-------------------|
| YUNG's Better Dungeons | **Keep** | Replaces vanilla structure — no additive density | Mod default (§4.3) |
| YUNG's Better Mineshafts | **Keep** | Replaces vanilla mineshaft | Mod default |
| YUNG's Better Strongholds | **Keep** | Replaces vanilla stronghold | Mod default |
| YUNG's Better Witch Huts | **Keep** | Replaces vanilla witch hut | Mod default |
| YUNG's Better Jungle Temples | **Keep** | Replaces vanilla jungle temple | Mod default |
| Alex's Caves | **Keep — gated (audited 2026-07-13)** | Cave-biome content + `cave` fishing cells (SEA_SPEC §4.1). Boot gate CLEARED 2026-07-12 (§10.5). Loot audited (`notes/lane-05-alexscaves-audit.md`): **firewall-clean** — zero `#newhaven:loot_firewall` items and zero economy-mod leakage; the only non-SAFE drop is a vanilla diamond/gold faucet in the mod's own `chests/licowitch_tower_secret.json` → **DATAPACK-FIXABLE** via same-path override (§5.2 #2 currency cap). **Override shipped 2026-07-13** (§10.5) | Mod default (§4.3 — all 14 structure sets underground/cave); loot firewall applies (nothing caught) |
| Spelunkery | **Keep** | Cave tools / rope / depth feel; pairs with Alex's Caves. Mostly non-loot worldgen | Mod default; audit any extra structure spawns at assembly |

YUNG's Better Nether Fortresses / End Island stay **cut** (off-theme — already excluded
in [modlist.md](../modlist.md)).

### 3.3 Ocean structures (voyage destinations — Cartographer seam)

| Mod / structure | Call | Reason | Density treatment |
|-----------------|------|--------|-------------------|
| YUNG's Better Ocean Monuments | **Keep** | The deep-ocean expedition payoff (SEA_SPEC §6) | **Voyage-tier spacing (§4.2)** — rarest, chart-target dependency |
| Vanilla shipwrecks | **Keep** | Near-shore leads, Cartographer near-tier chart target (Hearthfolk §5.5) | Voyage-tier spacing (§4.2) |
| Vanilla ocean ruins | **Keep** | Coastal ruin chart target (Hearthfolk §5.5) | Voyage-tier spacing (§4.2) |

Neptune's Armor removal from monument loot is **owned by Lane 02** (SEA_SPEC §5.1 loot
swap) — referenced here, not duplicated. This lane owns only the *spacing* of these
structures and the firewall over their non-Neptune chests.

### 3.4 Discovery & loot fairness

| Mod | Call | Reason |
|-----|------|--------|
| Sweety's Archaeology | **Keep — datapack-gated** (audited 2026-07-13) | Discovery flavor. Loot audited (`notes/lane-05-sweety-archaeology-audit.md`): its 5 dig tables **do** drop emeralds, a diamond, iron/gold/copper ores + ingots + raw-ore blocks, and vanilla tools/armor — trips the firewall. But every unsafe drop is in the mod's **own** loot tables, so a same-path datapack override strips them cleanly → verdict **DATAPACK-FIXABLE**. Keep-with-datapack recommended; CUT is the fallback if the captain won't own 5 override files. Writing the overrides is the follow-on lane. |
| Lootr | **Keep** | Per-player loot in shared chests — multiplayer fairness. **But it multiplies total loot injected into the economy** (each player gets a full copy), so §5 caps are set per-player-fair *and* economy-safe at N copies |
| Friends & Foes | **Keep** | Ambient world content (mob-vote losers); low loot footprint |

---

## 4. Spacing & density — the three-tier model

The map has three kinds of found thing, and they crowd differently. config.md
§Structure density currently specifies the **settlement tier only**; §4.2 (ocean) and
§4.3 (dungeon) here extend it — reflect both in the density datapack at assembly.

### 4.1 Settlement tier — "landmark"

**Goal (config.md):** a few-thousand-block sail reveals **1–2 towns, not 5–10**.

- **Leave full (variety):** Towns & Towers, Villages & Pillages, Repurposed Structures
  variants.
- **Turn down (additive new spawns):** vanilla villages, Tidal Towns, Ribbits, RS
  standalone extras. (Let's Do Structures audited additive but has no 1.21.1 build →
  CUT/defer, §10.4 — no spacing entry unless it is later ported.)
- **How:** one structure-density datapack overriding `worldgen/structure_set` spacing
  for the settlement sets to the landmark tier; RS config thins its own redundant extras.
- **Starting target (config.md):** villages default ~34 spacing / 8 separation →
  **~48–64 spacing** (separation scaled to hold the ratio). Playtest: fly ~3–5k blocks,
  count settlements, adjust. **Exact final lock → §9.1** (needs the flyaround).

### 4.2 Ocean-structure tier — "voyage" (Cartographer chart-target dependency)

Monuments, shipwrecks, and ocean ruins are the reasons to sail (SEA_SPEC §6; "long
voyages are desirable" is locked). Wider-than-vanilla spacing makes a chart a real
expedition instead of a hop.

- **Direction (decided):** widen ocean-structure spacing to voyage scale; **monuments
  rarest** (the deep expedition), shipwrecks/ocean ruins moderately widened (near/mid
  chart targets).
- **Hard dependency:** this spacing is exactly what the Hearthfolk Cartographer's
  locate cost was measured against — the Cartographer measured cheap-enough on *vanilla*
  spacing (Hearthfolk §5.5 / NEEDS-CAPTAIN 2026-07-11 #2). Widening it **forces a
  locate-cost re-measure.** See §8 and §9.2.
- **Exact spacing numbers → §9.2** (genuine call: they chain to Small Ships travel-time
  feel *and* Cartographer locate budget, neither of which is this lane's to lock alone).

### 4.3 Dungeon/underground tier — "found by exploring"

YUNG dungeons/mineshafts/strongholds/witch huts/jungle temples **replace** vanilla, so
they carry no additive density problem; Alex's Caves and Spelunkery are biome/cave
content you dig into, not sail to.

- **Decided:** leave dungeon/underground spacing at mod defaults. Underground frequency
  isn't a "wading through clutter" problem the way surface settlements are, and loot
  pressure here is handled by curation (§5), not spacing.
- Only revisit if the boot-gated Alex's Caves proves to over-generate on the dedicated
  server (a Lane 02/10 boot-gate observation, not a launch spacing call).

---

## 5. The loot-pressure contract (owned here — launch-critical)

[LANES.md](../../ops/LANES.md): **"Structures, archaeology, crates, and manuscripts must not flood
the shop/food economy."** Owner Lane 05; consumers 02/03/06/11. This section makes it
concrete. RECIPE_BOOK's Balance-Questions **Loot** row ("Do structures/crates flood
ingredients that should come from fishing/farming?" → "adjust Lane 05 loot tables") and
its assembly note ("avoid flooding rare ingredients through loot") point here.

### 5.1 What each loot source is allowed to contain

The rule is **use-it, don't cash-it-out**: loot skews toward things you *use* (build,
decorate, equip, navigate), not things the production economy is supposed to *earn*
(bulk food, rare ingredients, sellable stock, currency).

| Source | Allowed | Gated / capped | Banned outright |
|--------|---------|----------------|-----------------|
| **Structure chests** (settlements, dungeons, ocean) | Building materials, decor, tools/equipment, map leads, small flavor food, low-value trade oddments | Emeralds/currency (hard cap — see §5.2); enchanted gear (mod defaults, not amplified) | Chef-special fish/crops, Vinery/Meadow prestige inputs, bulk staple food |
| **Archaeology** (Sweety's) | Decor, lore, cosmetic sherds/trinkets | — | Economy food, prestige ingredients, emeralds — **audit 2026-07-13 found all three present** (emeralds, diamond, ores/ingots/tools/armor, food), so the mod is datapacked per §3.4 (verdict DATAPACK-FIXABLE, overrides = follow-on lane) |
| **Crates** (fished-up) | *Authored in SEA_SPEC §5* | *(Lane 02)* | Structure chests must not duplicate the crate bundle or mint its keepsakes cheaply |
| **"Manuscripts"** (no dedicated mod in the current set) | If added: lore/collectible paper only | — | Recipe/tech unlocks that bypass a farming/cooking/prestige gate |

"Manuscripts" has no owning mod today (nothing in modlist.md matches); the row keeps the
LANES.md rule complete so a future lore-paper mod inherits the firewall by default.

### 5.2 The concrete caps

1. **Rare-ingredient firewall (the launch-critical cap).** The `#newhaven:rare_fish`
   set, named chef fish (SEA_SPEC §4 chef-special candidates), and Vinery/Meadow
   prestige inputs are **excluded from every structure, archaeology, and crate loot
   table** by datapack. A deliberate one-off "structure gate" for a *single* signature
   dish is allowed only if it's authored as a named, rare, capped drop — never as a
   pool entry that repeats per chest. **Mechanism resolved in §10.2:** one tag-driven
   global loot modifier matching `#newhaven:loot_firewall` (which nests `rare_fish`,
   `trophy_fish`, and `prestige_ingredient`), code-backed in an in-house mod. Tag scope
   is committed as `datapacks/newhaven-loot-firewall-v1/`.
2. **Currency cap.** Direct emerald/currency loot in structure chests is kept low and
   rare so structures don't bypass the Hearthfolk earn-by-selling loop (HEARTHFOLK_SPEC.md
   economy). Emeralds are something you *earn from the villagers*, not something you
   *find in bulk*.
3. **Food cap.** Structure food is small-quantity, shelf-stable, or flavor only — never
   bulk staples and never the signature-dish ingredients. It must not remove the early
   survival-food pressure Lane 11 depends on, nor undercut the ocean-to-plate loop.
4. **Lootr multiplier.** Because Lootr gives each player a full copy of a shared
   structure's loot, all caps above are set to be economy-safe at **N copies**, not one.
   The spacing tier (§4) is the first defense; per-player multiplication is the reason
   the food/currency caps stay tight even after spacing thins the structures.

### 5.3 Density is the first lever

Per §1.2 / config.md side benefit: the settlement-density turn-down (§4.1) already
removes most incidental loot from the map before a single table is edited. Order of
operations at assembly: **thin the structures first (§4), then curate the tables that
remain (§5.1–5.2).** Don't over-nerf tables to compensate for structures that spacing
should have removed.

---

## 6. Loot ↔ economy seams

How structure loot composes with the two economies it could undercut, without
re-litigating either lane's contract.

### 6.1 vs. the Aquaculture catch tables (SEA_SPEC §4)

Fishing's **Treasure** tier already provides map leads, pearls, trade goods, and cooking
inputs (SEA_SPEC §4.4). Structure chests overlap on **map leads and trade goods** — keep
them *complementary*, not double-sourced:

- **Structures** lean building materials, decor, relics, and *land* map leads (to other
  structures).
- **Fishing** leans seafood-adjacent treasure, *sea* map leads (shipwrecks/monuments —
  which are also the Cartographer's chart targets), and the crate jackpot.
- A given trade good should have one primary faucet, not a cheap copy in both, so
  neither loop feels pointless next to the other.

### 6.2 vs. the Hearthfolk shop economy (Lane 06)

The Hearthfolk economy is **earn-by-producing** — fish, farm, cook, then sell to villager
stores (HEARTHFOLK_SPEC.md). Free structure loot that duplicates sellable stock deflates
that market. Rules:

- Trade-good drops stay **low-value flavor** (pocket money), never bulk sellable stock
  that competes with the production economy.
- No structure hands out the finished goods (prepared meals, prestige dishes, rare fish)
  that give Hearthfolk stands their demand — those are the cook's and the sea's to supply.
- The Cartographer *sells* sea charts (Hearthfolk §5.5); structure loot must not scatter
  free exploration maps so densely that the chart seller has no customers. Map leads in
  loot point at *nearby* things; the Cartographer's charts are the paid, *distant*,
  targeted service.

---

## 7. What we author vs. what mods supply

| Authored (this layer) | Mechanism | Supplied by mods |
|-----------------------|-----------|------------------|
| Settlement landmark spacing (§4.1) | structure-set datapack (config.md) | villages, Tidal Towns, Ribbits, RS, T&T, V&P |
| Ocean-structure voyage spacing (§4.2) | structure-set datapack | monuments, shipwrecks, ocean ruins |
| RS standalone-extra thinning (§4.1) | Repurposed Structures config | RS structure sets |
| Rare-ingredient firewall (§5.2 #1) | tag-driven global loot modifier — one GLM matches `#newhaven:loot_firewall`, code-backed (§10.2) | mod loot tables |
| Currency / food caps (§5.2 #2–3) | loot-table datapack | mod loot tables |
| Archaeology drop curation (§3.4) | loot-table datapack | Sweety's Archaeology drops |
| Loot ↔ fishing/shop deconfliction (§6) | loot-table datapack + coordination | Aquaculture tables (Lane 02), Hearthfolk (Lane 06) |

Not authored here: Neptune loot swap (Lane 02, SEA_SPEC §5.1), the fished-up crate
bundle (Lane 02, SEA_SPEC §5), worldgen/biome placement (Lane 01), Alex's Caves boot
gate (Lane 02/10).

---

## 8. Cross-lane handoffs

- **Cartographer locate-cost re-measure (Hearthfolk §5.5 / NEEDS-CAPTAIN #2).** The
  §4.2 ocean-structure spacing widening is the trigger. When §9.2 locks the ocean
  numbers, the Cartographer's cold chart-build cost must be re-measured against the new
  spacing (the pre-warm-at-village-load lever is already noted in Hearthfolk STATUS.md).
  **Flag raised here; the re-measure is Lane 06's to run once the numbers land.**
- **Quests (Lane 08).** Monument Diver, Into the Caves, The Deep Charter (workstreams
  §05 Quest Notes) point at the structures this lane spaces and the loot it curates —
  keep quest reward text in lockstep with the firewall (no quest promises a rare
  ingredient the loot tables ban). SEA_SPEC §10 already binds the fishing chapter.
- **Travel hierarchy (LANES.md; SEA_SPEC §6).** Voyage-tier ocean spacing (§4.2) serves
  "long voyages are desirable" and "ships/rail are preferred long-distance travel" —
  monuments/shipwrecks are far enough to be voyages, not commutes.
- **Survival onboarding (LANES.md).** Structure/loot must not gate fishing, cooking,
  sailing, or building (Optional-survival-onboarding contract); the food cap (§5.2 #3)
  keeps early survival pressure (Lane 11) intact.

---

## 9. NEEDS-CAPTAIN (escalations)

Genuine keep/cut/number calls the brief says to escalate rather than guess.

1. **Settlement spacing final lock (§4.1).** Starting target ~48–64 spacing is decided;
   the *final* number needs the 3–5k-block flyaround count (workstreams §05 Smoke Test:
   "1–2 towns, not 5–10"). Lock after playtest.
2. **Ocean-structure spacing numbers (§4.2).** Direction (widen; monuments rarest) is
   decided; the exact monument/shipwreck/ocean-ruin spacing is escalated because it
   chains to **(a)** Small Ships travel-time feel (SEA_SPEC §6, still un-numbered) and
   **(b)** the Cartographer locate-cost re-measure (§8). Decide these three together in
   a voyage-feel pass with Small Ships tuning in hand.
3. **Sweety's Archaeology final keep/cut (§3.4). — DONE — overrides shipped (this
   lane). Captain call was keep-with-datapack; the 4 dig-table overrides are now written
   in `datapacks/newhaven-loot-firewall-v1/data/sweety_archaeology/loot_table/archaeology/`
   (`prehistoric_remains` was already clean, no override). AUDITED 2026-07-13, verdict
   DATAPACK-FIXABLE.** Inspected `sweety_archaeology-1.0.9b-neoforge-1.21.1.jar`
   (`notes/lane-05-sweety-archaeology-audit.md`). Its 5 dig tables are **not**
   cosmetic-only — they drop emeralds (×4 weight in two tables), a diamond,
   amethyst, iron/gold/copper ores + ingots + raw-ore blocks, vanilla tools/armor
   (iron pickaxe/sword, golden chestplate, iron/golden/diamond horse armor), and food
   (glow_berries, mod ancient_berries, miner_brew) — trips the firewall. But every
   unsafe drop is in the mod's **own** tables (`data/sweety_archaeology/loot_table/
   archaeology/*.json`), so a same-path datapack override strips them cleanly without
   the §10.2 global modifier. **Captain call:** keep-with-datapack (recommended, 5
   override files — 4 need edits, `prehistoric_remains` is already clean) vs CUT
   (fallback — discovery flavor is nice-to-have, not core). Maps + podium blocks + the
   two `add_table` loot modifiers are all SAFE. Writing the override JSON is the
   follow-on lane, out of scope here.

## 10. Open questions & spikes

1. **Structure-set override surface.** Confirm the landmark-tier datapack can override
   spacing/separation for modded settlement sets (Tidal Towns, Ribbits, RS) the same way
   it does vanilla `worldgen/structure_set`, or whether some mods need their own config
   knobs instead (RS config is thorough — §4.1). Smoke: fly ~3–5k blocks, count towns.
2. **Loot-table exclusion mechanism. — RESOLVED, see §10.2 below.**
3. **Lootr × caps interaction. — RESOLVED, see §10.3 below.**
4. **Let's Do Structures additive-vs-variant audit (§3.1). — RESOLVED, see §10.4 below.**
   Additive (all 12 sets standalone `random_spread`) → would take landmark spacing, **but no
   NeoForge 1.21.1 build exists** → CUT/defer captain call (NEEDS-CAPTAIN).
5. **Alex's Caves loot footprint. — RESOLVED, see §10.5 below.**

### 10.2 resolved — one tag-driven global loot modifier, code-backed in an in-house mod

**Decision: a single tag-based global loot modifier (GLM), not per-table overrides.**
The firewall (§5.2 #1) is one GLM that matches the aggregate item tag
`#newhaven:loot_firewall` and strips any matching stack from a table's roll result, with
**no `neoforge:loot_table_id` condition** so it runs against *every* table — vanilla,
structure, archaeology, crate, and any future mod's — instead of an enumerated list. This
is what "survives mod churn" means concretely: a newly-added mod's chests are firewalled
the day it lands, because the modifier keys on the item that came out, not on which table
produced it. Per-table overrides are rejected: they are O(tables) to author, silently leak
the moment a mod ships a table we didn't override, and bloat with every mod bump.

**The catch the spike confirmed: this needs ~40 lines of Java, and that is the whole cost.**
NeoForge 1.21.1 ships exactly one built-in datapack GLM type — `neoforge:add_table`, which
*adds* loot — and provides **no** datapack-only remove/filter modifier. Every GLM `type`
resolves to a registered `IGlobalLootModifier`/`LootModifier` codec (docs:
[Global Loot Modifiers](https://docs.neoforged.net/docs/1.21.1/resources/server/loottables/glm/)),
so a "strip items matching a tag" modifier must be a code-backed serializer. There is no
pure-datapack path. Two ways to supply that codec:
- **(A, chosen)** Register a tiny `LootFirewallModifier` in an existing New Haven mod
  (`foodeffects` is the natural home — it already owns the food/economy surface). New Haven
  already ships five custom mods, so this adds no new dependency and keeps the firewall
  ours to reason about.
- **(B, rejected)** Depend on a third-party data-driven remover such as
  [Loot Table Modifier](https://modrinth.com/mod/loot-table-modifier) (NeoForge 1.21.x).
  Rejected only to avoid another dependency and trusting an external codec's semantics for
  a launch-critical cap; revisit if we want to defer the Java.

**What this spike lands vs. what the follow-on lane does.** Committed now: the tag scope as
a datapack (`datapacks/newhaven-loot-firewall-v1/`) — `#newhaven:loot_firewall` nests
`#newhaven:rare_fish` (11 named chef/signature fish), `#newhaven:trophy_fish`
(muskellunge, arapaima), and `#newhaven:prestige_ingredient` (Vinery/Meadow prestige). The
modifier matches the one aggregate tag, so growing the firewall is a tag edit that never
touches Java. Deferred to the follow-on (the modifier lane): the `LootFirewallModifier`
class + codec, its `global_loot_modifiers.json` index entry, and a live smoke that a
`#newhaven:loot_firewall` item never survives a structure/archaeology roll. The
`prestige_ingredient` set is **complete** (2026-07-13, `lane-05-prestige-tag-complete`):
jar-verified from `letsdo-vinery-neoforge-1.5.3.jar` and `letsdo-meadow-neoforge-1.4.8.jar`,
25 items — all 18 Vinery wine bottles (`aegis`, `apple`, `bolvar`, `chenet`, `cherry`,
`chorus`, `clark`, `cristel`, `glowing`, `jellie`, `lilitu`, `magnetic`, `mellohi`, `noir`,
`red`, `solaris`, `stal`, `strad`) + all 7 Meadow cheese wheels (`amethyst`, `buffalo`,
`cheese`, `goat`, `grain`, `sheep`, `warped`). Vinery wines and Meadow cheese wheels are
registered as *blocks* but carry item forms, so they tag cleanly. The fish sets
(`rare_fish`, `trophy_fish`) were complete from the modifier lane.

This resolves the §5.2 #1 mechanism; the GLM runs at roll time, which also feeds
open-question §10.3 (Lootr copies the *curated* result) but does not by itself close it.

### 10.3 resolved — Lootr generates post-datapack, post-GLM loot; caps apply to the capped result

**Decision: Lootr copies the *curated* loot result, not the mod's raw table.** Its
per-player generation fetches the loot table from the server's reloadable registry (the
post-datapack merged table) and rolls it through the standard `LootTable#fill` API, which
NeoForge patches to fire global loot modifiers. The firewall GLM (§10.2) therefore strips
`#newhaven:loot_firewall` items from *every* per-player copy before it lands, and the §5.2
caps are enforced against the capped loot for each of the N players — not against an
uncapped original that gets multiplied.

**Evidence (jar inspection, `lootr-neoforge-1.21.1-1.11.37.121.jar`).** The generation
path is `noobanidus.mods.lootr.common.api.data.DefaultLootFiller.fillInventory`, decompiled
via `javap -c`:
- **Table source is the curated registry, not a cached raw table.** It calls
  `MinecraftServer.reloadableRegistries().getLootTable(ResourceKey)`
  (`ReloadableServerRegistries$Holder.getLootTable`, bytecode offsets 169–174). This is the
  1.21.1 rename of the pre-1.21 `getLootData().getLootTable()` accessor and returns the
  fully-reloaded, datapack-merged table — the same instance the vanilla loot path uses.
  There is no direct read from a raw registered `LootTable` and no `getRandomItems` on an
  uncurated table.
- **Generation goes through the GLM-firing `fill` path.** It builds a standard
  `LootParams` (CHEST param set, `ORIGIN`/`THIS_ENTITY`/luck; offsets 260–304) and invokes
  `LootTable.fill(Container, LootParams, long)` (offset 27 of the inner `LootFiller` fill
  method). NeoForge patches vanilla `LootTable#getRandomItems(LootContext)` — reached from
  `fill` — to call `net.neoforged.neoforge.common.CommonHooks.modifyLoot(ResourceLocation,
  ObjectArrayList<ItemStack>, LootContext)` (confirmed present in
  `neoforge-21.1.235-universal.jar`), which applies every registered `IGlobalLootModifier`.
  So Lootr's fill fires our `LootFirewallModifier` on each per-player copy.

This is the "good" branch the spike was checking for: curated table **and** the patched
`fill` path. Both conditions hold, so no Lootr-specific firewall handling is needed — the
one tag-driven GLM (§10.2) covers Lootr copies for free.

**Operational conclusion for §5.2 #4 accounting.** The per-player multiplier applies to
*capped* loot: each of the N copies is independently firewalled and cap-shaped, so N copies
of a firewalled chest yield N copies of the *post-firewall* result (zero rare-fish/prestige
leak per copy), not N copies of an uncapped roll. The §5.2 #4 "economy-safe at N copies"
sizing therefore governs only the currency/food caps (§5.2 #2–#3), which are quantity caps
Lootr genuinely multiplies; the rare-ingredient firewall (§5.2 #1) is a hard exclusion that
holds at any N. **Caveat:** this assumes the firewall GLM is registered with no
`neoforge:loot_table_id` condition (as §10.2 specifies) so it matches Lootr's fill the same
as any other; a per-table-id GLM would need Lootr's tables enumerated and is why §10.2's
tag-only scope matters here.

### 10.4 resolved — Let's Do Structures spawns ADDITIVELY (all 12 sets standalone); but no 1.21.1/NeoForge build exists → CUT/defer captain call

**Verdict: ADDITIVE.** Were it ported, it would take **landmark-tier spacing** (§4.1) — but
it has **no NeoForge 1.21.1 build**, so it cannot ship in New Haven as-is. Escalated to
NEEDS-CAPTAIN as a CUT-or-defer call.

**Porting status (Modrinth API, 2026-07-15).** The mod is **[Let's Do Addon] Structures**
(Modrinth project `2PaVx3ow`, slug `lets-do-addon-structures`). Its entire version list tops
out at **1.7.2 (MC 1.20.1, loaders forge/fabric/quilt + a 1.20.1 datapack)**; the only other
game version is 1.19.2. There is **no NeoForge loader and no 1.21.1 game version** anywhere in
its release history. New Haven is locked to NeoForge 1.21.1, so this mod is not shippable
today. (Contrast: the other Let's Do mods — Beach Party, Meadow, Vinery, Hearth & Timber —
each have NeoForge 1.21.1 builds; only the Structures addon lacks one.)

**Additive-vs-variant evidence (datapack `letsdo-addon-structures-datapack-1.7.1.zip`,
version `1AC2HOBz`, inspected to a temp path — not committed).** All **12** structure sets
under `data/letsdoaddon-structures/worldgen/structure_set/*.json` are **standalone additive
spawns**, none injects variants into existing pools:
- Every set is `"type": "minecraft:random_spread"` with its **own** salt/spacing/separation
  and a `structures` list that references **only the mod's own** structures
  (`letsdoaddon-structures:*`). The only `minecraft:` token appearing anywhere in the
  structure-set files is the `random_spread` placement type itself.
- **Zero** references to vanilla `worldgen/structure_set`s, vanilla `template_pool`s, or
  vanilla structures. Nothing appends to `minecraft:village/*` or `minecraft:pillager_outpost`
  pools (that is what Towns & Towers / Villages & Pillages do — §3.1). Each backing structure
  (`worldgen/structure/*.json`) is `"type": "minecraft:jigsaw"` with its own `start_pool`
  (e.g. `letsdoaddon-structures:barn`), own biome tag, and own `spawn_overrides`.
- Because the sets are independent `random_spread` placements, they generate **on top of**
  vanilla — additive by construction, the landmark-spacing branch of the §3.1 audit.

**Density is material — several sets are far denser than vanilla settlements** (vanilla
village = spacing 34/sep 8; pillager outpost = 32/8). The 12 sets: `mangrove_pond` **6/4**,
`mangrove_hut` **12/8**, `bear_den_tree` **16/10**, `swamp_well` **24/16**, `crimson_vinery`
& `warped_vinery` **26/16**, `illager_camp` / `illager_mine` / `mangrove_outpost` /
`meadow_pillager_outpost` **30/12**, `barn` & `vinery` **42/16**. Three (pond/hut/den) are
denser than vanilla villages in their biomes, so an additive add-on-top would visibly raise
structure density — confirming landmark-tier spacing (or at minimum a per-set spacing pass)
would be required **if** the mod were ever ported.

**Consequence for the spacing config pass.** If the captain later CUTs the mod: no spacing
datapack entry is needed (nothing to space). If the captain defers pending a 1.21.1 port:
when/if it ports, the spacing pass must add landmark-tier `random_spread` overrides for all
12 sets (the values above are the additive baseline to turn down). Either way the factual
question §10.4 asked is now answered — additive — so the spacing pass is unblocked on this row.

### 10.5 resolved — Alex's Caves loot audit: firewall-clean, one DATAPACK-FIXABLE currency-cap override, density stays §4.3

**Decision: Keep — gated → resolved. Nothing trips the tag firewall; the one currency-cap
concern is DATAPACK-FIXABLE; leave structure spacing at mod defaults (§4.3).** Audited
`alexscaves-2.0.10.jar` (Modrinth `kSsLSjEt` / `pC1MYhqR`, neoforge/1.21.1) after its Lane
02/10 boot gate CLEARED 2026-07-12 (122-jar candidate overlay, `Done (39.168s)!`,
`notes/pack-boot-candidates.md`). Full listing in `notes/lane-05-alexscaves-audit.md`.

**Loot (§5.1–5.2).** Every item in every Alex's Caves loot table (17 chest, 44 entity, 4
gameplay, ~330 block tables) was checked against the committed firewall tags
(`datapacks/newhaven-loot-firewall-v1/`):

- **Zero `#newhaven:loot_firewall` items** (nor any nested `rare_fish` / `trophy_fish` /
  `prestige_ingredient`) → **nothing FIREWALL-CAUGHT**; the runtime GLM has nothing to
  strip here.
- **Zero New Haven economy-mod leakage** — no `aquaculture:` / `oceansdelight:` /
  `upgrade_aquatic:` / `farmersdelight:` / `vinery:` / `meadow:` / `beachparty:` item, no
  emeralds. It does not double-source the fishing or prestige economy (§6.1/§6.2 clean —
  cleaner than Sweety's, which leaked emeralds + ores + tools).
- **One §5.2 #2 currency-cap concern, DATAPACK-FIXABLE.** The entire high-value-vanilla
  footprint is `minecraft:diamond` (3 tables) + `minecraft:gold_ingot` (1 table),
  concentrated in **`chests/licowitch_tower_secret.json`**: diamond weight 39 + gold_ingot
  weight 30 over 12–14 rolls (≈3 diamonds + ≈2 gold ingots per chest, ×N via Lootr). Every
  unsafe item is in the mod's **own** chest tables, so a same-path override strips it
  cleanly — no GLM, same posture as Sweety's Archaeology (§3.4). Minor secondary faucets:
  a lone `diamond` (w2) in `underground_cabin`, and `diamond`/`raw_gold` in the two
  `deep_one_*_barter` player-effort tables.
- **Food (§5.2 #3):** small-count flavor/novelty (candy, ice-cream scoops, mod snacks) +
  a few vanilla (glow_berries, golden_carrot, glistering_melon_slice, bread, cookie) —
  small quantities, no bulk staples, no signature-dish ingredients. Within cap, SAFE. Mod
  fish (`tripodfish`/`lanternfish`; vanilla cod/salmon in `deep_one_barter`) are not the
  New Haven rare/chef catch economy → no §6.1 seam conflict.

**Density (§4.3).** Alex's Caves registers its **own** 14 structure sets (not biome-modifier
injections). All 14 structure definitions generate at `underground_structures` or
`raw_generation` steps inside the mod's Citadel-injected deep cave biomes — **none use
`surface_structures`**. So all 14 are §4.3 underground/cave content: no additive surface
density against the §4.1 settlement tier, and none are §4.2 voyage/chart-target structures
(including `ocean_trench`, an ocean-floor cave feature, not a Cartographer target). Tight
spacings (ocean_trench 2/1, dino_bowl/forlorn_canyon 4/2) only realize where the matching
cave biome exists, so effective density is gated by cave-biome rarity, not chunk spacing.
The 122-jar boot test showed no over-generation (the only §4.3 revisit trigger). **Leave at
mod defaults; no spacing datapack entry.**

**What this resolves vs. the follow-on.** Resolves open-question #5. The
`licowitch_tower_secret` override is **shipped** (lane-05-alexcaves-currency-override,
2026-07-13): same-path replacement at
`datapacks/newhaven-loot-firewall-v1/data/alexscaves/loot_table/chests/licowitch_tower_secret.json`
dropping the `minecraft:diamond` (w39) and `minecraft:gold_ingot` (w30) entries while
keeping the rest of the pool at original weights — the §5.2 #2 currency-cap breach is
closed. The optional secondary faucets (`underground_cabin` diamond w2, the two
`deep_one_*_barter` diamond/raw_gold entries) are minor and left for the captain — one
file, one fix. Same posture as the Sweety's override lane: same-path, no Java, nothing
touching the tag firewall.

### 10.6 resolved — Repurposed Structures netherite/debris overrides shipped (§5.2 #2 currency/prestige cap)

**Decision: strip netherite ingot, netherite scrap, and ancient debris from the 6 RS
Nether-loot tables the audit flagged. Same-path datapack overrides, no Java, no GLM.**
The Repurposed Structures loot audit (2026-07-16) found no rare-fish / prestige cooking
ingredient leakage from RS, but flagged netherite/ancient-debris faucets in 6 tables
(Nether city, three Nether-shipwreck treasure tables, both weaponsmith villages) — clear
economy-breaking drops under §5.2 #2. Shipped
(lane-05-rs-loot-override, 2026-07-16) as full-replacement same-path overrides under
`datapacks/newhaven-loot-firewall-v1/data/repurposed_structures/loot_table/chests/`, each
with `"replace": true` at pool level, striking only the named items and re-weighting
nothing:

- `cities/nether.json` — dropped `netherite_scrap` (×2 pools) + `netherite_ingot` (×2); gold/XP/flavor kept.
- `shipwrecks/crimson/treasure.json` — dropped `netherite_ingot` + `netherite_scrap` + `ancient_debris` (×2); iron/gold/XP kept.
- `shipwrecks/warped/treasure.json` — same treatment.
- `shipwrecks/nether_bricks/treasure.json` — dropped `ancient_debris` + `netherite_scrap` + `netherite_ingot`; rest kept.
- `villages/crimson_weaponsmith.json` — dropped `netherite_scrap` + `netherite_ingot`; diamonds (frequency-unknown, soft cap deferred), gold/iron/tools kept.
- `villages/warped_weaponsmith.json` — same treatment.

19 entries removed total; all 6 outputs parse-clean; zero residual `netherite`/`ancient_debris`
across the RS override tree.

**Deferred (captain frequency call, see NEEDS-CAPTAIN.md):** RS Priority-1 diamond-gear
tables (`bastion/underground/treasure.json`) and the emerald tables
(`mushroom_house.json`, `ocean_house.json`) — all held pending structure-frequency data.
