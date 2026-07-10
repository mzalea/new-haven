# Spec — New Haven Villagers (working name: Hearthfolk)

Server-driven NeoForge 1.21.1 mod (custom — not yet in [modlist.md](modlist.md)).
**Predominantly server-side** (see Law 6; captain ruling
[notes/hearthfolk-rulings-2026-07-10.md](notes/hearthfolk-rulings-2026-07-10.md) §2):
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
Later sections remain design, not commitment.

**Pack fit (things this mod must respect):**
- **Stretched day length.** Better Days ships a 25-min day / 10-min night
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
  density-tuned down via Lithostitched (config.md). The mod must work in all of them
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
not a codebase. Defined in code for v1 (records/builders); datapack-driven is a
later maybe — do not build the JSON layer yet.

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
- Kill the reroll meta later (Scholar); not touched in v1.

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
- Forester capacity = mature trees in grove memory within the leash.
- `dailyYield = f(capacity) × seasonMult × workers`. Poor terrain = genuinely
  poor village: thin stock, scarcity prices, no breeding surplus, small buy
  offers. Survey re-runs on village wake + weekly (never per-tick).
- **Players can remediate the environment, and the ledger honestly responds:**
  tilling/irrigating fields, planting DT groves, clearing a silted harbor all
  raise the next survey — terraforming the village into prosperity with no
  dialogue, quests, or UI. Runs backwards honestly too: clear-cutting around
  town impoverishes the Forester until the forest spreads back (DT regrowth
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
relief, later Keeper stall/lantern micro-templates, Scholar book quality.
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
  cached. Roles consume via `SeasonOverride { scheduleSwap?, yieldMult,
  behaviorSwaps[] }`.
- **Day length:** the pack ships Better Days at 25-min day / 10-min night
  (SURVIVAL_SPEC §5.1), so schedules do not run on vanilla ticks. Route all
  schedule constants through one `DayClock` helper mapping
  "dawn/morning/dusk/night" to ticks — required for correct bands under the
  stretched day, and it keeps the bands in one place if the config changes.

### 3.8 Day Trips (safe expeditions)

Shared system for any role that works beyond the village cluster (Forester,
Fisher's dock, Rancher's pens). Design: leave with purpose, come home alive,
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
- **Forester note (draft):** site work = DT-API felling of a mature tree +
  immediate sapling replant at the stump. Trips are "tend the forest," never
  "strip the forest."

### 3.9 Reputation

- v1 uses **vanilla gossip only** (`GossipContainer`): trades already generate
  `TRADING` gossip; discounts already apply; spreading between villagers is
  free. Nothing custom to add in v1 — stores can't be robbed (§3.3), so there's
  no theft/vandalism to punish; stand-breaking gossip returns with the Farmer's
  Market branch. No custom per-villager relationship system in v1.

---

## 4. Locked roles: Farmer, Fisher, Forester

Build order **Farmer → Fisher → Forester**, one milestone each:

1. **Farmer** proves the chassis (schedule, work, stock, seasons, prosperity,
   hibernation) with zero external risk — fields are in-village, no Day Trips.
2. **Fisher** proves the stagecraft layer (sitting, casting, catch moments) and
   the showpiece image — reuses the Farmer's chassis, adds no new core systems.
3. **Forester** proves Day Trips (§3.8) end-to-end plus the one risky external
   integration (Dynamic Trees API). Isolating DT risk in the third milestone
   means two shippable roles exist even if DT integration fights back.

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
sitting on the dock, line in the water. This is the mod's most visible payoff, so
the stagecraft has to read from a distance.

#### 4.2.1 Definition

| Field | Value |
|---|---|
| Vanilla profession | `minecraft:fisherman` (barrel POI, untouched) |
| Sells | Fresh fish weighted by nearby water biome; smoked/dried fish emphasis in winter (cooked variants). Aquaculture 2 fish in the loot table where present (items only — no mechanical catch needed). |
| Buys (villager) | — (producer) |
| Schedule | Dawn: walk to fishing spot → morning–afternoon: fish (sit, cast, reel cycle) → late afternoon: deposit catch → dusk: vanilla MEET → night: REST |

**POI barrel is not the shop.** The barrel stays a plain job-site marker; the
Fisher sells through the trading screen from village stores like everyone else
(§3.3–3.4).

#### 4.2.2 Behaviors

1. **`LocateFishingSpot`** — one-shot with daily revalidation: find a solid
   block adjacent to water ≥ 2 deep within the leash (§3.8), preferring
   plank/fence blocks (docks) over shoreline, preferring known sites from grove
   memory. Store as `FISHING_SPOT` memory. Structure-mod docks (Tidal Towns)
   qualify automatically via the plank preference — zero integration needed.
2. **`GoFish`** — walk to spot; **sit** by mounting an invisible marker
   ArmorStand seat (spawned/despawned by us; vanilla clients render the riding
   pose — same technique as the Sit mod). Cast: arm swing + rod in main hand.
   While fishing: splash/bubble particles + vanilla fishing ambience at a bob
   point over the water, periodic "catch" moment (splash burst, arm swing,
   item-toward-villager pickup flourish), roll loot table into inventory.
3. **`DepositCatch`** — as Farmer's `DepositToStores`.
4. **Rain bonus:** catch interval shortens in rain (vanilla fishing logic
   nod); thunder sends them home early (cozy, and free danger-avoidance).

**Bobber risk — spike done (server half).** Source analysis of
`FishingHook` (21.1.235) settles the server side: `getPlayerOwner()` hard-casts
the owner to `Player` and returns null for a villager, and `tick()` discards the
hook the instant that owner is null — *before* `shouldStopFishing` runs. Vanilla
also refuses `/summon minecraft:fishing_bobber`, so the hook must be constructed
in code. A persistent villager-owned bobber therefore needs a minimal mixin (or
subclass) relaxing `getPlayerOwner`/the tick null-check to accept a mob owner —
confirming the "mixin the owner type" plan. The **client render is unverified**
and goes on NEEDS-EYES (known prior art: Create's Deployer hooks fail
client-side with "null is not a valid owner" → expect an invisible hook + logged
error, not a crash). If the line renders on a stock client → real bobber, huge
win. Either way **v1 ships the particle/sound stagecraft above** (§4.2.2 #2),
which reads from any dock-watching distance. **Do not block the milestone on the
bobber.**

#### 4.2.3 Seasonal overrides

| Season | Behavior |
|---|---|
| Spring/Summer | Normal. Yield ×1.0–1.1 |
| Autumn | Slightly longer hours. Yield ×1.2 |
| Winter | **Fishes anyway** — the year-round anchor, modeled. Shorter hours, warms at fire midday (reuse Farmer's heat-seek). Stock skews cooked/smoked variants. |

#### 4.2.4 Acceptance checklist

- [ ] Vanilla client sees: walk to dock, sitting pose, rod in hand, cast
      swing, water particles, catch moments, deposit.
- [ ] Fisher in a Tidal Towns village picks the structure's actual dock.
- [ ] Seat entity never leaks (despawn on abort/panic/death/chunk-unload).
- [ ] POI barrel stays a plain job-site marker; catch lands in village stores.
- [ ] Thunderstorm sends Fisher home; no fishing at night.
- [ ] Fast-forward credits plausible catch after player absence.

### 4.3 Forester

Proves Day Trips (§3.8) and Dynamic Trees integration, and puts a villager behind
the forests-grow-back pillar: fells mature trees *and* replants, plants new groves
at the village edge.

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
   no Day Trip at all, is a shippable Forester v0.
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
hostile, fallback v1: Forester only plants and gathers sticks/saplings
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

- [ ] Forester plants at village edge; saplings are real DT saplings that grow.
- [ ] Full trip observed: leave, hop-travel, fell one tree, replant, walk home
      on the outbound route, deposit.
- [ ] Damage mid-trip → sprint home via breadcrumbs, task dropped.
- [ ] Stuck + unobserved → home in bed, no player-visible teleport.
- [ ] Audience leaves mid-trip → resolved abstractly, yield credited.
- [ ] Leash never exceeded (assert in dev builds).
- [ ] With DT felling disabled (fallback), role still functions as planter.

## 5. Draft roles (NOT committed — for chassis validation only)

Do not implement. Listed so the chassis is designed against the full shape.
Roster subject to change; cuts (Weaponsmith, Armorer, Leatherworker→Rancher)
are directional.

**Coverage goal:** every vanilla profession the pack leaves enabled eventually
gets at least a *simple* Hearthfolk role — a schedule, a stock table, and one
visible behavior is enough; not every role needs Fisher-grade stagecraft. Professions
without their own role must be absorbed by one that exists (smith cuts →
Tinker, Leatherworker → Rancher) or disabled in the pack.

| Vanilla | Draft role | One-liner | Chassis stress it adds |
|---|---|---|---|
| Butcher | Cook | Buys fish/produce, cooks, sells meals | **Needs list / villager-to-villager trade theater (v2 core)** |
| Shepherd | Rancher | Pens, breeding, shearing, leather | Animal entity management |
| Mason | Keeper | Relights lanterns, mends whitelisted blocks | Block-repair whitelist + village scanning |
| Librarian | Scholar | Stocked books over time; **letter commissions** | Written-book parsing, commission record, timed production |
| Cleric | Herbalist | Comfort brews (night vision, water breathing) | Slow visible production cycle |
| Cartographer | Chronicler | Maps, records, surveying flavor | Map generation hooks |
| Toolsmith | Tinker | Tools + repair-by-trade (absorbs smith cuts) | Repair-offer generation |
| Nitwit | At-leisure | Sits on docks, watches workers, warms by fires | Pure-atmosphere behavior set (Sit-adjacent) |

Sequenced intent after the locked three: **Cook → Scholar** (Cook brings
villager-to-villager trade with a full producer economy — Fisher's fish and
Farmer's produce — already live to buy from), then atmosphere roles.
Each gets its own §4-style section when promoted from draft.

## 6. Deferred / cut (decided — do not re-litigate casually)

- **Cut:** guards/mercenaries, miner, villager bounty boards, inter-village
  caravan economy, commissioned player construction, custom client UI, custom
  lumberjack (Sawmill's carpenter + DT own that space; Forester plants instead).
- **Deferred — Farmer's Market branch (the stand update):** the shop-stand
  block as the villages' physical shopfront (chassis already built: protected
  BE, `ShopClaim`, break/Carry-On handling), stand placement & claiming rules,
  player-run stands (player claims, stocks, prices; villagers and players buy
  from it), villagers buying from player stands (with v2 needs lists),
  stand-breaking gossip. This branch is the pack's player-to-player trade
  layer when it lands — and the point where the mod grows its thin client
  component (Law 6).
- **Deferred (other):** villager-to-villager trade (v2, arrives with Cook),
  Scholar commissions (v3), datapack-driven roles, per-villager social bonds,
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
  village structure sets, ideally via Lithostitched placement modification so
  Tidal Towns / Towns and Towers / Villages & Pillages pass through the same
  scoring. No custom structures in v1.
- **Rejection-extinction guard:** `random_spread` cells that fail the filter
  spawn nothing — no free retry. Mitigate: rejection *is* the rarity knob
  (tune spacing so post-filter density lands right), within-cell candidate
  scan (score several positions, take best), relaxing threshold (barely-
  viable hamlet beats an empty cell). Watch `/locate` / explorer-map cost
  with sparse sets.
- **Terrain is the defense system:** scoring harvests Tectonic's ridges,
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
  role/fisher/  FisherRole, LocateFishingSpot, GoFish, SeatManager
  role/forester/ ForesterRole, PlantSaplingRounds, GroveTrip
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
3. **FishingHook client render** (§4.2.2): the server-side spike is done — a
   villager-owned bobber needs an owner-type mixin to survive the tick. Whether
   the line then renders on a stock client is the open unknown, on NEEDS-EYES.
   Fallback ships regardless (particle stagecraft) — milestone does not block.
4. **Dynamic Trees API spike** (before `GroveTrip`): mature-tree detection,
   programmatic felling with drops, sapling placement. Fallback: planter-only
   Forester (§4.3.2).
5. **Breadcrumb replay spike** (with the DT spike): does reverse-hop travel
   look natural across terrain that changed mid-day (tree grew, snow layer)?
6. **Survey scan budget:** farmland/water/tree counting per village — async
   over several ticks vs. chunk-section sampling. Must stay invisible on the
   target quad-core even with many villages waking at once (a player flying
   over the map with Distant Horizons is the stress case).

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

The irreducible ~15–20%: unmodded vanilla-client rendering (sitting pose,
bobber spike), "does it look natural" (breadcrumb replay,
fireside idle), and real performance (spark on a staging server under
Create + DH load, target quad-core). The §4 acceptance checklists are this
layer's test plan. By construction, failures here are cosmetic: the stuck
failsafe and dawn reconciliation mean broken theater cannot corrupt the
economy underneath.
