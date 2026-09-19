# Spec — New Haven Villagers (working name: Hearthfolk)

> **Frozen design reference.** A design-era spec the mods were built from, not current-state documentation. Where this and the code disagree, the code wins.

Server-driven NeoForge 1.21.1 mod (custom — not yet in [modlist.md](../modlist.md)).
**Predominantly server-side** (see Law 6; captain ruling
[notes/hearthfolk-rulings-2026-07-10.md](../../notes/hearthfolk-rulings-2026-07-10.md) §2):
the simulation core is server-side by nature and v1 ships no client content,
but client-side additions are a legitimate spend when a beat earns them. The
shop-stand block is parked on the deferred **Farmer's Market** branch (§6).
Villagers with real daily work, visible stock, seasonal rhythm, and usefulness
that scales with patronage rather than obligation. Downstream of
[vision.md](vision.md); when a call is unclear, the vision is the tiebreaker.
Touches lane 05 (Structures & Loot) and lane 06 (Multiplayer Economy).

**Status:** in development (`hearthfolk/`). Economy core (registry/ledger) and
the Farmer role (install, trade hook) are built; the shop-stand block is built
but parked for the Farmer's Market branch (§6) — **v1 players trade with the
villager directly**, vanilla trading screen backed by real stock. GameTests are
blocked by the NFRT asset stall, so the RCON smoke test is the working gate.
The full role roster is locked by the 2026-07-10 captain session
([notes/hearthfolk-roster-2026-07-10.md](../../notes/hearthfolk-roster-2026-07-10.md))
— see §5. Later sections remain design, not commitment.

**Pack fit (things this mod must respect):**
- **Stretched day length.** Better Days ships a 25-min day / 5-min night
  (`speedMethod = MINUTES`, SURVIVAL_SPEC §5.1), so schedules do **not** run on
  vanilla ticks — the `DayClock` helper (§3.7) is load-bearing, not just insurance:
  all schedule bands must route through it.
- **Villagers are the shops (v1).** Players buy from the villager's vanilla
  trading screen, backed by real village stock — RuneScape-shop simple. Stands
  (physical shopfronts + the player-to-player trade layer) are the Farmer's
  Market branch (§6); no third-party shop mod either way. Villager offers stay
  vanilla-`MerchantOffers`-based.
- **Structure-mod villages already curated.** Tidal Towns, Towns & Towers,
  Villages & Pillages, Ribbits, and Repurposed Structures settlements exist and are
  density-tuned down via pack config/datapack (config.md). The mod must work in all of them
  with zero per-mod integration.

---

## 1. Design laws

These are hard rules. A feature that violates one gets cut or restructured.

1. **Pull, never push.** Villagers never approach players with requests, never
   generate popups, chat spam, or obligations. All initiative is player-initiated.
2. **Rung 0 is complete.** A player who never right-clicks a villager gets a
   fully functional village: fair shops, lit streets, ambient life. Nothing
   decays or accrues negatively from being ignored.
3. **Theater over ledger — but the ledger never lies.** Work near players is
   visible and real: the tend beat actually harvests, the deposit beat banks
   what was harvested. Away from players, the same economy resolves abstractly
   (§3.5–3.6) — lower fidelity, consistent numbers from the same planted
   fields (awake exact, asleep expected value; ruling 2026-07-10 §1).
   Simulation no one could witness is waste; arithmetic is free.
4. **No death spirals.** Nothing breaks from a loop failing. Empty stores =
   thinner stock, never village decline. Nothing decays.
5. **Convenient, never free.** The village makes tedious things convenient. It
   never beats player effort at valuable things. Prosperity plateaus by design.
6. **Server-driven, predominantly server-side** (ruling 2026-07-10 §2). The
   simulation core — ledger, schedules, hibernation, reconcile — is
   server-side by nature. Vanilla-client-safe theater primitives (poses,
   particles, anims, the vanilla trading screen) stay the **default** because
   they are cheap, not because client content is forbidden: the pack ships to
   every client, so custom poses, models, UI, or sounds are legitimate options
   when a beat earns them. Spend deliberately, and never require a client mod
   for economic correctness. v1 happens to register no client content; the
   shop-stand block arrives with the Farmer's Market branch (§6).
7. **Tick budget is architecture.** Villages hibernate without a player audience.
   Custom AI runs only near players. Perf floor per config.md: GTX 1070 · Skylake
   quad-core (i5-6600K/i7-6700K) · 16 GB, with Create + Distant Horizons already
   loaded. The server (Chunky pre-gen + DH LOD serving) does the heavy lifting.

---

## 2. Architecture overview

```
┌─────────────────────────────────────────────────────┐
│ VillageRegistry (SavedData, per dimension)          │
│   Village { id, center, radius, prosperity,         │
│             claims[], projectsQueue[] }             │
└──────────────┬──────────────────────────────────────┘
               │ lookup / mutate
┌──────────────┴──────────────────────────────────────┐
│ Role chassis                                        │
│   VillageRole { schedule, behaviors[], needs[],     │
│                 stockTable, seasonOverrides }       │
│   RoleRegistry: profession -> VillageRole           │
└──────────────┬──────────────────────────────────────┘
               │ installs onto
┌──────────────┴──────────────────────────────────────┐
│ Villager Brain (vanilla Brain<Villager>)            │
│   + custom activities / behaviors / sensors /       │
│     memories, layered via EntityJoinLevelEvent      │
└──────────────┬──────────────────────────────────────┘
               │ reads / writes
┌──────────────┴──────────────────────────────────────┐
│ World state: village stores (registry), crops,      │
│   POIs, gossip (vanilla GossipContainer),           │
│   per-villager AttachmentType (stats, claims)       │
└─────────────────────────────────────────────────────┘
```

**Layering, not replacement.** We do not replace `Villager#makeBrain`. Custom
activities, behaviors, sensors, and memories are added to the existing brain on
`EntityJoinLevelEvent` (and re-applied on `VillagerProfessionChangeEvent` /
`PlayerInteractEvent`-driven refresh where needed). Vanilla core loop (sleep,
meet, panic, breed) stays intact underneath. Rationale: mod compat, structure-mod
villages (Tidal Towns, Towns and Towers, Villages & Pillages) work with zero
per-mod integration, and vanilla behavior is our rung-0 safety net. Ribbits'
frog-villagers may not be vanilla `Villager` entities — if so they simply keep
their own behavior; the chassis never assumes it owns every settlement.

**Mixins/ATs:** expect access transformers for `Brain` internals and
package-private `VillagerGoalPackages` helpers. Keep the mixin surface minimal
and documented in `MIXINS.md`.

---

## 3. Core systems (build these first)

### 3.1 Village identity — `VillageRegistry`

- `SavedData` per `ServerLevel`. A **Village** is discovered lazily: when a
  role-bearing villager first activates, cluster nearby beds/meeting-point POIs
  (`PoiManager`) into a village record. Center = meeting point (bell) if
  present, else bed centroid. Radius = max POI distance + 16, clamped 32–96.
