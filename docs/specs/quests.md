# Quests

> Edit changelog: Agents making substantive edits should add a timestamped note here.
> 2026-07-14: Lane 08 — upgraded from chapter outline to full first-session spec. Added: first-session walkthrough (first-30-minutes narrative), per-quest specs (trigger/description/reward/notes) for all 26 quests, FTBQuests structure notes (.snbt layout, AND/OR dependency patterns, seasonal flavor text placement), and MVP vs post-launch polish call. Status advances to Authored (docs).
> 2026-07-05: Removed stale fishing-minigame and Neptune quest wording; aligned fishing quests with relaxed catch and treasure direction.

Four chapters plus server-wide collaborative quests. All chapters are open to all players from the start — no role assignments. Season tags are narrative cues in flavor text only; FTB Quests can't gate on season state, so the game never locks you out.

---

## First-Session Walkthrough (first 30 minutes)

This is the narrative designers write spawn around, and what the quest book's opening chapter must support. It is not a forced tutorial — it is the natural path a curious new player will take if the spawn area is built well.

**Spawn.** The player arrives at the market hub on a good coast (Lane 01 will choose this deliberately — spawn is not at world origin). Immediately visible: a fishing dock ten blocks downhill, a market stall with a Hearthfolk villager already trading, a Small Ships cog at the dock, and a few signs. Signs say: "Quest book — the chest at the corner of the market"; "Fishing dock — five blocks that way"; "The sea is always open."

**First two minutes.** The player opens the quest book from the spawn chest (or via the FTBQuests hotkey). The first chapter shown is Fishing, with **First Cast** already highlighted. No text wall — just: "The dock is just down the hill. Cast once — everything else can wait." They walk to the dock and cast. The rod they start with is vanilla; the Aquaculture hooks in the spawn chest are there if they want them.

**Minutes 2–10.** They catch something — a fish, or junk, or a lockbox. Any of these completes First Cast and pops **The Tackle Box**. The quest rewards a simple Aquaculture iron hook. If they got a lockbox, Crate Hauler is already visible further down the tree; the mystery is visible before they've done anything to earn it. Meanwhile, the Cooking chapter's **Break Ground** and **The Cooking Pot** are both visible and open — no gate. A player who wants to cook first can.

**Minutes 10–20.** A player who fishes a few more times will have enough fish to cook one. **The Cooking Pot** is right there. They craft or find a FD cooking pot (one is already in the market building, usable by anyone) and cook their catch. This is the first time they've made something that goes in the Signature tier if they ask the Hearthfolk butcher villager what it buys. **Sea to Plate** lights up if they also have a deep fish in inventory. If they don't, they keep fishing.

Meanwhile, the dock has the ship. **Set Sail** is open from the start with no prerequisites. A player curious about ships walks to the dock and sails for five minutes — even a short sail reveals that the ocean biome looks different and the catch changes. They come back.

**Minutes 20–30.** By now the player has fished, cooked at least once, and possibly sailed briefly. They've interacted with the Hearthfolk market at least once (even just to look). They understand the loop: fish → cook → trade. The quest book points three directions from here: Fishing's **Reel It In** (fish ten times), Ocean's **Gear Down** (prep for the monument), Cooking's **Sea to Plate** (use a rare catch in a signature dish). No path is required. All three are good uses of the next hour.

**What the spawn area must support this.** (Design requirements for Lane 10 setup, not quest design.)

- Fishing dock with a functional fishing spot (water, open sky).
- Small Ships cog or boat at the dock, usable day one.
- Hearthfolk market villager already trading (no player action to spawn it).
- Cooking pot in the market building or nearby, usable immediately.
- Spawn chest with: a vanilla rod, an Aquaculture iron hook, a small amount of food, and the quest book (if not auto-opened).
- Signs pointing to fishing, market, and the quest book. Nothing else.

---

## Chapter Specs

Each quest has: **Trigger** (what unlocks it in FTBQuests), **Description** (one line — flavor + directive, written as quest book text), **Reward** (what FTBQuests gives on completion), **MVP** (launch critical vs post-launch polish), and **Notes** (cross-lane flags, implementation notes, seasonal behavior).

