# The Sea — Fishing & Ocean design spec (v0.1)

> **Frozen design reference.** A design-era spec the mods were built from, not current-state documentation. Where this and the code disagree, the code wins.

The customization layer for New Haven's core dynamic: the ocean-to-plate sea loop.
Not a mod — a **config + datapack + KubeJS layer authored on top of stock mods**
(Aquaculture 2, Upgrade Aquatic, Ocean's Delight, Small Ships, YUNG's Better Ocean
Monuments, Alex's Caves). Downstream of [vision.md](vision.md); when a call is
unclear, the vision is the tiebreaker. Owns lane 02 (Fishing & Oceans); touches
lane 03 (Cooking), 05 (Structures & Loot), 08 (Quests).

**Status:** design direction, greenlit. **Base engine leaning locked: Aquaculture 2,
ultra-customized** by this layer, ringed by specialist "clutch" mods that each do the
one job Aquaculture can't (§3.5). No datapack authored yet. The biome-by-biome catch
matrix (§4) is **authored in full** — the 9×5 grid is filled in §4.6 with per-cell
junk/treasure/crate pools and the fish-outlier fix list in §4.7 — leaving the tackle
system (§5.3) as the remaining major authoring job before the loot datapack build.

**Pack fit (hard constraints this layer respects):**
- **The sea is cozy by default.** Ordinary dock fishing and early sailing are always
  safe. Threat is opt-in and lives only in depth, monuments, caves, storms, and
  chosen night expeditions ([vision.md](vision.md)).
- **Vanilla-feeling rhythm.** Anticipation → catch → reveal. No mandatory
  catch-failure minigame. The *contents* carry the drama, not the input.
- **Rare = useful + memorable + social, never best-in-slot.** Neptune-style armor
  dominance comes out; the jackpot crate stays.
- **NeoForge 1.21.1, server-authoritative.** All loot/spawn/recipe logic is
  server-side datapack + KubeJS; clients just render.

---

## 1. Design pillars

1. **Place is the content.** Every body of water reads different — a plains lake, a
   fjord, a mangrove, a cave pool, and a deep ocean should never feel interchangeable.
   Loose realism, not simulation (the vision's words).
2. **The catch points outward.** Fishing produces food *and* map leads, relics, and
   trade goods, so casting and sailing become one loop instead of two hobbies.
3. **One danger dial.** Safety is the default; danger is a place you choose to go.
   Nothing this layer adds may make ordinary fishing or early sailing hostile.
4. **Author the grammar, not the nouns.** Mods supply species, ships, monuments, and
   caves. We author *where things bite, how rare, how they pay, and how safe* — the
   thin layer where the intention lives.
5. **Built to age.** The launch loop is complete on its own; the collection tail
   (buckets, breeding, roe, aquariums, trophies) is parked, named, and post-launch.

## 2. Non-goals (v1)

- No custom fishing mod, no minigame, no bespoke bite-timing mechanic.
- No rewrite of Aquaculture's fish species — we curate its biome tags, not replace them.
- No Scuba Gear dependency at launch (deferred; vanilla breathing bridges — §5).
- No storm/threat weather system at launch (Dark Waters deferred until proven cozy).
- No new client-facing blocks or UI in this layer.

---

## 3. The five layers

The sea dynamic is *why you go to the water*, in five layers. Each is mostly mods
with a thin authored layer on top.

| Layer | What it is | Mods | What we author |
|-------|-----------|------|----------------|
| **1. The cast** | Vanilla-close rhythm; unhurried; junk is flavor, never punishment | Aquaculture, (feel-test) Fishing Real | catch-rate config, junk curation |
| **2. The catch** | Regional loot — every water reads different (§4) | Aquaculture biome tags | junk/treasure/crate tables per zone; fish-outlier fixes |
| **3. The reward** | Tiered payouts; rare crate is the "everyone reacts" moment (§5) | Aquaculture crates, UA loot | reward tiers, crate contents, Neptune swap |
| **4. The place** | Ships day one; monuments & caves as chosen destinations (§6) | Small Ships, YUNG's Monuments, Alex's Caves | ship recipe check, conduit-as-bridge progression |
| **5. The contract** | Cozy by default; threat scoped to depth/structure/night (§7) | vanilla, grave mod (SURVIVAL_SPEC §5.4) | scoped spawn rules; keep shallows safe |

### 3.5 The base engine + the clutch ring

**Decided:** Aquaculture 2 is the base engine, **ultra-customized** by this layer
(loot overridden by §4, tackle curated by §5.3, fish tagged for cooking, Neptunium
toned down). We keep Aquaculture for what only it provides — the **tackle system**
(hook/bait/rod loadouts, §5.3), the **species roster** for the collection catalog, and
direct-cook fish. Its loot-box reveal is *replaced*, not used.

Around that core, a tight ring of **clutch mods, each doing one job Aquaculture can't**
— not a kitchen sink:

| Clutch mod | The one job | State |
|-----------|-------------|-------|
| Fishing Real | living, visible fish in the water (immersion the loot engine lacks) | feel-test |
| Fish of Thieves | collectible fish *variants* for show-off + catalog | **verify 1.21.1 NeoForge build** |
| Aquaculture Delight | bridges Aquaculture fish → Farmer's Delight cooking | candidate |
| Ocean's Delight | sea-to-plate cooking bridge | in |
| Upgrade Aquatic | ocean biome/mob content | in (Neptune loot swapped) |
| Small Ships · YUNG's Monuments · Alex's Caves | the place (§6) | in (Alex's boot-gated) |

Idea donors (mined, **not** dependencies): Fishing Expansion (fished-only utility
enchants, cozy buff-fish — reimplemented in datapack; its boss/armor stay out).

---

## 4. The catch matrix (the authoring centerpiece)

**Model.** Every fishable water resolves to a **catch profile** = `WaterClass ×
ClimateBand × Modifiers`. On each catch the profile rolls four independent tables:
**Food · Junk · Treasure · Crate**. This is a generative matrix, not 100 hand-written
biome rows — every biome maps to a `(WaterClass, ClimateBand)` cell plus modifiers,
so the full per-biome coverage is a fill exercise over a small grid.

**Division of labor (important — keeps the job small):**
- **Food fish:** ride Aquaculture's existing biome assignment; we only **fix
  outliers** (no plains-lake pufferfish/squid). Small curation pass.
- **Junk / Treasure / Crate:** authored from scratch per cell via loot-table
  injection — this is the new content and the bulk of the matrix.

**Fish-pool gate.** Keep the implementation straightforward: biome/water-class decides
the fish pool, and the vanilla-style open-water check discourages puddle fishing. Do
not build a custom "real lake" water-volume detector unless playtesting proves puddle
fishing is exploitable. Irrelevant water should still feel alive, but it rolls mostly
junk, algae, tiny/common catches, or low-value food rather than full regional species.

**Roster doctrine.** The current catalog has 33 fish species. Keep the roster, but do
not make every species equally common or equally recipe-critical. Species are curated
into roles so variety happens without turning the inventory into homework:

| Role | Purpose | Inventory rule |
|------|---------|----------------|
| Common staples | Everyday food and bulk cooking | Tag recipes broadly (`freshwater_fish`, `ocean_fish`, `white_fish`, etc.) |
| Regional fish | Make rivers, lakes, wetlands, reefs, and oceans feel different | Weighted by biome; useful but not mandatory |
| Chef fish | Named ingredients for dishes worth planning around | Save-worthy, not spammed |
| Trophy/special fish | Rare catches that make the table/shop react | Named gates for strong buffs, high value, or quest asks |
| Weird fish | Collection, odd recipes, biome flavor | Low volume; avoid staple spam |

**Chef-special candidates.** The shared recipe handoff lives in
[RECIPE_BOOK.md](RECIPE_BOOK.md): tuna, Atlantic/Pacific halibut, arapaima,
tambaqui, piranha, red grouper, lionfish, jellyfish, and the shrooma variants are
candidate named gates. Common staples should usually feed broad recipe tags instead of
named gates.

### 4.1 WaterClass (9)

| Class | Where | Feel |
|-------|-------|------|
| `coast` | shallow ocean by land, beaches, docks | everyday, social, safe |
| `open_ocean` | ocean away from land | bigger species, map leads |
| `deep` | deep ocean variants, monument vicinity | rare species, relics, opt-in danger |
| `reef` | warm ocean, coral | colorful, tropical curios |
| `river` | flowing fresh water | freshwater staples, driftwood |
| `wetland` | swamp, mangrove, marsh, bog | murky catches, odd junk, curios |
| `lake` | inland still fresh | calm, homey, low drama |
| `cave` | dripstone/lush water, Alex's Caves, deep dark | pale/blind fish, cave relics, eerie |
| `exotic` | rare Still Life / structure-adjacent waters | rare flavor, keepsake bias |

### 4.2 ClimateBand (5)

`frozen · cold · temperate · warm · tropical`, derived from biome temperature.
**Serene Seasons shifts the band seasonally as flavor** (a temperate lake reads
`cold` in winter) — nudges the tables, never gates fishing.

### 4.3 Modifiers

| Modifier | Effect | Danger? |
|----------|--------|---------|
| `season` | spring run (food ↑), winter slow (rarer, cozier) | no |
| `weather:rain` | shorter catch interval (vanilla nod) | no |
| `weather:storm` | treasure/crate ↑ | **yes — opt-in** |
| `depth/dark` | rarer, eerie treasure bias | situational |
| `structure_near` | monument/shipwreck/Alex's landmark → crate & relic ↑ | destination |
| `night_event` | Tide Watch bump (see below) | chosen expedition |
| `tackle` | equipped hook/bait shifts the four tables toward a chosen build (§5.3) | no |

### 4.4 Table categories

Each cell defines four weighted pools:

- **Food** — species that end up on a plate (Aquaculture-assigned; outliers fixed).
- **Junk** — characterful, never annoying: driftwood, an old boot, a soggy map corner,
  a barnacled bottle, tangled kelp. Flavor that sells the place.
- **Treasure** — the outward hook: **map leads**, pearls, relic shards, trade goods,
  cooking inputs, decor. Uncommon.
- **Crate** — the jackpot roll. A fished-up crate item that opens a **curated bundle**
  (§5). Rare; boosted by `structure_near`, `storm`, and `night_event`.

### 4.5 Representative filled cells (pattern reference)

Full matrix is generated from these patterns. Examples:

**`coast · temperate` (the day-one default):**
- Food: cod, bass, herring, everyday Aquaculture coastal fish.
- Junk: driftwood, old boot, tangled kelp, barnacled bottle.
- Treasure: small trade goods, bait, the occasional nearby-shipwreck map lead.
- Crate: low chance; the friendly dockside jackpot.

**`lake · temperate` (calm, homey):**
- Food: freshwater staples — perch, bluegill, trout, carp.
- Junk: driftwood, lily pad, waterlogged stick, clay lump.
- Treasure: cooking inputs, minor trade goods; low treasure weight.
- Crate: very low; the lake is comfort, not a jackpot spot.

**`wetland · warm` (murky character):**
- Food: catfish, gar, tambaqui-type; frogs/odd bycatch as flavor.
- Junk: murky bottle, rotten reed, mud clump, algae.
- Treasure: swamp curios, dye-ish oddments, herbalist inputs.
- Crate: low-moderate; the "what did I just pull up" spot.

**`cave · cold` (eerie, a reason to fish underground):**
- Food: pale/blind cave fish, subterranean Aquaculture/cave species.
- Junk: bone, cave debris, dripstone shard, damp rag.
- Treasure: cave relics, glow oddments, deep map leads.
- Crate: moderate; caves reward the strange trip.

**`deep · any` + `structure_near` (the expedition payoff):**
- Food: deep species, prized fish.
- Junk: minimal.
- Treasure: relics, pearls, monument/Alex's landmark map leads.
- Crate: **highest** base weight — the deep is where the big hauls live, and it's
  opt-in danger by the contract (§7).

The full grid is authored in §4.6; the fish-outlier curation pass is §4.7.

### 4.6 The full matrix (9 × 5)

Every cell rolls four pools (Food · Junk · Treasure · Crate) as defined in §4.4.
**Food** rides Aquaculture's biome assignment (curated by the §4.7 outlier pass), so
it names the species that *belong* here; **Junk / Treasure / Crate** are authored from
scratch via loot injection (§11.1). Crate weights use one scale:
`very-low < low < low-moderate < moderate < moderate-high < high < highest`, and every
listed weight is the **base**: `structure_near`, `storm`, and `night_event` push it up
a tier (§4.3, §7). Item ids are given where a concrete pack item exists; the rest are
flavor targets for the datapack lane to bind.

Some `WaterClass × ClimateBand` combinations do not occur in generated terrain (a coral
`reef` is never `frozen`). Those cells are marked **degenerate** and fold to the nearest
real cell rather than being forced into an unnatural place — honest coverage over filler.

#### coast — everyday, social, safe

- **`coast · frozen`** (ice shelf, snowy beach, floe edge):
  - Food: pacific halibut, atlantic herring, pollock, pink salmon; minnow as tiny bycatch. No warm-water fish.
  - Junk: frost-brittle driftwood (`aquaculture:driftwood`), a cracked sea-ice shard, snow-crusted rope (`minecraft:string`), a lost mitten.
  - Treasure: a seal-scratched map corner (nearby-shipwreck lead), a cold-blue pearl, dried cod strips (cooking input), a walrus-ivory bead (trade good). Uncommon.
  - Crate: low — the friendly frozen-dock jackpot.
- **`coast · cold`** (rocky northern shore, kelp fringe):
  - Food: atlantic cod, atlantic herring, pollock, pink salmon; smallmouth bass at river mouths.
  - Junk: driftwood, a barnacled bottle, tangled kelp (`minecraft:kelp`), a splintered oar-tip.
  - Treasure: small trade goods, bait, a shipwreck map lead, a chipped nautilus shell.
  - Crate: low.
- **`coast · temperate`** (the day-one default, per §4.5):
  - Food: atlantic cod, smallmouth bass, atlantic herring, blackfish — everyday coastal fish.
  - Junk: driftwood, an old boot (`minecraft:leather_boots`), tangled kelp, a barnacled bottle.
  - Treasure: small trade goods, bait, the occasional nearby-shipwreck map lead.
  - Crate: low — the friendly dockside jackpot.
- **`coast · warm`** (sunlit sand, warm shallows):
  - Food: red grouper, blackfish, jellyfish, inshore tuna; atlantic cod thinning out.
  - Junk: sun-bleached driftwood, a cracked conch, a palm-frond raft scrap, a warm-water jelly wisp.
  - Treasure: sellable shells, a reef-edge map lead, a sea pickle (cooking input), a bright glass bead.
  - Crate: low-moderate — warmer coasts draw more traffic.
- **`coast · tropical`** (mangrove/jungle shore, lagoon mouth):
  - Food: red grouper, jellyfish, lionfish on the reef fringe, goldfish in brackish pools.
  - Junk: a coconut husk, a bamboo raft scrap (`minecraft:bamboo`), a bright algae mat (`aquaculture:algae`), a cracked painted float.
  - Treasure: a pretty coral fan (decor), a pearl, tropical trade beads, a mulberry-stained note (map lead).
  - Crate: low-moderate.

#### open_ocean — bigger species, map leads

- **`open_ocean · frozen`** (frozen-ocean surface):
  - Food: pacific halibut, pollock, atlantic herring; blackfish running deeper.
  - Junk: a floe splinter, iced rigging, a gull-picked carcass (`aquaculture:fish_bones`).
  - Treasure: a shipwreck-under-ice map lead, a whale-ivory oddment, a cold pearl.
  - Crate: low-moderate — the open ice is lonely but rewards the trip out.
- **`open_ocean · cold`**:
  - Food: atlantic cod, pollock, atlantic herring, atlantic halibut; tuna at the warm edge.
  - Junk: driftwood, a snapped fishing line (`aquaculture:fishing_line`), a waterlogged crate slat, a lost buoy.
  - Treasure: a shipwreck map lead, a nautilus shell, sellable oddments.
  - Crate: moderate.
- **`open_ocean · temperate`**:
  - Food: atlantic cod, blackfish, tuna, pink salmon.
  - Junk: driftwood, a tin can (`aquaculture:tin_can`), tangled kelp, a drifting buoy.
  - Treasure: shipwreck and monument map leads, pearls, trade goods.
  - Crate: moderate — open water is where the leads live.
- **`open_ocean · warm`**:
  - Food: tuna, red grouper, jellyfish, blackfish.
  - Junk: a sun-bleached plank, a jelly wisp, a frayed net float.
  - Treasure: reef and monument map leads, pearls, bright trade beads.
  - Crate: moderate.
- **`open_ocean · tropical`**:
  - Food: tuna, red grouper, jellyfish, lionfish over the deep reef.
  - Junk: a coconut husk, a bright algae raft, a cracked float.
  - Treasure: a coral-atoll map lead, a luminous pearl, exotic trade goods; a thrasher tooth (`upgrade_aquatic:thrasher_tooth`) rarely.
  - Crate: moderate-high — warm open water trends toward the reef/monument payoff.

#### deep — rare species, relics, opt-in danger

*Junk is minimal in every `deep` cell (nothing floats this far down); Treasure and Crate
carry the weight. Crate is `high` base and `highest` with `structure_near` — the deep is
where the big hauls live, and it is opt-in danger by the contract (§7).*

- **`deep · frozen`**:
  - Food: pacific halibut, atlantic halibut, pollock, blackfish — prized cold-deep fish.
  - Junk: minimal — a single crushed can, a picked bone.
  - Treasure: relic shards (`upgrade_aquatic:predator_pottery_sherd`), a heart-of-ice pearl, deep map leads, a thrasher tooth.
  - Crate: high (highest with `structure_near`).
- **`deep · cold`**:
  - Food: atlantic halibut, atlantic cod, tuna, pollock — the prized cold catch.
  - Junk: minimal — a bone, a rusted hook.
  - Treasure: relic shards, pearls, monument/shipwreck map leads, a music-disc fragment (`upgrade_aquatic:disc_fragment_atlantis`).
  - Crate: high (highest with `structure_near`).
- **`deep · temperate`**:
  - Food: tuna, atlantic halibut, blackfish, prized deep fish.
  - Junk: minimal.
  - Treasure: relics, pearls, monument map leads, a predator pottery sherd.
  - Crate: high (highest with `structure_near`).
- **`deep · warm`**:
  - Food: tuna, red grouper, blackfish, prized warm-deep fish.
  - Junk: minimal.
  - Treasure: relics, pearls, warm-monument map leads, a thrasher tooth.
  - Crate: high (highest with `structure_near`).
- **`deep · tropical`**:
  - Food: tuna, red grouper, lionfish, prized deep-reef fish.
  - Junk: minimal.
  - Treasure: coral-vault relics, a luminous pearl, ocean-monument map leads.
  - Crate: high (highest with `structure_near` — the expedition payoff of §4.5).

#### reef — colorful, tropical curios (the curio box, not a jackpot)

- **`reef · frozen`** — **degenerate**; coral does not form in frozen water. Resolves to `coast · frozen` / `open_ocean · frozen`.
- **`reef · cold`** — **degenerate**; resolves to `coast · cold`. (Cool rock/sponge beds, if any, borrow the `coast · cold` pools with a small colorful-curio bump.)
- **`reef · temperate`** — rare cool sponge/rock beds; resolves to `coast · temperate` with a curio bump: add a live coral fan and a colorful shell to Treasure, hold Crate at `low`.
- **`reef · warm`**:
  - Food: red grouper, lionfish, jellyfish; tuna at the drop-off.
  - Junk: broken coral rubble (dead coral fans as junk-tier), a bright algae tuft, a cracked shell, a snapped snorkel-reed.
  - Treasure: live coral fans (`upgrade_aquatic:*_coral_fan`, decor), pearls, a sea pickle, tropical trade beads, colorful curios. Uncommon; leans decor.
  - Crate: moderate — the reef pays in variety more than jackpots.
- **`reef · tropical`**:
  - Food: lionfish, red grouper, jellyfish; goldfish in the lagoon shallows.
  - Junk: coral rubble, a bright algae mat, a coconut husk, a painted float.
  - Treasure: prize coral fans, a luminous pearl, exotic beads, a reef map lead.
  - Crate: moderate-high.

#### river — freshwater staples, driftwood (comfort water; Crate stays low)

- **`river · frozen`** (frozen river):
  - Food: brown trout, rainbow trout, pink salmon, minnow. No warm-water fish.
  - Junk: driftwood, an ice-snapped twig, a frozen reed, a clay lump (`minecraft:clay_ball`).
  - Treasure: a driftwood-carved trinket, an upstream map corner, cooking herbs.
  - Crate: very-low.
- **`river · cold`**:
  - Food: brown trout, rainbow trout, muskellunge, smallmouth bass, pike (`upgrade_aquatic:pike`), minnow.
  - Junk: driftwood, a waterlogged stick, a mossy pebble, a lost fishing float.
  - Treasure: cooking inputs, minor trade goods, a river-worn agate.
  - Crate: very-low.
- **`river · temperate`**:
  - Food: smallmouth bass, perch (`aquaculture:perch` / `upgrade_aquatic:perch`), carp, pike, minnow.
  - Junk: driftwood, a lily pad (`minecraft:lily_pad`), a waterlogged stick, a clay lump.
  - Treasure: cooking inputs, trade oddments, a message in a bottle (`aquaculture:message_in_a_bottle`, upstream lead).
  - Crate: very-low.
- **`river · warm`** (savanna / jungle-edge river):
  - Food: bayad, boulti, capitaine, synodontis, catfish, gar, carp.
  - Junk: driftwood, a reed bundle, a cracked gourd, a muddy stick.
  - Treasure: savanna trade beads, herbalist inputs, an upriver map lead.
  - Crate: low — the exotic-river surprise.
- **`river · tropical`** (jungle river):
  - Food: arapaima, tambaqui, piranha, goldfish, catfish, gar.
  - Junk: a liana scrap, a bamboo splinter, a bright algae tuft, a piranha-chewed float.
  - Treasure: a jungle-temple map lead, cocoa/mulberry cooking input, a carved idol trinket, a bright feather.
  - Crate: low-moderate — jungle rivers hint at temples.

#### wetland — murky catches, odd junk, curios (the "what did I pull up" water)

- **`wetland · frozen`** — **degenerate** (frozen bog is rare and barely open water); resolves to `lake · frozen` with a murk tint.
- **`wetland · cold`** (cool marsh/bog):
  - Food: carp, catfish, minnow, bluegill.
  - Junk: a murky bottle, a rotten reed, a mud clump, algae.
  - Treasure: bog curios, peat-stained oddments, herbalist inputs.
  - Crate: low.
- **`wetland · temperate`** (swamp):
  - Food: catfish, gar, carp, bluegill, minnow; frog bycatch as flavor.
  - Junk: a murky bottle, a rotten reed, a mud clump, algae, a slick of ink (`minecraft:ink_sac`).
  - Treasure: swamp curios, dye-ish oddments (herbalist inputs), a witch-hut map corner.
  - Crate: low-moderate — the "what did I just pull up" spot.
- **`wetland · warm`** (mangrove/marsh, per §4.5):
  - Food: catfish, gar, tambaqui, carp, boulti; frogs/odd bycatch as flavor.
  - Junk: a mangrove-root scrap, a murky bottle, a mud clump, a tangled propagule.
  - Treasure: swamp curios, dye oddments, herbalist inputs, a mud-caked relic shard.
  - Crate: low-moderate.
- **`wetland · tropical`** (jungle marsh, mangrove channels):
  - Food: tambaqui, arapaima in sluggish channels, piranha, catfish, gar.
  - Junk: a propagule tangle, a bright algae mat, a liana scrap, a chewed float.
  - Treasure: an idol trinket, exotic dye, a jungle map lead, herbalist inputs.
  - Crate: low-moderate.

#### lake — calm, homey, low drama (comfort, not a jackpot spot; Crate very-low)

- **`lake · frozen`** (ice-fishing feel):
  - Food: muskellunge, brown trout, pink salmon, minnow.
  - Junk: driftwood, a snow-crusted stick, a lost auger bit, a clay lump.
  - Treasure: cooking inputs, a frozen trinket, minor trade goods.
  - Crate: very-low.
- **`lake · cold`**:
  - Food: muskellunge, brown trout, rainbow trout, perch, minnow.
  - Junk: driftwood, a lily pad, a waterlogged stick, a mossy pebble.
  - Treasure: cooking inputs, minor trade goods.
  - Crate: very-low.
- **`lake · temperate`** (calm, homey, per §4.5):
  - Food: perch, bluegill, brown/rainbow trout at inflows, carp, minnow.
  - Junk: driftwood, a lily pad, a waterlogged stick, a clay lump.
  - Treasure: cooking inputs, minor trade goods; low treasure weight.
  - Crate: very-low — the lake is comfort, not a jackpot.
- **`lake · warm`**:
  - Food: carp, bluegill, catfish, goldfish, minnow.
  - Junk: driftwood, a reed, a warm-water algae mat, a sun-cracked bowl (`minecraft:bowl`).
  - Treasure: cooking inputs, trade oddments, a bright pebble.
  - Crate: very-low.
- **`lake · tropical`** (jungle pool):
  - Food: goldfish, arapaima in large pools, tambaqui, catfish, piranha at the edges.
  - Junk: a liana scrap, a bright algae tuft, a bamboo splinter, a lily pad.
  - Treasure: a temple map corner, cocoa cooking input, a carved trinket.
  - Crate: low — jungle pools carry a little mystery.

#### cave — pale/blind fish, cave relics, eerie (caves reward the strange trip; Crate moderate)

- **`cave · frozen`** (glaciated / ice-cave pools):
  - Food: pale pollock, blind minnow, cave-pale trout.
  - Junk: a bone (`minecraft:bone`), a dripstone shard, a damp rag, a cracked ice splinter.
  - Treasure: cave relics, glow oddments (`minecraft:glow_ink_sac` / glowstone dust), deep map leads.
  - Crate: moderate.
- **`cave · cold`** (dripstone, per §4.5):
  - Food: pale/blind cave fish, subterranean Aquaculture/cave species.
  - Junk: a bone, cave debris, a dripstone shard, a damp rag.
  - Treasure: cave relics, glow oddments, deep map leads.
  - Crate: moderate — caves reward the strange trip.
- **`cave · temperate`**:
  - Food: pale cavefish, blind minnow, blackfish stragglers in flooded shafts.
  - Junk: a bone, a mossy-cobble scrap, a dripstone shard, a lost torch stub.
  - Treasure: cave relics, an amethyst-shard oddment, a deep map lead, an abandoned-mine trinket.
  - Crate: moderate.
- **`cave · warm`** (lush caves):
  - Food: pale catfish, blind gar, glow-tinted minnow.
  - Junk: a spore-damp moss clump, a glow-berry husk, a dripleaf scrap, a bone.
  - Treasure: lush relics, glow berries (`minecraft:glow_berries`, cooking input), a moss-grown trinket, a deep map lead.
  - Crate: moderate — lush pools feel generous.
- **`cave · tropical`** (lush caves under jungle):
  - Food: pale arapaima (rare), blind catfish, glow-tinted goldfish.
  - Junk: a vine scrap, a glow-spore mat, a dripleaf, a bone.
  - Treasure: an overgrown idol trinket, glow berries, a jungle-deep map lead, a luminous pearl.
  - Crate: moderate-high — the strangest pools in the world.

#### exotic — rare flavor, keepsake bias (defined by place-rarity; the band only tints flavor)

- **`exotic · frozen`** (glacial tarn, ice-spike pool):
  - Food: an off-band trophy trout, pacific halibut oddity. No shrooma (mushroom is warm).
  - Junk: minimal — an iridescent shard, a curious frozen bloom.
  - Treasure: keepsake trinkets, a rare pearl, a one-off relic shard, a decor curio. Keepsake-biased.
  - Crate: low-moderate, keepsake-biased.
- **`exotic · cold`**:
  - Food: a trophy cold-water fish (muskellunge/halibut oddity), blackfish.
  - Junk: minimal — an iridescent oddment.
  - Treasure: keepsakes, commemorative decor (a blank fish mount, `aquaculture:*_fish_mount`), a rare trade good, a relic shard.
  - Crate: low-moderate, keepsake-biased.
- **`exotic · temperate`** (Still Life special pools):
  - Food: an off-band trophy fish, blackfish, a muskellunge oddity.
  - Junk: minimal — an iridescent oddment.
  - Treasure: keepsakes, commemorative decor, a rare trade good, a relic shard.
  - Crate: moderate, keepsake-biased.
- **`exotic · warm`**:
  - Food: a red-grouper trophy, goldfish, a lionfish oddity.
  - Junk: minimal — a bright curio shell.
  - Treasure: keepsakes, bright decor, a pearl, a rare trade good.
  - Crate: moderate, keepsake-biased.
- **`exotic · tropical`** (mushroom-fields shore — the only real home of the shroomas):
  - Food: brown shrooma, red shrooma, goldfish; red grouper offshore.
  - Junk: mycelium-damp driftwood, a spore mat, a curious painted shell.
  - Treasure: a shrooma-spore keepsake, a mushroom-island map lead, a rare pearl, a decor curio.
  - Crate: moderate — the strangest shore in the world rewards the pilgrimage.

### 4.7 Fish-outlier fix list

Food fish ride Aquaculture's biome assignment; this pass is the **curation** that makes the
grid feel right, implemented via `aquaculture:biome_tag_check` include/exclude predicates in
the fish-table override (§11.1). The rule of thumb: **saltwater and freshwater never mix,
tropical fish only appear `warm`+, cold-water fish only `cold`/`frozen`, and the shroomas
live only on mushroom fields.** Each row below says where a species belongs and where it must
be excluded when the default tags over-reach.

| Species | Belongs (cells) | Remove from | Note |
|---------|-----------------|-------------|------|
| jellyfish | `coast`/`open_ocean`/`reef`/`deep` at `temperate`–`tropical` | all freshwater; `frozen` ocean | saltwater, warm-leaning; the classic "no jelly in a plains lake" fix |
| lionfish (UA) | `reef`/`coast`/`open_ocean`/`deep` at `warm`–`tropical` | all freshwater; `cold`/`frozen` | tropical reef fish only |
| red grouper | `coast`/`open_ocean`/`reef`/`deep` at `warm`–`tropical` | all freshwater; `cold`/`frozen` | warm ocean only |
| tuna | `open_ocean`/`deep` (all bands); `coast`/`reef` inshore at `warm`+ | all freshwater; shallow `lake`/`river` | big open-water fish; not a puddle catch |
| pacific halibut | `open_ocean`/`deep`/`coast` at `frozen`–`cold` | `warm`/`tropical`; all freshwater | cold-deep ocean |
| atlantic halibut | `open_ocean`/`deep` at `cold`–`temperate` | `tropical`; all freshwater | cold/temperate ocean |
| atlantic cod, atlantic herring, pollock | `coast`/`open_ocean`/`deep` at `frozen`–`temperate` | `warm`/`tropical`; all freshwater | cold/temperate ocean staples |
| pink salmon | ocean/`coast` at `frozen`–`cold`; may run up `cold`/`frozen` `river` | `warm`/`tropical`; `lake`/`wetland` | anadromous; keep the cold-river run |
| blackfish | `coast`/`open_ocean`/`deep` (broad, temperate-leaning) | all freshwater | general ocean fish; ocean-only |
| brown trout, rainbow trout | `river`/`lake` at `frozen`–`cold` | `warm`/`tropical`; all saltwater | cold freshwater |
| muskellunge | `lake`/`river` at `frozen`–`cold` | `warm`/`tropical`; all saltwater | cold-lake predator |
| arapaima, tambaqui, piranha | `river`/`wetland`/`lake` at `tropical` (jungle) | all saltwater; `temperate`–`frozen`; plains `lake` | jungle freshwater only |
| bayad, boulti, capitaine, synodontis | `river`/`wetland` at `warm` (savanna) | all saltwater; `cold`/`frozen`; temperate plains | warm savanna rivers |
| catfish, gar | `wetland`/`river` at `temperate`–`tropical`; `warm` `lake` | all saltwater; `cold`/`frozen`; open temperate `lake` | warm swamp/river bottom fish |
| carp, bluegill, perch, smallmouth bass, pike (UA), minnow | temperate freshwater (`river`/`lake`/`wetland`) | all saltwater | staples; minnow is fine broadly as tiny bycatch |
| goldfish | `warm`/`tropical` still fresh (`lake`, brackish `coast`/`reef` lagoon) | `cold`/`frozen`; open ocean | warm still water |
| brown shrooma, red shrooma | `exotic · tropical` only (mushroom fields) | **everywhere else** | mushroom-island exclusive; never a normal catch |
| vanilla pufferfish, tropical fish, squid | (out of the fish pool for New Haven cells) | **all freshwater and all `cold`/`frozen` cells** | the literal "no pufferfish in a plains lake" fix; keep only in `warm`/`tropical` saltwater if surfaced at all |

The **fish-pool gate** (§4, "irrelevant water rolls mostly junk/algae/tiny catches") still
applies on top of this table: a puddle in any cell yields the low-value tail, not the full
regional roster.

---

## 5. The reward economy

Rare = **useful + memorable + social**, never best-in-slot. Every catch feeds a
different pillar of the pack.

| Tier | Contents | Feeds |
|------|----------|-------|
| Food | edible fish | ocean-to-plate, year-round anchor |
| Trade goods | sellable oddments | shop / Hearthfolk economy |
| Utility | bait, lures, (later) buckets | the fishing loop itself |
| Treasure | map leads, pearls, relic shards, decor | **exploration** — points you outward |
| **Crate (jackpot)** | curated bundle, the reveal moment | the social "everyone reacts" beat |
| Keepsake | trophies, commemorative decor | the "world accumulates memory" pillar |

### 5.1 The Neptune resolution (decided)

- **Remove** Neptune's Armor from Upgrade Aquatic + ocean-monument loot via a loot
  datapack.
- **Replace** the chase with curated crates from the tiers above — the same "rare
  chest" excitement, without a best-in-slot armor set warping progression.
- When Scuba Gear ports (§6), it slots into the **same loot-swap datapack** as the
  aspirational deep-diving reward. Until then the crates carry the rare payoff.
- **Aquaculture Neptunium** gear is toned down in config so fishing doesn't mint
  best-in-slot tools either.

### 5.2 Crate contents

A fished-up crate opens a weighted, curated bundle drawn from Utility / Treasure /
Keepsake, biased by the cell that dropped it (a `deep + structure_near` crate leans
relics + map leads; a `coast` crate leans bait + trade goods + decor). No armor.

### 5.3 The rod — tackle as expression

Aquaculture's rod/hook/bait system is a knob we'd otherwise waste. Used well it turns
fishing from "a loot table you stand next to" into **a loadout you build** — the
craft-of-fishing layer. Progression is **horizontal (which loadout), not vertical
(bigger number)**: your build declares what kind of fisher you are tonight.

**Rod tiers = convenience, not luck.** Iron → Gold → Diamond → Neptunium buy
durability + the hook/bait slots, never better loot. The **plain rod stays fully
viable** — tackle is optimization and flavor, never an entry fee. Neptunium rod is a
toned-down cozy capstone.

**Hooks = playstyle builds, mapped onto the reward tiers (§5).** Curate Aquaculture's
hook roster (audit exact list at assembly) so each hook biases the catch toward one
tier — this is the `tackle` modifier in §4.3:

| Build | Hook biases toward | Serves |
|-------|--------------------|--------|
| Provisioner | multi-catch / food volume | feeding the settlement, Harvest Feast |
| Treasure-hunter | treasure & crate, less food | the jackpot/casino loop |
| Collector | rare-species / variant odds | catalog completion, show-off |
| Tidy | junk reduction / quality | inventory sanity (catch-sink doctrine) |
| Deep/Heavy | bottom & deep species | monument/cave expeditions |

**Bait = effort + cross-lane economy.** Bait is the "put in effort for better odds"
lever, and it ties fishing to other lanes: worms from tilling (farming), scraps from
cooking, guts from fish. Cooking/farming feed fishing feed cooking. Bait is also a
Utility crate-reward, where rare lures live.

**Lures/hooks are the home for "game-changing utility rewards."** Game-changing is
allowed on the **capability/prestige** axes, never combat (§5). A legendary lure that
guarantees a catalog-new species, a prestige rod skin, a rare hook that fishes an
unusual place — jaw-dropping *and* not best-in-slot. The rod is where "rare =
game-changing but not overpowered" actually lives.

**Tackle box = inventory relief.** Hooks and bait live in the tackle box, off the main
bar — reinforcing the catch-sink doctrine (§5.4).

**Guardrails:** vanilla rod always viable (no must-have hook); audit the roster to cut
combat/off-theme hooks (mob-pulling, lava gimmicks) and tone the grindy endgame tiers;
rod tiers stay convenience, never luck.

### 5.4 Inventory & the catch sink

Variety happens at the moment of the catch, then leaves your bag. Two-part doctrine so
generous catches never clog inventory:

1. **Log it, don't hoard it.** Collection is a persistent **catalog/dex** that logs a
   species the first time it's caught; the *Full Catalog* server quest reads the dex,
   not physical fish. Roaming fills your catalog, not your inventory.
2. **Every catch has a fast way out.** The ocean-to-plate loop is the sink, widened:
   **cook** (tag-based recipes — every fish tagged `#fish` so species is flavor not a
   sorting chore), **preserve** (dry/smoke for winter), **sell** (stands), **store**
   (labeled drawers), **haul** (filtered backpack/creel), **void** (junk → Trash Cans).

A bulging fish bag means you've been fishing all over — that's the loop working (sail
out → come home to cook and store). Lean into it *gently*: generous catches that pull
you home, never punished — good early storage, wide sinks, catalog-not-hoard.

---

## 6. The place — progression & traversal

- **Ships day one (decided).** Small Ships with a cheap, early recipe. Sailing is not
  gated behind monuments — the ocean is the map from the first session.
- **Ships are livable sea vessels, not war machines.** The ship fantasy is a small
  working place: sleep, store, fish from deck, carry trip supplies, haul goods when the
  voyage calls for it, and make a long coastline feel reachable. Favor deck utility,
  lanterns, barrels, maps, bedrolls, and modest storage over weapons. Cargo hauling is
  one use case; the broader role is giving players a believable reason to live with the
  sea instead of treating boats as disposable taxis.
- **Long voyages are desirable (locked).** Tune Small Ships so a 5k-10k block sea route is a
  satisfying adventure, not a punishment. Boats should be fast enough that players pick
  the ocean for discovery, island hopping, monuments, shipwrecks, and coastal towns
  instead of defaulting to Nether portals for every long shot. The target is
  vanilla-plus comfort: long enough to feel like travel, short enough that people say
  "let's sail there".
- **First ship must not be lead-gated (decided).** Small Ships' default recipes cost
  4 leads for a first cog (sail needs 2, the hull 2 more), which accidentally gates
  day-one sailing behind slime or wandering-trader luck. At assembly, override the
  sail/ship recipes to use rope or string instead — Farmer's Delight rope is the
  natural fit, plain string the fallback. Wood and wool stay as the real cost.
- **Cannons: keep, defanged (decided).** Terrain destruction off
  (`shipGeneralCannonDestruction = 0`); with that, cannons stay in as optional fun
  rather than being stripped. The players enjoyed Sea of Thieves, and a working deck
  gun scratches that itch. To earn a permanent spot they need a use or two — shooting
  sea threats on expeditions, naval games/target events, festival volleys — otherwise
  they're flavor. Still no ship-PvP loop, no required naval combat progression, and no
  ordinary-sea harassment; they must never become the point of the lane.
- **Destinations, not hazards.** YUNG's monuments and Alex's Caves are places you
  *choose* to go; the commute across open water stays safe.
- **Underwater traversal without Scuba (decided).** Vanilla breathing bridges the
  gap: turtle shell / Respiration / water-breathing potions, with the **conduit as
  the aspirational mid-game unlock** tied to the *Heart of the Sea* quest. This turns
  the Scuba gap into intended progression rather than a hole.
- **Scuba Gear = post-launch upgrade.** When the port lands it becomes the deep-dive
  reward via the §5.1 loot swap.

## 7. The cozy/threat contract

One rule the whole dynamic hangs on: **ordinary dock fishing and early sailing are
always safe.** Threat is authored *in* only where the player opts:

- `deep`, `structure_near`, `cave` cells may spawn scoped hostiles.
- `weather:storm` and `night_event` raise stakes **and** rewards together.
- Shallow / `coast` / `lake` / `river` cells never spawn fishing-hostile mobs from
  this layer.
- GraveStone (henkelmax) keeps even the risky nights non-punishing (no corpse-run at
  sea) — grave at death point, dive-to-grave + Xaero waypoint recovery (SURVIVAL_SPEC §5.4).
- Dark Waters storms stay deferred until proven not to make the sea hostile.

**Tide Watch** is one expression of the `night_event` modifier — an opt-in coastal
night where crate rates spike and a tend/defend beat runs (vanilla turtle-egg
defense is the seed). It is *a* use of this contract, not the point of the lane;
speccing it in detail is deferred.

---

## 8. What we author vs. what mods supply

| Authored (this layer) | Mechanism | Supplied by mods |
|-----------------------|-----------|------------------|
| Regional junk/treasure/crate tables (§4) | loot datapack | fish species, catch mechanic |
| Fish-outlier fixes | Aquaculture config / tags | biome fish assignment |
| Fish cook direct (no fillet) | KubeJS / config | cooking (FD, Ocean's Delight) |
| Neptunium tone-down + Neptune swap (§5.1) | config + loot datapack | UA loot, Aquaculture gear |
| Reward tiers + crate contents (§5) | loot datapack | crate item |
| Hook roster curation + tackle-as-modifier (§5.3) | config / KubeJS | rod/hook/bait system |
| Bait recipes tying to farming/cooking (§5.3) | recipe datapack | bait items |
| Tag-based cooking (`#fish`) + catalog/dex (§5.4) | tags + datapack/KubeJS | fish items, cooking |
| Scoped ocean threats (§7) | spawn datapack / KubeJS | mob entities |
| Conduit-as-bridge progression (§6) | quest wiring | vanilla conduit, breathing |
| Quest reward vocabulary (§9) | FTB Quests | quest framework |

## 9. Resolved lane-02 decisions

| Decision | Resolution |
|----------|-----------|
| Fishing minigame (Stardew Fishing) | **Cut** — contradicts the vanilla-rhythm pillar |
| Ship availability | **Day one** — cheap early Small Ships recipe |
| Ship role | **Livable sea vessel** — travel, fishing, social trips, modest cargo, and exploration; weapons are not a launch pillar |
| Neptune's Armor | **Swapped out** via loot datapack → curated crates |
| Scuba Gear | **Deferred** — conduit/vanilla breathing bridges at launch |
| Rare-reward direction | Tiered, useful+memorable, no best-in-slot (§5) |
| Base engine | **Aquaculture 2, ultra-customized** + a clutch ring (§3.5) — leaning locked |
| Rod/tackle system | **In** — loadout-as-expression, horizontal not vertical (§5.3) |

Feel-test (not launch blockers): **Fishing Real** (living water — must enrich, not
imply empty lakes), **Unusual Fish** (variety/vibe), **Fish of Thieves** (collectible
variants — verify a real 1.21.1 NeoForge build first). **Alex's Caves** is a hard boot
gate — unofficial port; must generate and boot clean on the dedicated server or it's
cut.

## 10. Quest wiring (lane 08 handoff)

- Fishing chapter (First Cast → Rare Catch): **Crate Hauler / Rare Catch point at the
  §5 crate rewards** — never at removed Neptune gear. Keep quest text in lockstep with
  the loot datapack.
- Ocean chapter: re-anchor **Gear Down / Heart of the Sea** on the vanilla-breathing →
  conduit path (§6). **Set Sail stays ungated.**
- Server quests (*Full Catalog*, *Deep Charter*) depend on the mod set + fish tables
  locking — don't finalize their task lists until Alex's Caves clears its gate.

## 11. Open questions & spikes

1. **Aquaculture loot-injection surface (spike result):** confirmed on Aquaculture
   1.21.1-2.7.21: vanilla `minecraft:gameplay/fishing` is injected in code with three
   Aquaculture loot tables (`aquaculture:gameplay/fishing/fish`, `junk`, `neptunium`),
   and those tables are datapack-editable and biome-aware through the mod's custom
   `aquaculture:biome_tag_check` loot condition. Source trail: upstream
   `AquaLootTables.java` appends those nested tables to the vanilla `main` pool;
   `data/aquaculture/loot_table/gameplay/fishing/fish.json` and `junk.json` show ordinary
   loot-table JSON using `aquaculture:biome_tag_check`; `BiomeTagCheck.java` /
   `BiomeTagPredicate.java` expose include/exclude biome-tag predicates; `AquaConfig.java`
   only exposes broad options such as fillet JEI visibility, fish spawn depth, Neptunium
   item/armor recipe toggles, bounty injection, and bounty rarity. NeoForge biome
   modifiers also place visible Aquaculture fish entities by biome tags, but that is spawn
   flavor, not the fishing catch roll.

   **Recommended implementation path:** ship v1 as a datapack-first override of
   `aquaculture:gameplay/fishing/fish`, `junk`, `neptunium`, plus recipe/tag overrides:
   fix fish outliers, disable or replace Neptunium bounty, direct-cook fish, and author a
   small curated `junk`/crate baseline. Do **not** try to force the full §4 matrix into
   Aquaculture's three fixed nested tables. For `WaterClass × ClimateBand` food/junk/
   treasure/crate rolls, add a thin server-side catch wrapper later (KubeJS if it exposes
   a reliable fishing-loot event and equipped rod/tackle data; otherwise a small custom
   mod) that maps biome tags/explicit biome IDs to the catch profile, rolls New Haven's
   four tables, and can read tackle/season/weather/structure modifiers (§4.3, cross-refs
   spike 6).

   **First smoke test:** in a dedicated-server prototype with Aquaculture only plus the
   New Haven datapack, override one obvious fish entry and the Neptunium table, then fish
   20-30 open-water catches in two contrasting biome tags. Pass if the override wins,
   ordinary vanilla/Aquaculture fishing still works, Neptunium no longer appears, and no
   client-only mod is required. Escalate to KubeJS/custom code only after that datapack
   pass proves the baseline.
2. **Biome → cell mapping (resolved — see §11.2):** resolve each Still Life biome to
   `(WaterClass, ClimateBand)` via an **explicit biome-ID mapping table**, not purely
   biome tags. Full table + rationale in §11.2.
3. **Serene Seasons band shift (resolved — no native predicate):** SS 10.1.0.3
   ships **no loot conditions or loot predicates** (jar inspection confirmed:
   `SereneSeasons-neoforge-1.21.1-10.1.0.3.jar` contains zero `*Condition*` or
   `*Predicate*` classes; its only data file is `loot_table/block/season_sensor.json`).
   The seasonal band shift (§4.2) therefore **cannot** be wired via a native
   datapack predicate from SS alone. Implementation path: read the current season at
   catch time via `SeasonHelper.getSeasonState(level)` (SS Java API — public, in
   `sereneseasons/api/season/SeasonHelper.class`) from either a KubeJS fishing event
   or the thin custom catch-wrapper already called for in §11.1. The band shift
   stays dormant until that wrapper exists; the v1 datapack-only smoke (already
   landed) is unaffected.
4. **Crate item mechanic (resolved — see §11.4):** reuse `aquaculture:lockbox` as the
   crate vehicle, overriding its loot table via datapack. Custom item rejected.
5. **Scoped spawns without harassment:** validate that `deep`/`structure_near` spawn
   rules never leak hostiles into adjacent shallow water (§7).
6. **Tackle as a loot modifier:** can Aquaculture's equipped hook/bait be read at catch
   time to bias our loot roll (§4.3 `tackle`), or does that need a KubeJS wrapper too?
7. **Fish of Thieves 1.21.1:** confirm a shippable NeoForge build exists — its variant
   collection is the linchpin for the catalog/show-off fantasy.
8. **Boat pace check-in:** after the server has real playtime, ask players whether sea
   voyages feel like chosen adventures or chores — are people still picking the ocean
   over Nether portals for long discovery runs? Adjust the km/h targets (§6, config.md)
   from that answer; the lock is on the direction, not the exact numbers.
9. **Cannons keep-or-cut:** with terrain destruction off (§6), do defanged cannons
   actually get used and enjoyed (sea threats, naval games, festival volleys), or do
   they just sit there? Sea of Thieves nostalgia says keep; playtest decides. If they
   find no use, drop the recipes post-launch rather than pre-emptively.

### 11.2 Biome → cell mapping (resolved)

**Decision: an explicit biome-ID mapping table, not biome tags.** Still Life ships
~106 non-standard biome IDs (`still_life:*`) that do not consistently carry the
vanilla/common climate and ocean tags a tag-only resolver would rely on
(`c:is_warm_ocean`, `minecraft:is_river`, `c:is_swamp`, etc.). A tag-driven lookup
would leave most Still Life biomes falling through to a default cell. The datapack /
catch wrapper (§11.1) therefore resolves a fished-in biome to `(WaterClass,
ClimateBand)` by looking it up in the table below, keyed on the full biome ID; the
few tag-reachable cells (`reef`, and the vanilla warm/lukewarm oceans) stay on the
tag path. This mapping is the design record the implementation spike binds against —
whether it ships as a JSON config the wrapper reads or as an
`aquaculture:biome_tag_check`-style predicate set is an implementation choice, but the
resolved `(WaterClass, ClimateBand)` for every active biome is fixed here.

**Scope:** all 109 biomes present in the locked seed's `possible_biomes` scan
(seed `424015194276`, 40k world; `seed-test/climate-424/424015194276.json`), sorted
alphabetically with `minecraft:` biomes first, then `still_life:`. Every biome gets a
row — land biomes resolve to `lake` + their climate band, which is valid because
players can fish ponds and lakes inside those biomes.

**WaterClass** is the biome's *dominant* fishable water body: `*_deep_ocean` → `deep`,
`*_shallow_ocean` and `*_beach` → `coast`, `*_river` → `river`,
`*_wetlands`/`*_marsh`/`*_swamp`/`bog`/`fen`/`mire`/`mangrove_*` and
`flooded_grasslands`/`flooded_savanna` → `wetland`, the cave biomes → `cave`, and every
other land biome → `lake` (the inland-still-water fallback). **ClimateBand** is derived
from the biome's Still Life climate intent (`frozen · cold · temperate · warm ·
tropical`); Serene Seasons shifts the band seasonally at runtime as flavor (§4.2, §11.3),
which this static table does not encode.

| biome_id | WaterClass | ClimateBand |
|----------|-----------|-------------|
| `minecraft:deep_dark` | `cave` | `cold` |
| `minecraft:dripstone_caves` | `cave` | `cold` |
| `minecraft:lush_caves` | `cave` | `warm` |
| `still_life:alpine_heathlands` | `lake` | `temperate` |
| `still_life:alpine_plains` | `lake` | `temperate` |
| `still_life:alpine_tundra` | `lake` | `cold` |
| `still_life:arctic_beach` | `coast` | `frozen` |
| `still_life:arctic_deep_ocean` | `deep` | `frozen` |
| `still_life:arctic_desert` | `lake` | `frozen` |
| `still_life:arctic_desert_basin` | `lake` | `frozen` |
| `still_life:arctic_river` | `river` | `frozen` |
| `still_life:arctic_shallow_ocean` | `coast` | `frozen` |
| `still_life:arctic_wetlands` | `wetland` | `frozen` |
| `still_life:arid_beach` | `coast` | `warm` |
| `still_life:arid_desert` | `lake` | `warm` |
| `still_life:arid_highlands` | `lake` | `warm` |
| `still_life:barren_arctic_desert` | `lake` | `frozen` |
| `still_life:barren_caves` | `cave` | `cold` |
| `still_life:barren_mediterranean_highlands` | `lake` | `warm` |
| `still_life:barren_peaks` | `lake` | `warm` |
| `still_life:barren_tundra` | `lake` | `cold` |
| `still_life:birch_forest` | `lake` | `temperate` |
| `still_life:bog` | `wetland` | `temperate` |
| `still_life:boreal_alpine_tundra` | `lake` | `cold` |
| `still_life:boreal_river` | `river` | `cold` |
| `still_life:cold_barren_highlands` | `lake` | `cold` |
| `still_life:cold_deep_ocean` | `deep` | `cold` |
| `still_life:cold_desert` | `lake` | `cold` |
| `still_life:cold_semi_desert` | `lake` | `cold` |
| `still_life:cold_shallow_ocean` | `coast` | `cold` |
| `still_life:cold_steppe` | `lake` | `cold` |
| `still_life:cold_taiga` | `lake` | `cold` |
| `still_life:cold_taiga_clearings` | `lake` | `cold` |
| `still_life:cold_tundra_beach` | `coast` | `cold` |
| `still_life:desert_river` | `river` | `warm` |
| `still_life:desert_wetlands` | `wetland` | `warm` |
| `still_life:dry_cold_steppe` | `lake` | `cold` |
| `still_life:dry_tropical_highlands` | `lake` | `tropical` |
| `still_life:evergreen_taiga` | `lake` | `cold` |
| `still_life:fen` | `wetland` | `temperate` |
| `still_life:flooded_grasslands` | `wetland` | `tropical` |
| `still_life:flooded_savanna` | `wetland` | `tropical` |
| `still_life:frozen_caves` | `cave` | `frozen` |
| `still_life:glowing_caves` | `cave` | `temperate` |
| `still_life:grassland_savanna` | `lake` | `warm` |
| `still_life:haunted_depths` | `cave` | `cold` |
| `still_life:humid_savanna` | `lake` | `tropical` |
| `still_life:infested_tunnels` | `cave` | `temperate` |
| `still_life:larch_woodlands` | `lake` | `cold` |
| `still_life:lush_tundra` | `lake` | `frozen` |
| `still_life:mangrove_marsh` | `wetland` | `tropical` |
| `still_life:mediterranean_beach` | `coast` | `temperate` |
| `still_life:mediterranean_forest` | `lake` | `temperate` |
| `still_life:mediterranean_highlands` | `lake` | `temperate` |
| `still_life:mediterranean_marsh` | `wetland` | `temperate` |
| `still_life:mediterranean_river` | `river` | `temperate` |
| `still_life:mediterranean_shrubland` | `lake` | `warm` |
| `still_life:mediterranean_steppe` | `lake` | `warm` |
| `still_life:mediterranean_swamp` | `wetland` | `temperate` |
| `still_life:mediterranean_wooded_highlands` | `lake` | `temperate` |
| `still_life:mire` | `wetland` | `temperate` |
| `still_life:mixed_forest_steppe` | `lake` | `temperate` |
| `still_life:monsoon_forest` | `lake` | `warm` |
| `still_life:mushroom_caves` | `cave` | `warm` |
| `still_life:old_growth_temperate_forest` | `lake` | `temperate` |
| `still_life:old_growth_tropical_rainforest` | `lake` | `tropical` |
| `still_life:pine_woods` | `lake` | `temperate` |
| `still_life:savanna_beach` | `coast` | `warm` |
| `still_life:savanna_highlands` | `lake` | `warm` |
| `still_life:savanna_river` | `river` | `warm` |
| `still_life:scorched_caves` | `cave` | `warm` |
| `still_life:semiarid_desert` | `lake` | `warm` |
| `still_life:shrub_steppe` | `lake` | `warm` |
| `still_life:snowy_barren_peaks` | `lake` | `frozen` |
| `still_life:snowy_boreal_alpine_tundra` | `lake` | `cold` |
| `still_life:snowy_peaks` | `lake` | `frozen` |
| `still_life:snowy_tundra` | `lake` | `frozen` |
| `still_life:steppe_river` | `river` | `warm` |
| `still_life:subtropical_deep_ocean` | `deep` | `warm` |
| `still_life:subtropical_shallow_ocean` | `coast` | `warm` |
| `still_life:taiga_beach` | `coast` | `cold` |
| `still_life:taiga_highlands` | `lake` | `cold` |
| `still_life:temperate_beach` | `coast` | `temperate` |
| `still_life:temperate_deep_ocean` | `deep` | `temperate` |
| `still_life:temperate_forest` | `lake` | `temperate` |
| `still_life:temperate_marsh` | `wetland` | `temperate` |
| `still_life:temperate_mixed_forest` | `lake` | `temperate` |
| `still_life:temperate_river` | `river` | `temperate` |
| `still_life:temperate_shallow_ocean` | `coast` | `temperate` |
| `still_life:temperate_swamp` | `wetland` | `temperate` |
| `still_life:tropical_beach` | `coast` | `tropical` |
| `still_life:tropical_deep_ocean` | `deep` | `tropical` |
| `still_life:tropical_dry_forest` | `lake` | `tropical` |
| `still_life:tropical_highlands` | `lake` | `tropical` |
| `still_life:tropical_rainforest` | `lake` | `tropical` |
| `still_life:tropical_rainforest_river` | `river` | `tropical` |
| `still_life:tropical_shallow_ocean` | `coast` | `tropical` |
| `still_life:tropical_wetlands` | `wetland` | `tropical` |
| `still_life:tundra_beach` | `coast` | `cold` |
| `still_life:tundra_river` | `river` | `cold` |
| `still_life:warm_temperate_clearings` | `lake` | `warm` |
| `still_life:warm_temperate_river` | `river` | `warm` |
| `still_life:warm_temperate_woodlands` | `lake` | `warm` |
| `still_life:wooded_highlands` | `lake` | `temperate` |
| `still_life:wooded_mediterranean_steppe` | `lake` | `warm` |
| `still_life:wooded_savanna` | `lake` | `warm` |
| `still_life:wooded_semiarid_desert` | `lake` | `warm` |
| `still_life:wooded_tundra` | `lake` | `cold` |
| `still_life:xeric_shrubland` | `lake` | `warm` |

**Cave-biome convention.** The ten cave biomes above (`minecraft:deep_dark`,
`minecraft:dripstone_caves`, `minecraft:lush_caves`, and the Still Life
`*_caves`/`haunted_depths`/`infested_tunnels`/`scorched_caves` set) all resolve to the
`cave` WaterClass. Their climate band is assigned by cave character rather than surface
temperature — glaciated/eerie caves read `cold`, lush/mushroom/scorched pools read
`warm`, and the neutral mineral caves read `temperate` — so every populated `cave · band`
cell in §4.6 has at least one source biome. The implementation may collapse the ID list
into the `minecraft:is_cave`-style / `deep_dark`+dripstone+lush tag checks instead of
matching each ID individually; the table simply records the intended band per biome.

**`reef` cell.** No row above resolves to `reef`. Still Life adds no explicit coral/reef
biome, so the `reef` WaterClass is reached only through the warm-ocean biome tags
(`c:is_warm_ocean` / `minecraft:is_warm_ocean`) applied to vanilla warm/lukewarm oceans
by the existing loot-table predicate (§11.1) — not via this ID table. Likewise
`open_ocean` (distance-from-land, not a distinct biome) and `exotic` (place-rarity /
structure-adjacency) are resolved outside this table; it covers only the biome-ID-keyed
`coast`/`deep`/`river`/`wetland`/`lake`/`cave` assignments.

### 11.4 Crate item mechanic (resolved)

**Decision: reuse `aquaculture:lockbox` as the crate vehicle, overriding its loot table
via datapack.**

**Evidence:**

- `LootBoxItem` (Aquaculture) stores a `ResourceKey<LootTable>` field. Bytecode
  inspection (`javap -c`) shows that on right-click it resolves the table via
  `ServerLevel#getLootData().getLootTable(key)` — the standard datapack-merged path —
  and rolls it through vanilla `LootTable.fill(...)`. The loot table is therefore fully
  overridable by any datapack, including the `newhaven-fishing-v1` datapack already
  landed.

- `aquaculture:lockbox` maps to loot table path `aquaculture:box/lockbox`, which lives
  at `data/aquaculture/loot_table/box/lockbox.json` in the Aquaculture jar. A datapack
  entry at the same path (`data/aquaculture/loot_table/box/lockbox.json`) replaces it
  wholesale.

- `aquaculture:lockbox` currently drops from `aquaculture:gameplay/fishing/junk` at
  weight 4 (alongside `aquaculture:box` weight 6 and `aquaculture:treasure_chest`
  weight 1). The §4.6 catch-matrix datapack will move lockbox out of junk and into the
  biome-cell crate pool at appropriate weights per cell.

- `aquaculture:box` (drops stone/gravel/dirt) and `aquaculture:treasure_chest` are not
  the crate vehicle — lockbox is the correct tier. They remain unchanged in the junk
  table or are removed when the §4.6 catch-matrix pass overrides `junk.json`.

**Rejected: custom right-click loot-bag item.** Authoring a new Java item adds a mod
dependency and build surface with no benefit — the datapack override surface is already
confirmed overridable at the `aquaculture:lockbox` level.

**Implementation path:** the same `newhaven-fishing-v1` datapack that already overrides
`aquaculture:gameplay/fishing/fish` (§11.1) adds
`data/aquaculture/loot_table/box/lockbox.json` with a New Haven curated loot table
structured around the Utility / Treasure / Keepsake tiers (§5.2), biased by the
`WaterClass × ClimateBand` cell that dropped it. This is the biome-cell loot datapack
pass that was blocked pending this decision.

## 12. Post-launch tail (parked)

Buckets (Tactical Fishing idea), fish breeding + roe (Let Fish Love), aquariums /
living trophies (Better Fishtanks), fish traders, deeper regional collections. The
catch → breed → showcase loop. Named so the dynamic ages; not launch scope.