- Fields: `UUID id`, `BlockPos center`, `int radius`, `int treasury`,
  `LedgerState ledger`, `Map<BlockPos, ShopClaim> claims`,
  `List<KnownSite> groveMemory`, `long lastSimulatedDay`.
- Village stores (§3.3) live here too: per-item stock the offers read.
- `ShopClaim { BlockPos stand, UUID owner, ResourceLocation role }` — built,
  parked for the Farmer's Market branch (§6); unused in v1.
- Villages merge if clusters overlap; split is out of scope (accept weirdness).

### 3.2 Role chassis — `VillageRole`

A role is **data + a small behavior list**, so adding role N+1 is a definition,
not a codebase. Role *logic* is defined in code (records/builders);
datapack-driven logic is a later maybe. **Stock tables and buy lists are the
exception — they live in datapack/config, not hardcoded (roster ruling
2026-07-10):** showcase roles couple to pack decisions (Farmer's Delight
recipes, the SEA_SPEC catch matrix), and pack changes must not require mod
rebuilds. Today's `FarmerStock.TABLE`/`FisherStock.TABLE` code constants
migrate when the next role lands.

```java
record VillageRole(
    ResourceLocation id,
    VillagerProfession vanillaProfession,   // what it maps onto
    Schedule schedule,                      // custom Schedule, Better Days aware
    List<BehaviorEntry> workBehaviors,      // installed into WORK activity
    List<NeedEntry> needs,                  // villager-to-villager trade (v2+)
    StockTable stockTable,                  // what the village stores accumulate
    Map<Season, SeasonOverride> seasons     // Serene Seasons hooks
)
```

- `RoleRegistry` maps `VillagerProfession -> VillageRole`. Professions without
  a role stay pure vanilla (v1: everyone except Farmer).
- Install path: `EntityJoinLevelEvent` → if profession has a role and villager
  lacks the `hearthfolk:installed` attachment flag (or role version bumped),
  install activities/memories/sensors and set flag + version.

### 3.3 Stock: personal inventory + village stores

Two buckets, both server-side data — **no shop block in v1**:

- **Personal inventory ("what they need").** The villager's own `SimpleContainer`.
  Holds food they'll consume, a seed/sapling reserve, tools. Consumption and
  reserves (§3.5) draw from here — this is the "keep enough to live" bucket that
  stops a poor village from selling itself into starvation.
- **Village stores ("what's for sale").** Per-village stock held in
  `VillageRegistry`, holding the **net surplus** (§3.5). Workers deposit into it;
  player trades pull from it. It has no world block in v1 — the **trading screen
  is the shopfront** (§3.4): offers are rebuilt from stores, so the
  consumption-vs-surplus split is visible exactly where players already look.
- **Deposit theater:** pathfind to the job site, work anim, transfer surplus
  from personal inventory (keeping the reserve), credit the stores. Same visible
  beat as a stand deposit, minus the block.
- **Nothing to rob.** Stores are registry data — goods move only through trades.
  This deletes the theft-detection problem outright; no protected container
  needed in v1.

**Shop stand: parked on the Farmer's Market branch (§6).** The built stand
chassis (mod-shipped block, protected BE — theft impossible, claim model
(`ShopClaim` + villager attachment), break/Carry-On handling, and the
player-run-stand plan) is parked, not deleted: when that branch lands, village
stores get a physical display and players get their own stands, sharing storage,
claim, and offer code. **Nothing in v1 may depend on a stand existing.**

### 3.4 Shop offers (player-facing)

- Villager `MerchantOffers` are rebuilt from **actual village stores** on
  interact (cheap, lazy — no tick cost): each in-stock item becomes an offer
  priced by the role's `StockTable` formula, with **remaining uses = current
  stock** — items visibly sell out and restock as villagers work.
  RuneScape-shop simple, rendered entirely in the vanilla trading screen.
- Base price × scarcity multiplier (low stock = pricier) × vanilla gossip
  discount (free — do not reimplement) × prosperity modifier.
- On trade completion, NeoForge's `TradeWithVillagerEvent` (server-bus, fired
  from `AbstractVillager#notifyTrade` after `increaseUses`/`rewardTradeXp`) is
  the hook — no `notifyTrade` mixin needed. It carries the completed
  `MerchantOffer` and the villager; the handler removes the sold result from the
  stores and bumps village prosperity. Vanilla trade XP flows as normal.
- **Buy-offers ride the same rebuild:** a role's buy list (v1: Farmer §4.1.1)
  becomes items-for-emeralds offers in the same interact-time pass, remaining
  uses capped by what the treasury can fund today (§3.5 daily volume cap).
  Sold-to-village goods land in the stores as real resellable stock. This is
  the early-game emerald faucet.