---

### Fishing

*Arc: gear up → fish at a relaxed pace → branch into food, treasure, and collection.*

| Quest | Trigger | Description | Reward | MVP |
|-------|---------|-------------|--------|-----|
| **First Cast** | Auto / spawn (no prerequisite) | "The dock is just down the hill. Cast once — everything else can wait." | Aquaculture iron hook × 1 | **YES** |
| **The Tackle Box** | First Cast | "Aquaculture's hooks and bait change what you pull up. Equip a hook and make ten casts." | Aquaculture worm bait × 8 + bobber | **YES** |
| **Reel It In** | The Tackle Box | "Ten catches. Junk counts — the water reads different in every biome." | Sophisticated Backpack (tier 1) | **YES** |
| **Spring Run** *(soft: spring)* | Reel It In | "Spring stirs the rivers. Fish the run before summer thins it." | Aquaculture spring bait × 4 + FD crop seed mix | NO |
| **Passive Provider** | Reel It In | "Leave ten fish by the market stall — mixed or matched. The cook has a standing order." | 8 emeralds (Hearthfolk market payment, introduces the economy loop) | **YES** |
| **Crate Hauler** | Passive Provider | "Aquaculture lockboxes hide tackle, map leads, and stranger things. Haul one home and crack it open." | Aquaculture lockbox × 1 (pre-seeded with a map lead) | **YES** |
| **Rare Catch** | Crate Hauler | "Some fish are save-worthy: a tuna, a halibut, an arapaima. Pull one up and ask the cook what she'll pay." | Deep Seafood Platter × 1 + 12 emeralds | **YES** |

**Notes.**

- *Passive Provider* is the quest that teaches the Hearthfolk economy loop. Its reward is emeralds from the market, not from FTBQuests — but FTBQuests can note "trade your fish at the market stall" as the task text; the actual emerald reward can come from FTBQuests for convenience at launch.
- *Rare Catch* task: use `#newhaven:chef_fish` item tag (defined in Lane 02 catch wrapper) so any of the chef-fish species completes it — no single named fish requirement.
- *Spring Run* is flavor-only at launch; the season tag goes in `subtitle` text and `description` fields in the .snbt. FTBQuests cannot gate on season state, so this quest is available year-round; the seasonal flavor text reads as a suggestion.
- Cross-lane: *Rare Catch* feeds into TABLE_SPEC §5 demand engine. This quest should name at least two species the Hearthfolk butcher is buying (surfaced via Hearthfolk villager trade, not in the quest description itself).

---

### Ocean

*Arc: breathe → explore monuments and caves → ships open the "go further" branch.*

Ships are not gated behind monuments — sail day one if you want. Naval Cargo is a provisioning and return-to-port beat; it is not a naval combat quest.

| Quest | Trigger | Description | Reward | MVP |
|-------|---------|-------------|--------|-----|
| **Gear Down** | Auto / spawn (no prerequisite) | "Deeper water, breathing time. Craft a door-pocket air gap or check conduit options — monuments don't wait." | Potion of Water Breathing × 2 + glass pane × 8 | **YES** |
| **Monument Diver** | Gear Down | "Find a YUNG's Better Ocean Monument. Reach the core — you don't have to clear it today." | Heart of the Sea × 1 (seed to the next quest) | **YES** |
| **Heart of the Sea** | Monument Diver | "The Conduit is the diver's tool — breathing, vision, and depth together. Build one and activate it." | Prismarine block × 16 + nautilus shell × 4 | **YES** |
| **Into the Caves** | Gear Down (independent of monument) | "Alex's Caves wait below the seabed. Bring Spelunkery rope, bring light, bring a friend if you have one." | Spelunkery rope × 8 + lantern × 2 | **YES** |
| **Set Sail** | Auto / spawn (no prerequisite) | "Small Ships are dock-ready from day one. Cast off — the coast looks different from the water." | FD rope × 4 (toward crafting a ship component) | **YES** |
| **Naval Cargo** | Set Sail | "Load up, sail somewhere, bring something back. A working vessel has a home port and a reason to return." | Dusty Decorations cargo barrel × 2 | **YES** |
| **The Deep Catalog** | Monument Diver + Into the Caves | "Every monument and Alex's Caves landmark on the shared map, explored and waypointed. Some need a team." | Aquaculture lockbox (deep tier, curated crate contents) | NO |

**Notes.**

- *Gear Down* and *Set Sail* are both day-one open with no prerequisites. Both should be visible from the start on the quest map so players see the ocean branch immediately.
- *Monument Diver* task: item pickup of `minecraft:heart_of_the_sea` is the simplest trigger; alternatively, "enter the core room" via proximity. Use item pickup (Heart of the Sea drops inside the monument core in YUNG's Better Ocean Monuments).
- *Heart of the Sea* reward: material help, not the completed conduit — the player builds it themselves.
- *Into the Caves* cross-lane: requires Alex's Caves to pass its boot gate (CLEARED 2026-07-12). If Alex's Caves is cut, this quest drops or moves to a generic "dripstone cave" prompt.
- *The Deep Catalog* is NOT MVP at launch. It requires Lane 01's final seed and Lane 05's structure spacing config to be set before the quest text can name real structures. Flag this in the .snbt as `subtitle: "Requires the final seed; structure waypoints must be populated before launch."` — it ships as a stub and is completed when Lane 01 and Lane 05 finish.

---

### Cooking & Growing

*Arc: the lightest, most seasonal chapter. Winter Table leans on fishing as the year-round food source when farming sleeps.*

| Quest | Trigger | Description | Reward | MVP |
|-------|---------|-------------|--------|-----|
| **Break Ground** | Auto / spawn (no prerequisite) | "Plant something. A patch of soil near the market square is a start — harvest once and move on." | FD rice seeds × 8 + FD tomato seeds × 8 + bone meal × 4 | **YES** |
| **The Cooking Pot** | Break Ground OR First Cast (either path) | "A Farmer's Delight cooking pot turns fish and crops into a real meal. Make one and cook something." | Cooking for Blockheads cookbook block × 1 | **YES** |
| **Spring Planting** *(soft: spring)* | The Cooking Pot | "Spring unlocks the year's full crop slate. Plant rice and tomatoes while the soil is warm." | Vinery grape cutting × 2 + Meadow seeds | NO |
| **Summer Harvest** *(soft: summer)* | Spring Planting | "The Forager's Board calls for summer forage — sweet berries, honey, Meadow cheese. Gather while summer lasts." | Forager's Board × 2 (the signature dish, free sample) | NO |
| **Sea to Plate** | The Cooking Pot + Reel It In | "A rare Aquaculture catch goes into the cook's signature dish. Bring a deep fish home and cook it." | Deep Seafood Platter × 2 + 16 emeralds | **YES** |
| **Autumn Stores** *(soft: autumn)* | Summer Harvest OR Sea to Plate | "Autumn is the last harvest. Fill a Storage Drawer with preserved food before the frost comes." | Storage Drawers drawer × 2 | NO |
| **Winter Table** *(soft: winter)* | Autumn Stores | "Crops are sleeping. The fishing rod is your kitchen now. Make a Hearthfire Stew from a cold-water catch." | Hearthfire Stew × 2 + FD cooked rice × 8 | NO |

**Notes.**

- *The Cooking Pot* has an OR dependency: `dependencies: [{break_ground_id}, {first_cast_id}]` with `require_all: false`. Either fishing or farming unlocks it — one player doesn't have to do both.
- *Sea to Plate* has an AND dependency on both *The Cooking Pot* and *Reel It In* — this is the bridge quest that requires both lanes to progress.
- Seasonal quests (Spring Planting, Summer Harvest, Autumn Stores, Winter Table) are all post-launch. At launch, the seasonal arc teaches the winter food loop via *Autumn Stores* and *Winter Table*, but those require a full year to hit naturally. They should ship but are not launch-critical to complete.
- *Winter Table* cross-lane: Hearthfire Stew requires `aquaculture:atlantic_halibut` or a `#newhaven:freshwater_fish` cold-band catch (TABLE_SPEC §4.2). The reward should clarify this to the player: "Cold-water fish are your winter kitchen — the Hearthfolk butcher is buying."
- Cross-lane flag (TABLE_SPEC §5 / Lane 06): *Sea to Plate* completing is a good moment for the Hearthfolk butcher to start displaying its "buying: deep fish" trade. The quest doesn't wire this; it just creates the player moment where they naturally check the market.

---

### Engineering

> **Implemented as *Engineering & Rail*.** The shipped chapter is
> `pack/config/ftbquests/quests/chapters/engineering.snbt`, with the build/route
> walkthrough in [`reference/adhoc/train-guide.md`](../../reference/adhoc/train-guide.md).
> It supersedes the original design in the table below: rail is **not** gated
> behind Slice & Dice, the spine runs workshop → power → press → processing →
> automated track factory → first fueled train → scheduled round trip → route
> survey → 1k service → midpoint → last spike → regular service, and the old
> *The Network* + Server Quests *Iron Horse* duplicate is collapsed into the
> engineering route milestones. Treat the source `.snbt` as authoritative.

*Arc: water wheels and windmills are the early power tier. Steam engines unlock with steel — don't rush it.*

| Quest | Trigger | Description | Reward | MVP |
|-------|---------|-------------|--------|-----|
| **First Wheel** | Auto / spawn (no prerequisite) | "Build a water wheel, attach a shaft, spin something. Create's first rotation is the loudest moment." | Cogwheel × 4 + shaft × 2 | **YES** |
| **The Press** | First Wheel | "A mechanical press turns ore into plates, crops into oil, berries into juice. Make one and press something." | Brass ingot × 8 | **YES** |
| **Slice & Dice** | The Press + The Cooking Pot | "Automate a Farmer's Delight recipe through a Create processor. The cook's supply doesn't have to be hand-cut." | Create: Slice & Dice cutting board × 1 + cogwheel × 2 | **YES** |
| **Steam & Iron** | Slice & Dice | "Steel unlocks the blast furnace and the steam engine. Source iron, build the furnace, run the first batch." | Steel ingot × 8 + small boiler blueprint hint in description | **YES** |
| **Laying Track** | Steam & Iron | "Plan a route between two points. Build the track. Nothing needs to run yet — the layout is the first step." | Steam 'n' Rails rail kit × 32 + schedule clipboard × 1 | **YES** |
| **Full Steam Ahead** | Laying Track | "A working locomotive on a real route — scheduled, running, and survivable after a restart." | Steam 'n' Rails cosmetic reward (station sign or nameplate) | NO |
| **The Network** | Full Steam Ahead | "Connect two claimed player settlements by rail. Engineer-led; everyone on the server benefits from the link." | FTB Teams milestone unlock (server-visible announcement) | NO |

**Notes.**

- *Slice & Dice* AND dependency: requires both *The Press* (Engineering) and *The Cooking Pot* (Cooking). This is the bridge quest that ties the two chapters together.
- *Full Steam Ahead* is NOT MVP. It is gated on Steam 'n' Rails passing its live in-world route test (creation → schedule → train movement → restart → reconnect), which is still open as of 2026-07-14 (workstreams §04). Do not include this quest's FTBQuests task until that gate is green.
- *The Network* requires at least two claimed settlements via OPAC, which requires players to exist. Post-launch.
- *Steam & Iron* task trigger: craft one `create:steel_ingot` (or the Create Deco equivalent). Exact item ID needs to be confirmed once Create's config is dumped (workstreams §04 open item: config dump from the boot smoke).

---

### Server Quests

Collaborative goals for the whole server. These don't gate anything — they're shared milestones that pull players toward working together briefly, then everyone scatters back to what they enjoy.

| Quest | Trigger | Description | Reward | MVP |
|-------|---------|-------------|--------|-----|
| **The Harvest Feast** | Sea to Plate + Passive Provider (AND across team) | "Deliver fresh fish, seasonal crops, and cooked meals to the shared market chest. The whole supply chain, working at once." | Server-wide Feast Spread effect (TABLE_SPEC §4.3) for all online players at time of completion | **YES** |
| **The Full Catalog** | Crate Hauler (fishing chapter) | "Between all players on the server, catch one of every Aquaculture fish species. Each fish goes into the shared collection chest." | Rare tackle set (Aquaculture best hook tier × set) for every player who contributed | **YES** |
| **Iron Horse** | The Network (Engineering) | "Complete the first train route connecting two claimed player settlements. Engineer-led — everyone benefits from the connection." | Server-visible milestone announcement + landmark waypoints on shared Xaero map | NO |
| **Winter's Bounty** *(soft: winter)* | Autumn Stores (Cooking) | "Survive winter as a server on stored autumn crops and caught fish. No planting until spring arrives." | Starting-spring bonus: server-wide Regeneration I for 10 minutes when the first spring morning arrives | NO |
| **The Deep Charter** | The Deep Catalog (Ocean) | "Every monument and Alex's Caves landmark explored and waypointed on the shared map. Requires teams. Requires courage." | Aquaculture deep-tier lockbox × 1 per contributing player + server-visible waypoint set | NO |

**Notes.**

- *The Harvest Feast* is the cross-lane centerpiece (TABLE_SPEC §4.3, Lane 08 / Lane 06 cross-reference). Its FTBQuests task is a shared team task (`team_data_only: true`). The delivery mechanic: a named hopper-fed chest at the market hub accepts the items; FTBQuests detects item delivery via an `ftbquests:item` task against that chest.
- *The Full Catalog* uses FTBQuests shared team task progress. Each fish species is one sub-task (OR within the chapter — any player catching that species marks it). ExtraQuests may be needed for per-species tracking.
- *Winter's Bounty* is honor-system. FTBQuests can't gate on season state, so the task trigger is: "survive to spring without completing Summer Harvest or Spring Planting during this winter." In practice, the task is a flavor milestone — it fires when an admin or automated script completes it at spring. Post-launch and low-priority.
- *The Deep Charter* requires Lane 01's final seed, Lane 05's structure spacing config, and Xaero World Map waypoint sync. Post-launch stub.

---

## FTBQuests Structure Notes

How to organize the `.snbt` chapter files. Do not write actual `.snbt` JSON yet — that is the build step.

### Chapter files

One file per chapter under `config/ftbquests/quests/chapters/`:

```
chapters/
  fishing.snbt
  ocean.snbt
  cooking_growing.snbt
  engineering.snbt
  server_quests.snbt
```

Each file is a chapter object with `title`, `icon`, `quests: [...]`, and `default_reward_team`: false (individual rewards except where noted). Use `group: ""` (root group) so all chapters appear in the same top-level quest book with a custom tab per chapter.

### Quest layout within a chapter

Each quest entry needs:
- `id`: a stable 8-char hex string (assigned by FTBQuests on first save; keep in version control)
- `x` / `y`: visual layout position on the chapter's 2D map (use integer steps of 3.0 for clean spacing)
- `title`: quest name
- `subtitle`: brief one-line hook (appears under the title in the quest list)
- `description`: array of strings — flavor text + what to do. Seasonal quests put their season note here: `["&eSoft: spring — this quest is available all year, but spring is when it makes sense.", ""]`. No gate language; just guidance.
- `tasks`: one or more task objects (item delivery, advancement, custom criterion)
- `rewards`: item rewards, XP, or FTBQuests command rewards
- `dependencies`: array of quest IDs this quest requires before it unlocks

### AND vs OR dependencies

- **AND (all must complete):** list all required quest IDs in `dependencies`. Default FTBQuests behavior. Used for: *Slice & Dice* (requires both The Press AND The Cooking Pot), *Sea to Plate* (requires The Cooking Pot AND Reel It In).
- **OR (any one unlocks):** FTBQuests does not support native OR on quest dependencies. Workaround: use a hidden "gate" quest with no tasks that has `auto_claim: true` and depends on the OR set via `require_sequential_tasks: false`. Or: list only the most logical single parent and add the alternate via a note in the description. For *The Cooking Pot* (Break Ground OR First Cast), the practical approach is to leave it as no-prerequisite (open from start) since both paths naturally reach it early.
- **Tag-based task OR:** for tasks like *Rare Catch* (any chef fish species), use `item: "#newhaven:chef_fish"` as the task item. FTBQuests accepts item tags; any item in the tag satisfies the task.

### Team / shared progress tasks

Server quests use `team_data_only: true` on the quest object. This means the quest tracks against the team's combined progress, not any individual player. ExtraQuests adds `type: "extraquests:item_tag"` task types for per-species tracking if needed for *The Full Catalog*.

Shared delivery tasks (The Harvest Feast) use FTBQuests' item delivery to a named chest with a `ftbquests:item` task and the `consume_items: true` flag.

### Seasonal flavor text placement

FTBQuests cannot gate on Serene Seasons state. All seasonal quests are available year-round. Season is expressed only in:
- The quest `subtitle` field: `"Best in spring — rivers stir and the catch is different."`
- The first line of `description`: `["&eSoft: spring", ""]` as a color-coded note (gold `&e` for soft seasonal hint)
- The quest `title` may include the *(soft: season)* marker as the existing chapter outline does

Do not use FTBQuests `visibility_condition` to hide seasonal quests by date or day count — that requires ExtraQuests custom conditions that are not yet confirmed stable and would mean quests disappear from the book, which is confusing.

---

## Minimal Launch Set (MVP Call)

"Smallest useful launch quest book" — the quests where their absence makes the pack noticeably worse on day one. Everything else is post-launch polish or requires game-state (settlements, full seasonal year, live rail route) that doesn't exist at launch.

### MVP — ship at launch

| Chapter | MVP Quests |
|---------|------------|
| Fishing | First Cast, The Tackle Box, Reel It In, Passive Provider, Crate Hauler, Rare Catch |
| Ocean | Gear Down, Monument Diver, Heart of the Sea, Into the Caves, Set Sail, Naval Cargo |
| Cooking & Growing | Break Ground, The Cooking Pot, Sea to Plate |
| Engineering | First Wheel, The Press, Slice & Dice, Steam & Iron, Laying Track |
| Server Quests | The Harvest Feast, The Full Catalog |

**19 quests** across five chapters. This covers the full first-session arc (fishing, cooking, sailing, ocean exploration, early Create) and gives the server two shared milestones. Every MVP quest is either completable in the first session or naturally falls within the first week of play without requiring the full seasonal cycle or live player settlements.

### Post-launch polish

| Chapter | Post-launch Quests | Why deferred |
|---------|--------------------|--------------|
| Fishing | Spring Run | Seasonal — flavor, not teaching |
| Cooking & Growing | Spring Planting, Summer Harvest, Autumn Stores, Winter Table | Require a full seasonal year to reach naturally; Winter Table also requires a harsh winter to have meaning |
| Engineering | Full Steam Ahead, The Network | Full Steam Ahead requires Steam 'n' Rails live route gate (open); The Network requires two player settlements |
| Server Quests | Iron Horse, Winter's Bounty, The Deep Charter | Iron Horse requires The Network; Winter's Bounty is honor-system and low-priority; The Deep Charter requires final seed + structure configs |

**7 quests** deferred. None of these block the launch experience. Add them when the conditions exist (seasonal year reached, Rail route tested, final seed confirmed, player settlements established).

### Notes on launch scope

- **The Deep Catalog** (Ocean) is listed as NO above but may be partially shipped at launch as a stub with placeholder text; confirm once Lane 01 seed and Lane 05 structure configs are locked.
- **Server quests stub approach:** all five server quests should appear in the book at launch, even the NO ones, as stubs with `visibility: LOCKED` and a note "Coming after launch." This prevents players from wondering why the chapter feels incomplete.
- **FTBQuests auto-open:** configure FTBQuests to auto-open the quest book on first join (`open_book_on_new_player: true` in `ftbquests-common.toml`). The Fishing chapter should be the default view.