- **One economy:** villager offers stay vanilla-`MerchantOffers`; player-run
  stands (Farmer's Market branch, §6) become the player-to-player layer later,
  reading the same stores.
- Kill the reroll meta later; not touched in v1.

### 3.5 Economy — ledger, treasury, prosperity

The economy is a **conserved ledger**, not a simulation. When someone is
watching, the day's production really happens — crops harvested, deposits
banked (§3.6); absence resolves the expected value of the same fields in
closed form. Honest input/output either way.

**Daily ledger** (resolved at dawn, or per elapsed day on wake):
- **Production:** watched, it is what the workers actually harvested and
  deposited (ruling 2026-07-10 §1); unwatched, each producer role contributes
  its capacity-derived `dailyYield` (see Environment capacity below).
- **Consumption:** each villager consumes food units/day from village stores.
- **Net surplus** → village stores (§3.3), capped by stock depth. **Full stock halts
  production** — the honest cap, performed as visible leisure days when
  watched. Unvisited villages settle into a truthful steady state: self-
  feeding, fully stocked, neither growing nor decaying.
- Deficit → thinner stock and no breeding. Never starvation, never decay
  (rule 4). Players are the growth catalyst; absence is equilibrium.

**Environment capacity — scarcity is real.** Daily yields are derived from a
cached **environment survey** of actual world state, not constants:
- Farmer capacity = **planted** farmland blocks (a crop growing on the
  farmland) within the village radius — a tilled-but-empty field is worth
  zero (ruling 2026-07-10 §1).
- Fisher capacity = open-water area/depth near the fishing spot.
- Lumberjack capacity = mature trees in grove memory within the leash.
- `dailyYield = f(capacity) × seasonMult × workers`. Poor terrain = genuinely
  poor village: thin stock, scarcity prices, no breeding surplus, small buy
  offers. Survey re-runs on village wake + weekly (never per-tick).
- **Players can remediate the environment, and the ledger honestly responds:**
  tilling/irrigating fields, planting DT groves, clearing a silted harbor all
  raise the next survey — terraforming the village into prosperity with no
  dialogue, quests, or UI. Runs backwards honestly too: clear-cutting around
  town impoverishes the Lumberjack until the forest spreads back (DT regrowth
  heals it). Rung-1 scaling: player effort moves the numbers, nothing else does.

**Famine insurance — the floor is economic, not magic.** Ledger food deficits
are covered by **imports**: treasury emeralds (and the traveler trickle)
convert to food at an unfavorable rate. Struggling villages don't starve —
they stay broke: income drains into subsistence, so they never cross
flourishing thresholds. Worst case is a permanent hamlet scraping by — safe,
honest, visibly constrained. If even the treasury is dry, unmet consumption
is cosmetic only (thin stock, no growth, no breeding) — never dead
villagers, never decay (rule 4).

**Treasury** (replaces the bare prosperity int; per-village emerald account):
- **In:** player purchases; small starting seed; tiny daily "traveler trickle"
  (config knob) so new villages aren't broke.
- **Out:** village **buy-offers are treasury-funded** — villagers can only pay
  players emeralds the treasury holds (daily volume cap). Structural kill of
  the villager-emerald-printing exploit: no village pays out more than
  players collectively put in. Villager-to-villager trades (v2) are barter —
  no internal money supply to model.

**Prosperity = treasury milestones spent visibly.** Crossing thresholds
converts emeralds into infrastructure: deeper store stock, price-ceiling
relief, later stall/lantern micro-templates (§5.6's village mill is a
candidate).
Tiers (placeholder): Hamlet / Village 100 / Town 300 / Haven 600. Gains taper
at the top — plateau by design (rule 5).

**Population growth — free from vanilla.** Ledger food surplus is distributed
into villager inventories; vanilla breeding (food-driven, bed-capped) does the
rest untouched. Prospering villages grow; struggling ones hold steady. Zero
custom breeding code.

### 3.6 Hibernation & fidelity levels

- Gate: custom activities require a player within **128 blocks** of village
  center (check cached per village, refreshed every ~100 ticks, not per
  villager). Outside it, villagers run pure vanilla AI.
- **Two fidelities, one economy:** near players, the day's production really
  happens — the tend beat harvests and replants, the deposit beat banks the
  actual haul, and the day settles with no closed-form production term on top
  (theater fidelity). Without an audience, the ledger (§3.5) resolves per
  elapsed day in closed form (abstract fidelity) — expected-value production
  from the surveyed planted fields, same consumption, caps, and treasury
  math. On wake, world state (stores, food distribution) is set to what the
  ledger says, and `lastSimulatedDay` advances.
- The two fidelities produce **consistent** numbers from the same real input
  (the planted fields): awake is exact, asleep is the expected value — that is
  the honesty guarantee (ruling 2026-07-10 §1). No crops planted → nothing
  harvested and nothing yielded, at either fidelity. Only the tick cost
  differs.

### 3.7 Seasons integration (Serene Seasons)

- Soft dependency: reflect/`ModList.isLoaded` guard; without the mod, all
  season hooks resolve to a fixed "spring".
- `SeasonHelper.getSeasonState(level)` read once per village per wake/day-roll,
  cached. Roles consume the season-override data rows
  (`data/hearthfolk/season_overrides/<role>.json`: `idle_bands` schedule
  overrides + `work_mult_percent` production multiplier, read via
  `SeasonOverrides` — behaviors note §5 has the schema). Seasonal logic beyond
  that shape (action ordering, cooldown scaling) stays in role plan code.
- **Day length:** the pack ships Better Days at 25-min day / 5-min night
  (SURVIVAL_SPEC §5.1), so schedules do not run on vanilla ticks. Route all
  schedule constants through one `DayClock` helper mapping
  "dawn/morning/dusk/night" to ticks — required for correct bands under the
  stretched day, and it keeps the bands in one place if the config changes.

### 3.8 Day Trips (safe expeditions)

Shared system for any role that works beyond the village cluster (Lumberjack
grove trips, Fisher's dock, Shepherd's pens). Design: leave with purpose, come home alive,
no exceptions.

- **Anchors:** vanilla `HOME` / `JOB_SITE` / `MEETING_POINT` memories +
  `EXPEDITION_ANCHOR` (village center at departure). Hard leash: **80 blocks**
  from anchor — inside the hibernation bubble and typical simulation distance.
  No behavior may set a walk target beyond the leash.
- **Time-box:** depart after dawn chores; hard return trigger by mid-afternoon
  regardless of task state. Daylight-only (zombies burn — free threat removal).
- **Breadcrumbs:** record a position every ~8 blocks outbound. Return = replay
  breadcrumbs in reverse as chained 16–24 block walk targets. Route home is
  guaranteed traversable (they just walked it). Outbound long travel is also
  hop-chained — never one long path request (vanilla pathing degrades > ~48).
- **Grove memory:** `VillageRegistry` keeps known resource sites (positions +
  type + last-visited day). Expeditions target known sites; travel discovers
  and records new ones. Villages accumulate geography over weeks.
- **Danger = abort:** any damage or hostile-nearby memory → drop task, sprint
  home along breadcrumbs (reuse panic speed boost). Outbound terrain guards:
  no water deeper than 1, no descent > ~6 blocks below anchor elevation, no
  cave targets.
- **Stuck failsafe (honest cheat, rule 3):** no progress ~30s or broken
  breadcrumb, and no player within ~48 blocks → silent teleport to bed. If
  observed: keep retrying short hops, abandon task, wait for the audience to
  look away. Villagers never die lost.
- **Hibernation handshake:** audience leaves mid-trip → resolve abstractly
  (villager at bed, expected yield credited via fast-forward math).
- **Lumberjack note (draft):** site work = DT-API felling of a mature tree +
  immediate sapling replant at the stump. Trips are "tend the forest," never
  "strip the forest."

### 3.9 Reputation

- v1 uses **vanilla gossip only** (`GossipContainer`): trades already generate
  `TRADING` gossip; discounts already apply; spreading between villagers is
  free. Nothing custom to add in v1 — stores can't be robbed (§3.3), so there's
  no theft/vandalism to punish; stand-breaking gossip returns with the Farmer's
  Market branch. No custom per-villager relationship system in v1.

---

## 4. Chassis-proving roles: Farmer, Fisher, Lumberjack

The three roles that prove the mod's machinery, one milestone each — Farmer
first, Fisher second; the roster ruling (2026-07-10) slots the remaining
builds around them, and the Lumberjack milestone now sits mid-roster (build
order in §5.8):

1. **Farmer** proves the chassis (schedule, work, stock, seasons, prosperity,
   hibernation) with zero external risk — fields are in-village, no Day Trips.
2. **Fisher** proves the stagecraft layer (casting, catch moments, catch reveal) and
   the showpiece image — reuses the Farmer's chassis, adds no new core systems.
3. **Lumberjack** (renamed from Forester by the roster ruling — same role:
   plants *and* fells) proves Day Trips (§3.8) end-to-end plus the one risky
   external integration (Dynamic Trees API). Keeping DT risk in its own
   milestone means shippable roles exist even if DT integration fights back.

### 4.1 Farmer

The Farmer proves the chassis: schedule, work behaviors, stock, seasons,
prosperity read, hibernation. If the chassis expresses the Farmer cleanly, the
other roles are downhill.

#### 4.1.1 Definition

| Field | Value |
|---|---|
| Vanilla profession | `minecraft:farmer` (composter POI, untouched) |
| Sells | Wheat, carrots, potatoes, beetroot, bread; seeds. Autumn glut = discount tier. |
| Buys (from players) | Wheat, carrots, potatoes, beetroot at modest treasury-funded prices — **the early-game emerald faucet** (promoted into v1, 2026-07-06). Daily volume cap + treasury funding per §3.5: the village can never pay out more than players put in plus seed/trickle. Bought goods credit the village stores (they're real stock, resold). |
| Schedule | Dawn: tend fields → midday: deposit + idle at composter → afternoon: tend → dusk: vanilla MEET → night: vanilla REST |

#### 4.1.2 Behaviors (WORK activity additions)

1. **`LocateFarmland` sensor** — scan interval ≥ 100 ticks, radius 24 from job
   site, finds harvestable crops (`CropBlock#isMaxAge`) and empty farmland;
   writes `NEAREST_HARVESTABLE` / `NEAREST_PLANTABLE` memories. Vanilla farmer
   already has harvest logic (`HarvestFarmland`) — **reuse/extend it** rather
   than rewriting; our layer adds the stores deposit, seasonal gating, and
   yield accounting on top.
2. **`TendCrops`** — walk-target the memory, harvest into villager inventory
   (vanilla behavior covers this; verified against the 21.1.235
   `HarvestFarmland` sources: it replants from any inventory item tagged
   `minecraft:villager_plantable_seeds` — wheat/beetroot seeds, carrots,
   potatoes — needing only seeds in stock and `mobGriefing` on), swing arm.
   Replanting — including spring replant after a frost-kill winter — is a
   Farmer-role responsibility discharged by this reused behavior (ruling
   2026-07-10 §1); a seedless village stays at zero until replanted, which is
   acceptable (spring planting matters — verify in playtest).
3. **`DepositToStores`** — inventory ≥ threshold or schedule slot ends → path
   to the job site, work anim, transfer sellables to village stores (keep seed
   reserve).
4. ~~`ClaimShopStand`~~ — built, but parked with the stand on the Farmer's
   Market branch (§6); v1 has no claim step.

#### 4.1.3 Seasonal overrides

| Season | Behavior |
|---|---|
| Spring | Normal tending. Plant priority over harvest. Yield ×1.0 |
| Summer | Normal. Yield ×1.2 |
| Autumn | Harvest rush: extended work hours in schedule, deposit more often. Yield ×1.5. Stock glut → discount tier on offers. |
| Winter | Serene Seasons pauses crops anyway. WORK activity swapped for indoor idle: stand near heat sources (campfire / Sooty Chimneys' chimney via block tag), vanilla MEET. Sells stored stock only; fast-forward yield 0. |

Winter heat-seeking is the one purely-atmosphere behavior in v1. It's cheap
(reuse walk-target + a block-tag scan) and it sells the seasonal cozy the pack is
built around, so keep it.

#### 4.1.4 Prosperity reads

- Stock depth: Hamlet 3 stacks max in stores → Haven 9 stacks.
- Price: Town+ shaves the scarcity multiplier's ceiling.

#### 4.1.5 Acceptance checklist (Farmer done =)

- [ ] Client running the pack sees farmer tend, walk, deposit; trading-screen
      stock updates visibly.
- [ ] Stores fill over days near a player; fast-forward correctly after absence.
- [ ] Trades pull from real store stock; offers visibly run out when bought out.
- [ ] Store stock is reachable only through trades — nothing to rob.
- [ ] Winter: fields idle, farmer indoors near fire, stored stock still sold.
- [ ] Village with zero player presence for an hour: profiler shows ~vanilla-only
      villager cost.
- [ ] Works in a Tidal Towns / Towns and Towers village untouched.
- [ ] Farmer death: production drops out of the ledger cleanly; another farmer
      picks up the work with no orphaned state.
- [ ] Zombified + cured farmer: role reinstalls cleanly.
- [ ] Farmer buys player crops for emeralds; daily buy volume stops exactly
      where the treasury cap says (never pays out more than it holds); bought
      crops appear in stores and are resellable.

---

### 4.2 Fisher

The showpiece: a player sailing into a coastal village at dawn sees a villager
standing at the water's edge, line in the water. This is the mod's most visible
payoff, so the stagecraft has to read from a distance.

#### 4.2.1 Definition

| Field | Value |
|---|---|
| Vanilla profession | `minecraft:fisherman` (barrel POI, untouched) |
| Sells | Fresh fish weighted by nearby water biome; smoked/dried fish emphasis in winter (cooked variants). Aquaculture 2 fish in the loot table where present (items only — no mechanical catch needed). **Tackle/bait line is a sale candidate** (roster 2026-07-10) — small Aquaculture tackle stock; decide when stock tables go data-driven (§3.2). |
| Buys (villager) | — (producer) |
| Schedule | Dawn: walk to fishing spot → morning–afternoon: fish (stand, cast, catch cycle) → late afternoon: deposit catch → dusk: vanilla MEET → night: REST |

**POI barrel is not the shop.** The barrel stays a plain job-site marker; the
Fisher sells through the trading screen from village stores like everyone else
(§3.3–3.4).

#### 4.2.2 Behaviors

1. **`LocateFishingSpot`** — one-shot with daily revalidation: find a solid
   block adjacent to water ≥ 2 deep within the leash (§3.8), preferring
   plank/fence blocks (docks) over shoreline, preferring known sites from grove
   memory. Store as `FISHING_SPOT` memory. Structure-mod docks (Tidal Towns)
   qualify automatically via the plank preference — zero integration needed.
2. **`GoFish`** — walk to spot; **stand at the water's edge** facing the water,
   rod in main hand (sitting is cut from the MVP — captain ruling 2026-07-10;
   no seat entity ships). Cast: arm swing. While fishing: splash/bubble
   particles + vanilla fishing ambience at a bob point over the water, periodic
   "catch" moment (splash burst, arm swing, roll loot table into inventory).
   **Catch reveal:** hold the rolled fish in hand ~30 ticks before it banks —
   sells the rare-catch fantasy.
3. **`DepositCatch`** — as Farmer's `DepositToStores`.
4. **Rain bonus:** catch interval shortens in rain (vanilla fishing logic
   nod); thunder sends them home early (cozy, and free danger-avoidance).

**Bobber — v1 is particles + sound, no entity.** The old FishingHook owner-type
mixin spike is retired (rulings note 2026-07-10 §3): v1 ships the particle/sound
stagecraft above (§4.2.2 #2), which reads from any dock-watching distance. If
the Fisher ever gets a real line-in-the-water it will be our own registered
`VillagerBobberEntity` + client renderer reusing the vanilla bobber model — a
separate follow-up lane, not a mixin into vanilla internals and no longer a
spike. **The milestone does not depend on it.**

#### 4.2.3 Seasonal overrides

| Season | Behavior |
|---|---|
| Spring/Summer | Normal. Yield ×1.0–1.1 |
| Autumn | Slightly longer hours. Yield ×1.2 |
| Winter | **Fishes anyway** — the year-round anchor, modeled. Shorter hours, warms at fire midday (reuse Farmer's heat-seek). Stock skews cooked/smoked variants. |

#### 4.2.4 Acceptance checklist

- [ ] Vanilla client sees: walk to spot, stand at the water's edge, rod in
      hand, cast swing, water particles, catch moments, catch reveal, deposit.
- [ ] Fisher in a Tidal Towns village picks the structure's actual dock.
- [ ] No-water (inland) village degrades cleanly: no spot, catch honestly zero,
      spot search re-runs daily; never errors or stalls the schedule.
- [ ] Fishing stance releases cleanly on abort/panic/death/chunk-unload — held
      rod restored to an empty hand, no orphaned particles/sound.
- [ ] POI barrel stays a plain job-site marker; catch lands in village stores.
- [ ] Thunderstorm sends Fisher home; no fishing at night.
- [ ] Fast-forward credits plausible catch after player absence.

### 4.3 Lumberjack

Formerly "Forester" (renamed by the roster ruling 2026-07-10; same design).
Proves Day Trips (§3.8) and Dynamic Trees integration, and puts a villager behind
the forests-grow-back pillar: fells mature trees *and* replants, plants new groves
at the village edge. Held-item narration is part of the beat: **carry the axe
out, carry a log home** — an equipment swap at the trip midpoint narrates the
whole trip to anyone who only sees the return leg.

#### 4.3.1 Definition

| Field | Value |
|---|---|
| Vanilla profession | `minecraft:fletcher` (fletching table POI — nearly useless vanilla, ideal donor) |
| Sells | Raw logs (modest stock), saplings, sticks. *Processed* wood stays with Sawmill's carpenter — raw vs. processed is the differentiation. |
| Buys (villager) | — (producer) |
| Schedule | Dawn: village-edge planting round → morning: Day Trip to a known grove → afternoon: return, deposit → dusk MEET → night REST |

#### 4.3.2 Behaviors

1. **`PlantSaplingRounds`** — walk village perimeter (anchor ring, radius
   ~radius+8), plant DT saplings from inventory on valid ground with spacing
   ≥ 5 blocks from other trees/saplings. Cap per day (2–3). This alone, with
   no Day Trip at all, is a shippable Lumberjack v0.
2. **`GroveTrip`** — full Day Trip (§3.8) to a known mature-tree site: travel
   by breadcrumb hops, fell **one** mature dynamic tree via the DT API
   (drops collected to inventory), immediately plant a sapling at the stump,
   record site freshness, go home. One tree per trip — restraint is the
   aesthetic, and it keeps yield in "convenient, never free" territory.
3. **`DepositToStores`** — shared with Farmer.
4. **Grove scouting** — during trips, mature DT trees passed en route get
   recorded to grove memory (§3.8). No dedicated scan pass in v1.

**DT integration (spike first):** confirm the Dynamic Trees 1.7.2 API surface
for (a) detecting a mature tree from a trunk `BlockPos`, (b) programmatic
felling with drops, (c) sapling placement compatibility. If felling proves
hostile, fallback v1: Lumberjack only plants and gathers sticks/saplings
(prunes — DT branch harvesting) and log sales are cut. **Planting is the
pillar; felling is the feature.**

#### 4.3.3 Seasonal overrides

| Season | Behavior |
|---|---|
| Spring | Planting-heavy: double sapling cap, fewer felling trips |
| Summer | Normal |
| Autumn | Felling-heavy: trips prioritized (firewood-before-winter flavor) |
| Winter | No planting (DT+SS dormancy), rare short trips, stick/sapling stock only, fireside idle |

#### 4.3.4 Acceptance checklist

- [ ] Lumberjack plants at village edge; saplings are real DT saplings that grow.
- [ ] Full trip observed: leave, hop-travel, fell one tree, replant, walk home
      on the outbound route, deposit.
- [ ] Damage mid-trip → sprint home via breadcrumbs, task dropped.
- [ ] Stuck + unobserved → home in bed, no player-visible teleport.
- [ ] Audience leaves mid-trip → resolved abstractly, yield credited.
- [ ] Leash never exceeded (assert in dev builds).
- [ ] With DT felling disabled (fallback), role still functions as planter.

## 5. Working roster & ambient tier (locked — roster ruling 2026-07-10)

Locked by the 2026-07-10 captain + collaborator session
([notes/hearthfolk-roster-2026-07-10.md](../../notes/hearthfolk-roster-2026-07-10.md))
unless a row says otherwise; supersedes the old draft table and most of the
notes/hearthfolk-roles.md §8 questions. Two principles govern the roster:

1. **The village is the modpack's showroom.** Every working role demonstrates
   a pack system a new player might otherwise miss — the village is the
   tutorial nobody reads: watch the villager, learn the mod exists.
2. **Two tiers; life is a floor, not a role.** **Working roles** carry an
   economy: stock table, production, buy lists. **Ambient roles** carry life
   only — one watchable beat, no economy (§5.7). No villager is ever inert;
   cut roles leave no dead-eyed survivors.

**Cut criterion for new ideas:** a working role must showcase a pack system
AND answer "what does it visibly do from 20 blocks, what does it really
change, what does it buy or sell." Ambient ideas only need the first beat.

### Working roster at a glance

| Role | Skin (profession) | Showcases | Economy |
|---|---|---|---|
| Farmer (§4.1) | Farmer | crops + Serene Seasons | built; buys crops, sells produce |
| Fisher (§4.2) | Fisherman | Aquaculture + catch matrix | half-built; regional-fish stock; tackle/bait sale candidate |
| Butcher (§5.1) | Butcher | Farmer's Delight cooking | buys raw meats **and fish**; cooks them; sells real FD dishes (mid-tier only) |
| Shepherd (§5.2) | Shepherd (+ Leatherworker absorbed) | husbandry (+ Lane 07 animal mods if landed) | real breeding + shearing; wool/leather stock; pen population cap **required** |
| Lumberjack (§4.3) | Fletcher | Dynamic Trees | plants/fells real DT trees; wood stock |
| Herbalist (§5.3) | Cleric | brewing + diving utility | berry rounds, brew loop; sells comfort brews |
| Tinker (§5.4) | Toolsmith (+ Weaponsmith, Armorer absorbed) | tools + mineral demand | anvil work; sells tools; buys modest coal/iron |
| Cartographer (§5.5) | Cartographer | Small Ships + sea structures | **un-cut**: sells sea charts — gives boats destinations |
| Millwright (§5.6) | Mason | Create (+ Steam 'n' Rails) | **candidate, gated on Lane 04 stability pass** |

**Buy-list doctrine** (every faucet treasury-capped per §3.5, so this is
theming, not inflation risk — but too many faucets dilute the read of *who
buys what*): the Farmer buys crops (live in v1, the early-game faucet). The
Butcher buys raw meats and fish — **the headline faucet**: fishing is the
year-round anchor, and the Butcher makes every fishing session bankable at
the village. The Shepherd buys wheat as feed (small, flavorful, low
priority). The Tinker buys modest coal/iron (maybe, later — mining isn't the
pack's loop; keep tiny or skip). Everyone else buys nothing: producers don't
buy their own product; services don't buy at all.

**Stock tables are data, not code** (build note from the roster ruling; see
§3.2): stock tables and buy lists live in datapack/config, because showcase
roles couple to pack decisions (FD recipe set, the SEA_SPEC catch matrix) and
pack changes must not require mod rebuilds.

### 5.1 Butcher

Closes ocean-to-plate *inside the village*: fish and produce become meals in
the village square — the vision's sentence made visible. Carries the
fish/meat buy faucet now and the villager-to-villager barter system later
(v2): by the time barter lands, two live producers (Farmer, Fisher) already
exist to buy from.

#### 5.1.1 Definition

| Field | Value |
|---|---|
| Vanilla profession | `minecraft:butcher` (smoker POI, untouched) |
| Sells | Real Farmer's Delight dishes cooked from the stores' raw meat and fish — **mid-tier only**. Signature buff-dishes stay player territory (TABLE_SPEC: the cook is an emergent *player* role; the Butcher must never compete with it). Dish list is data (stock table), coupled to the pack's FD recipe decisions. |
| Buys (from players) | Raw meats **and fish** — the pack's headline emerald faucet (treasury-funded, daily-capped per §3.5). Bought goods land in stores as real cooking input. |
| Schedule | Dawn: market walk → morning: hearth loop → midday: meal display at the meeting point → afternoon: hearth loop → dusk: vanilla MEET → night: REST |

#### 5.1.2 Behaviors

1. **`MarketWalk`** — commute to the Fisher's dock or the Farmer's fields,
   brief stand + swing. In v1 it is a flavor walk (motion sells life
   cheapest); when villager-to-villager barter lands (v2, this role carries
   it), the same walk becomes real barter theater with goods changing hands.
2. **`HearthLoop`** — stand at the smoker POI, arm swing, campfire-smoke
   particles + sizzle sound; held item alternates raw-in / cooked-out. Honest
   transformation (Law 3): the ledger converts raw meat/fish in stores into
   dishes — the first role whose production **consumes stores input** rather
   than deriving from surveyed capacity. Ledger term:
   `dishYield = min(rawAvailable, cookCap × seasonMult)`; unwatched days
   resolve the same conversion in closed form. No raw input → no dishes (the
   same honesty shape as the planted-crop gate, ruling 2026-07-10 §1).
3. **`MealDisplay`** — carries a finished dish to the meeting point and idles
   there. Pull, never push: the food is *displayed*, never offered at anyone.
4. **`DepositToStores`** — shared chassis behavior.

#### 5.1.3 Seasonal overrides

| Season | Behavior |
|---|---|
| Spring/Summer | Normal. |
| Autumn | Glut cooking: longer hearth hours while Farmer/Fisher stock runs high. |
| Winter | The hearth **is** the fire — fireside comes built in; cooks stored stock down all winter (the village larder made visible). |

#### 5.1.4 Chassis stress & acceptance sketch

Stores-to-stores conversion is the one new machine (everything else is reused
chassis). Acceptance: player sells fish → raw fish in stores → dishes appear
in offers after a hearth day; conversion conserves items at both fidelities;
dish list stays mid-tier; buy volume stops exactly at the treasury cap.

### 5.2 Shepherd

#### 5.2.1 Definition

| Field | Value |
|---|---|
| Vanilla profession | `minecraft:shepherd`. **Leatherworker absorbed** — its villagers install the same role (the cauldron POI just works) and the stock table gains the leather line. |
| Sells | Wool, leather, modest raw meat (which the Butcher's conversion can consume — the loop feeds itself). |
| Buys (from players) | Wheat as feed — small list, low priority ("buying for the animals"). |
| Schedule | Dawn: barn→pen commute → morning: tend flock (shear/feed) → midday: deposit → afternoon: tend → dusk: pen→barn commute + MEET → night: REST |

#### 5.2.2 Behaviors

1. **`PenCommute`** — morning walk barn→pen, dusk walk back; brackets the day
   with movement players see from the road.
2. **`ShearFlock`** — walk to a woolly sheep within the pen, swing, `poof`
   particles, sheep is *actually sheared* (vanilla mechanic, honest mutation,
   wool to inventory).
3. **`TendFlock`** — stand among the animals holding wheat (reads as feeding;
   no custom animal AI). Real vanilla breeding, gated by the **pen population
   cap (required — roster ruling)**: never breed above the cap, and only when
   the ledger shows feed surplus. The cap is the no-death-spiral rule run in
   reverse — pens can never overflow into a lag farm.
4. **`DepositToStores`** — shared.

Pen = the fenced region around the job site, detected once and cached (same
pattern as the fishing spot); the leash (§3.8) keeps all flock work inside
it. If Lane 07 lands animal mods (Meadow etc.), their animals join the flock
scan by entity tag — data, not code.

#### 5.2.3 Seasonal overrides

| Season | Behavior |
|---|---|
| Spring | Breeding priority (cap-gated). |
| Summer | Normal; shearing steady. |
| Autumn | Shearing rush (wool-before-winter flavor). |
| Winter | Flock and shepherd shelter near the barn; no breeding; sells stored wool/leather. |

### 5.3 Herbalist

Diving-adjacent utility made purchasable — modlist.md names night vision and
water breathing as launch reward targets, and the sea is the heart.

#### 5.3.1 Definition

| Field | Value |
|---|---|
| Vanilla profession | `minecraft:cleric` (brewing stand POI, already theirs) |
| Sells | Comfort brews: night vision, water breathing — convenience tier, never combat power (Law 5). Brew list is data. |
| Buys | — (producer) |
| Schedule | Dawn: berry gathering round → morning: brew loop → midday: deposit → afternoon: brew loop → dusk: MEET → night: REST |

#### 5.3.2 Behaviors

1. **`BerryRounds`** — perimeter gather walk (the Lumberjack's planting-round
   logic) targeting **regrowing targets only** (sweet-berry bushes): swing +
   `happy_villager` poof, berries actually picked — honest, and the bush
   regrows. Flower stops are pure flavor: poof, nothing taken, the world is
   never stripped.
2. **`BrewLoop`** — stand at the brewing stand, `bubble`/`witch` particles +
   brew sound, held bottle. Slow visible production: one batch per work band
   credited to stores; capacity surveyed from flora within the village radius
   (§3.5 pattern).
3. **`DepositToStores`** — shared.

#### 5.3.3 Seasonal overrides

| Season | Behavior |
|---|---|
| Spring | Flora peak: gather rounds richest. |
| Summer/Autumn | Normal. |
| Winter | No gather rounds; brews from stored stock, fireside otherwise. |

### 5.4 Tinker

#### 5.4.1 Definition

| Field | Value |
|---|---|
| Vanilla profession | `minecraft:toolsmith`. **Weaponsmith and Armorer absorbed** — one role, one stock table (a smith-looking villager doing anvil work reads correctly regardless of which smith; structure villages spawn grindstones/blast furnaces and we don't fight worldgen). |
| Sells | Tools — iron-tier convenience, never beats player effort or enchanting (Law 5). |
| Buys (from players) | Modest coal/iron ("mineral demand") — keep tiny or skip; mining isn't the pack's loop. |
| Schedule | Dawn: commute to smithing POI → work bands: anvil beat → midday: deposit → dusk: MEET → night: REST |

#### 5.4.2 Behaviors

1. **`AnvilBeat`** — stand at the smithing POI, swing + `anvil_use`/
   `anvil_land` sound + `crit` spark particles. The clang carries 20+ blocks
   and IS the beat.
2. **`ToolDisplay`** — holds the tool currently "being worked," rotating
   through a small display list (equipment sync is ~free and narrates the
   job).
3. **`DepositToStores`** — shared.

**Repair-by-trade is watch-scoped.** Repair offers are where this "simple
role" hides real work (durability math × offer-rebuild interactions). If it
fights back, v1 Tinker is a stock-table role with the anvil clang — repairs
wait. The theater alone earns the slot.

### 5.5 Cartographer (un-cut)

Chronicler-as-was is cut; the Cartographer returns with one job: **sell sea
charts** — maps to wrecks, ocean monuments, and notable islands. It showcases
Small Ships + the sea structures and gives boats *destinations*, feeding the
locked long-voyage preference (SEA_SPEC).

#### 5.5.1 Definition

| Field | Value |
|---|---|
| Vanilla profession | `minecraft:cartographer` (cartography table POI, untouched) |
| Sells | Sea charts: exploration-style maps to ocean structure sets (shipwrecks, monuments, island-adjacent structures), priced by distance tier. Chart target list is data. |
| Buys | — |
| Schedule | Ambient job-site beat (§5.7) plus one signature idle. |

#### 5.5.2 Behaviors

1. **`SurveyIdle`** — walk to the dock end or the highest in-village POI,
   held map, gaze at the horizon (look-target, free). The role's one
   signature beat; everything else rides the ambient chassis.
2. **Chart offers** — built at interact time with the vanilla
   exploration-map machinery (structure locate + map decoration), cached per
   village so locate cost stays bounded. Watch item: `/locate` cost against
   the pack's widened structure spacing (same caveat as HavenGen §6b).

**Later (after the Lumberjack lands grove memory):** charts to sites the
village actually discovered ("the fisher found a wreck last week") — deferred
(§6).

### 5.6 Millwright (candidate — gated on Lane 04)

Not locked: build only after Lane 04's dedicated-server stability pass locks
the Create stack. **Guardrail: Create serves the settlement — never a
prosperity requirement.** No village economy number may depend on the mill.

| Field | Value |
|---|---|
| Vanilla profession | `minecraft:mason` |
| Sells | Create on-ramp kit: a small starter-component stock — the showroom on-ramp for the pack's Create lane. |
| Buys | — |
| Beats | Tends a real village mill: walk circuit to the mill, adjust/crank swing + millstone particles. Station-master idle if a rail station is near (Steam 'n' Rails). Mill placement is a prosperity micro-template candidate (§3.5 milestones). |

### 5.7 Ambient tier — the generic job-site beat

Life is a floor, not a role. One generic behavior set applies to **every
professioned villager by default**; working roles override it with their real
systems. No stock, no buy lists anywhere in this tier.

- **The beat:** morning commute to the villager's own `JOB_SITE` POI (the one
  world feature a profession guarantees — nothing else is assumed) → **standing**
  work stance (swing every 60–100 ticks + profession-appropriate particle/sound
  from a data row: librarian page-turn at the lectern, smith clang-lite, furnace
  crackle) with the row's held item carried through the band → winter fireside
  (one work band dropped) → dusk MEET. One behavior implementation plus a
  per-profession data row (`data/hearthfolk/ambient_beats/<profession>.json`);
  any profession without a row gets the code-guaranteed furnace-crackle fallback,
  so no villager is ever inert. Built (`role/ambient/`).
- **Sitting is cut from the MVP** (ruling 2026-07-10 §3): every beat here is a
  standing beat, no seat entity of any kind. The librarian *stands* at the
  lectern; the page-turn reads the same from 20 blocks.
- **At-leisure (Nitwit):** the no-job-block case, and the roster's cheapest
  atmosphere engine — every target is a predicate the behavior tests itself
  (environment contract): nothing assumes a dock, a bell, or water exists, and
  any branch that finds nothing falls through to the next, ending at a plain
  vanilla wander.
  1. **Waterside idle** (standing loiter, no seat — sitting is cut from the
     MVP, captain 2026-07-10) — stand within 3 blocks of surface water and
     look at it, where any qualifies; else near the meeting point; else
     work-watch.
  2. **Work watcher** — walk to within ~6 blocks of a currently-working
     villager, stand and look at them. Villagers watching villagers makes
     *both* look alive. Weighted 60/40 against waterside when a water spot
     qualifies.
  3. **Fireside-first** — first to the fire in winter; no fire POI in the
     village → ordinary indoor idle, no error.
- **Unemployed stays untouched** — they are the labor pool; vanilla job-block
  acquisition is the behavior, and a custom idle would fight profession
  pickup. Zero code.
- Salvage from the cut roles folds in here: the Scholar's lectern reading,
  the extra smiths' anvil clang.

**Biome-skin flavor** (cheap rows on existing systems): a snowy Fisher
ice-fishes an ice-adjacent winter spot near a worldgen campfire; a desert or
savanna Farmer swaps the winter fireside for a midday shade idle; snowy
At-leisure biases chimney-side; a jungle/swamp Fisher prefers river/swamp
spots — the Aquaculture biome tables already differentiate the stock for
free.

### 5.8 Build order (locked)

After Fisher: **Butcher** (closes ocean-to-plate in the village; carries the
buy faucet) → **generic job-site beat** (village-wide life for one behavior's
cost) → **Shepherd** → **Lumberjack** (§4.3) → **Herbalist** → **Tinker** →
**Cartographer** → **Millwright** (post-Lane-04). Sequencing principle:
distance from the plate — every next role either feeds the ocean-to-plate
loop or makes it visibly lived-in.

## 6. Deferred / cut (decided — do not re-litigate casually)

- **Cut:** guards/mercenaries, miner, villager bounty boards, inter-village
  caravan economy, commissioned player construction, custom client UI,
  mass-logging lumberjack variants (Sawmill's carpenter keeps processed wood;
  our Lumberjack fells one tree per trip and replants, §4.3).
- **Cut (roster ruling 2026-07-10):** Scholar (letter commissions included —
  the lectern-reading beat folds into the ambient tier §5.7), Keeper
  (block-mending was fake work under Law 4 — nothing decays; the dusk lantern
  round goes with it), Chronicler-as-was (the Cartographer returns only as
  the §5.5 sea-chart seller).
- **Deferred — Farmer's Market branch (the stand update):** the shop-stand
  block as the villages' physical shopfront (chassis already built: protected
  BE, `ShopClaim`, break/Carry-On handling), stand placement & claiming rules,
  player-run stands (player claims, stocks, prices; villagers and players buy
  from it), villagers buying from player stands (with v2 needs lists),
  stand-breaking gossip. This branch is the pack's player-to-player trade
  layer when it lands — and the point where the mod grows its thin client
  component (Law 6).
- **Deferred (other):** villager-to-villager trade (v2, arrives with the
  Butcher), datapack-driven role *logic* (stock tables are already data,
  §3.2), grove-memory sea charts (§5.5), per-villager social bonds,
  names, village arrival title cards (rare named villages announcing
  themselves in the Traveler's Titles visual language — flavor, post-launch;
  pairs with HavenGen rarity, §6b).

## 6b. Companion project: HavenGen (separate mod — scope fence)

*Villages are rare havens placed where people could actually survive;
Hearthfolk makes them breathe once you arrive.* Separate repo, separate mod.
**Hearthfolk core never depends on HavenGen** — core must work in any world,
including existing saves and unfiltered structure-mod villages.

- **Shared model:** one `SiteScore` (food base, water access, wood access,
  natural defense, travel logic) used twice — at placement on *predicted*
  terrain (heightmap columns + biomes; blocks don't exist yet), at runtime as
  the §3.5 environment survey on *actual* blocks. Placement and economy agree
  by construction: every spawned village has ≥1 strong capacity axis, i.e. a
  viable lead role and an identity (fishing town, farm hub, forest-edge
  hamlet, bluff refuge).
- **MVP is filtering, not generating:** widen structure-set spacing (rarity —
  partially a pack-config task already) + a site-quality filter on existing
  village structure sets so Tidal Towns / Towns and Towers / Villages & Pillages
  pass through the same scoring. No custom structures in v1.
- **Rejection-extinction guard:** `random_spread` cells that fail the filter
  spawn nothing — no free retry. Mitigate: rejection *is* the rarity knob
  (tune spacing so post-filter density lands right), within-cell candidate
  scan (score several positions, take best), relaxing threshold (barely-
  viable hamlet beats an empty cell). Watch `/locate` / explorer-map cost
  with sparse sets.
- **Terrain is the defense system:** scoring harvests the final worldgen's ridges,
  fjords, and bluffs — the structural answer to the no-guards cut.
- **Later, not now:** settlement archetypes (site score weights which village
  variant spawns), custom structures, road/travel-logic scoring.

## 7. Project skeleton

```
hearthfolk/
  ModEntry, HearthfolkRegistries        # DeferredRegister: memories, sensors,
                                        #   activities, schedules, attachments
  village/  VillageRegistry, Village, ShopClaim, Prosperity, DayClock
  role/     VillageRole, RoleRegistry, RoleInstaller (join-event hook)
  role/farmer/  FarmerRole, TendCrops, DepositToStores, LocateFarmlandSensor
                (ClaimShopStand parked for Farmer's Market)
  role/fisher/  FishPlan, LocateFishingSpot, FisherGoFish, FisherDriver, FishWork
                # stands at the water's edge — sitting/SeatManager cut (2026-07-10)
  role/ambient/ AmbientBeats, JobSiteBeat, NitwitLeisure, AmbientBeatRegistry,
                BeatSchedule, AmbientDriver   # §5.7 generic job-site beat (built)
  role/lumberjack/ LumberjackRole, PlantSaplingRounds, GroveTrip
  trip/     DayTrip, Breadcrumbs, GroveMemory, StuckFailsafe   # §3.8
  shop/     OfferBuilder, TradeHooks
            (StandBlock+BE, StandAccess parked for Farmer's Market)
  season/   SeasonBridge (Serene Seasons soft-dep)
  compat/   BetterDaysClock, DynamicTreesBridge (soft-dep)
  mixin/    (minimal; documented in MIXINS.md)
```

## 8. Open questions & spikes

1. **Stand placement & claiming rules:** moved wholesale to the Farmer's
   Market branch (§6) — not a v1 question.
2. **Ledger balance numbers** — daily yields, consumption per villager, seed
   treasury, traveler trickle, buy-volume cap, tier thresholds. All
   placeholders until the Farmer loop is playable; tune for "self-sufficient
   steady state without players, visible growth with them."
3. **Owned bobber entity** (§4.2.2, post-launch): v1 ships particles + sound
   and no bobber. The retired FishingHook owner-type mixin spike (rulings note
   2026-07-10 §3) is replaced by a future first-class `VillagerBobberEntity` +
   client renderer reusing the vanilla bobber model — a separate follow-up
   lane. The open question is purely whether that owned line earns its keep
   over the particle stagecraft; the milestone does not block on it.
4. **Dynamic Trees API spike** (before `GroveTrip`): mature-tree detection,
   programmatic felling with drops, sapling placement. Fallback: planter-only
   Lumberjack (§4.3.2).
5. **Breadcrumb replay spike** (with the DT spike): does reverse-hop travel
   look natural across terrain that changed mid-day (tree grew, snow layer)?
6. **Survey scan budget:** farmland/water/tree counting per village — async
   over several ticks vs. chunk-section sampling. Must stay invisible on the
   target quad-core even with many villages waking at once (a player flying
   over the map with Distant Horizons is the stress case).
7. **New §5 tunables (arrive with their roles):** Butcher raw→dish conversion
   rates against the TABLE_SPEC mid-tier list (§5.1); Shepherd pen population
   cap default (§5.2); Cartographer per-village chart locate budget against
   the pack's widened structure spacing (§5.5).

## 9. Testing strategy

Three layers; the ledger/theater boundary is also the testability boundary.

### 9.1 Pure core — JUnit + property tests (CI, every commit)

Ledger, capacity curves, treasury, import floor, stock caps, tiers, DayClock,
breadcrumb geometry, (later) book parser. No Minecraft classes. **Invariants
as property tests** (seeded/randomized operation sequences):
- Emeralds conserved: village never pays out more than seed + trickle + income.
- Items conserved: nothing created or destroyed outside production/consumption.
- Zero-player village reaches steady state and holds it indefinitely.
- No input sequence yields negative stock, dead villagers, or decay.
- Theater and abstract fidelities stay consistent: a harvest banked live plus
  a theater-day settle lands on the same economy as the closed-form day that
  computes the same production (the honesty guarantee, executable —
  `liveDepositPlusTheaterDayMatchesAbstractDay`).

### 9.2 Integration — GameTests (headless server, CI gate)

Vanilla GameTest framework on NeoForge (`runGameTestServer`): micro-village
structure templates (bed + job site + fields), spawn villager,
install role, tick, assert world state. Covers: deposit transfers to stores,
offer rebuild == store stock, trade-hook stock decrement, hibernation wake
reconciliation (leave, advance days, return, stores == ledger's answer),
zombification round-trip, leash assertion. (Stand claim/protection tests park
with the Farmer's Market branch.)

**Flake control (design commitments, not just test tactics):**
- Behaviors are thin shells over pure decision functions
  (`FarmPlan.next(snapshot) → Action`, unit-tested in 9.1); GameTests verify
  execution, not logic.
- Tiny flat arenas, injected seeded RNG, generous tick budgets.

### 9.3 Manual — acceptance checklists + profiling (per milestone)

The irreducible ~15–20%: unmodded vanilla-client rendering (held-item swaps,
future owned bobber), "does it look natural" (breadcrumb replay,
fireside idle), and real performance (spark on a staging server under
Create + DH load, target quad-core). The §4 acceptance checklists are this
layer's test plan. By construction, failures here are cosmetic: the stuck
failsafe and dawn reconciliation mean broken theater cannot corrupt the
economy underneath.
