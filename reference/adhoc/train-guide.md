# New Haven rail — build & route guide

A working guide for the **Engineering & Rail** quest chapter: what to build, in
what order, and what to buy for the factory and the route. It tracks the quest
chapter one-for-one (`pack/config/ftbquests/quests/chapters/engineering.snbt`).

---

## What this change implements

Everything in this section is represented in the tracked pack configuration:

- **Quest chapter.** Twelve quests, single spine, no Slice & Dice gate. Source
  in `pack/config/ftbquests/quests/chapters/engineering.snbt`, delivered to the
  server by the `pack/config/ftbquests -> /config/ftbquests` mount in both
  `server/compose.yml` and `server/beta/compose.yml`.
- **FTB Quests / Library / Teams** are pulled from pinned CurseForge file ids in
  the compose `MODS` block, so the questline runtime is reproducible and does not
  depend on a jar dropped into `data/mods/` by hand.
- **Track sequenced assembly outputs ×4** (stock is ×1). Override in
  `pack/datapacks/zz_newhaven_create_tweaks/data/create/recipe/sequenced_assembly/track.json`.
- **`maxTrackPlacementLength = 64`** (stock 32). Set in
  `server/config-overrides/create-server.toml`.
- **Realistic train fuel is ON** (`realisticTrains = true`,
  `realisticFuelTanks = true` in `server/config-overrides/railways-server.toml`).
  Trains do not move without fuel. See [Fuel](#fuel-what-realistic-actually-means).
- **Auto-detected milestones use Create's own advancements:**
  - *The Track Factory* completes on `create:track_crafting_factory`.
  - *First Fueled Train* completes on `create:train`.
  - *Scheduled Round Trip* completes on `create:conductor`.
- **Physical route milestones are team checkmarks** (Route Survey → Regular
  Service). A player checks them off for the team when the build is real; there
  is no server-side geofence or distance sensor behind them yet.

What is **not** automated (honour-system / player-attested):

- The route milestones do not measure real track length, count settlements, or
  verify a round trip actually happened. "The Thousandth Block" and "The Last
  Spike" are checked off by the team when true.
- Create's `train` advancement detects assembly, not the contents of attached
  fuel storage. "First Fueled Train" teaches the required setup but does not
  inspect the train's inventory.
- There is no reward that force-unlocks a settlement claim or teleport.

---

## The chapter at a glance

| # | Quest | Completes on | Hands you (reward) |
|---|-------|--------------|--------------------|
| 1 | The Workshop | craft `create:andesite_alloy` | 8 cogwheel, 4 shaft |
| 2 | First Rotation | craft `create:water_wheel` | **2 crushing wheel**, 4 andesite casing |
| 3 | The Press | craft `create:mechanical_press` | 8 brass ingot, 8 iron sheet |
| 4 | Material Processing | 8 `create:crushed_raw_iron` | **2 deployer**, 4 precision mechanism |
| 5 | The Track Factory | adv `create:track_crafting_factory` | 2 track station, 4 railway casing, 1 super glue, 4 blaze cake |
| 6 | First Fueled Train | adv `create:train` | 8 blaze cake, 2 railway casing |
| 7 | Scheduled Round Trip | adv `create:conductor` | 2 track signal, 2 track observer, 1 display board, 2 display link |
| 8 | Route Survey | team checkmark | 64 track, 4 blaze cake |
| 9 | The Thousandth Block | team checkmark | 64 track, 1 track station |
| 10 | The Midpoint | team checkmark | 64 track, 2 track signal, 4 blaze cake |
| 11 | The Last Spike | team checkmark | 1 display board + line-open broadcast |
| 12 | Regular Service | team checkmark | in-service broadcast |

The rewards are deliberately front-loaded so the expensive part of the *next*
step is in your pocket before you hit its wall: the matched crushing wheels land
before the crafter/track-factory grind, the deployers land before the factory,
and the factory hands you the first stations, casing, glue, and fuel so the
first train is a short build away.

---

## Phase-by-phase factory shopping list

Quantities are a comfortable first build, not a hard minimum. Andesite alloy is
the universal currency; keep a stack coming.

### Phase A — Workshop & power (quests 1–2)
- 1 water wheel (or a windmill if no stream) for the first rotation
- 8+ andesite alloy, a few shafts and cogwheels
- 1 hand crank or waterwheel to bootstrap
- **Reward covers:** the matched pair of crushing wheels for Phase B

### Phase B — Processing & the press (quests 3–4)
- 1 mechanical press (kinetic, driven off your power line)
- The **2 crushing wheels** from the quest 2 reward — place them one block
  apart, axles aligned, so their teeth mesh; feed raw ore in the gap
- 1 basin + belts to move crushed ore to a furnace/blast setup
- **Reward covers:** 2 deployers + 4 precision mechanisms for the factory

### Phase C — The track factory (quest 5)
The factory that earns `create:track_crafting_factory`:
- 1 belt line carrying a supported **sleeper** (`#create:sleepers`; check JEI for
  the exact slab options in the installed Create version)
- **2 deployers** over the belt, each stocked with iron *or* zinc **nuggets**
- 1 **mechanical press** straddling the belt after the deployers
- Power and a stockpile of nuggets + sleepers
- Output: finished `create:track`, **4 per craft** on this server

Shopping total for the factory itself (beyond rewards): ~1 press, 2 deployers,
1 belt loop, funnels/hoppers to load nuggets and sleepers, 1 chest for output.

### Phase D — First fueled train (quest 6)
- 2+ **railway casing** (train bogeys use casing)
- 2 train bogeys + 1 train station to assemble from
- 1 controls block (train controls) + a seat
- A **fuel setup on the train** — see below
- **Reward covers:** 8 blaze cake to get rolling

### Phase E — Scheduling (quest 7)
- 1 train schedule, written with both station names
- 2 stations minimum (there and back)
- The reward's 2 track signals, 2 track observers, and display parts turn the
  toy loop into a real, signalled line

---

## Fuel — what "realistic" actually means

`realisticTrains = true` and `realisticFuelTanks = true` are on. Consequences:

- **A train will not move on nothing.** It burns fuel while running.
- **Solid fuel** (coal, charcoal, **blaze cake**) works when carried in a chest
  or barrel that is part of the train. Blaze cake burns far longer than coal —
  it is the practical mainline fuel.
- **Liquid fuel** goes in a **fuel tank** on the train. With
  `realisticFuelTanks = true` the tank only accepts *proper liquid fuels*
  (e.g. Create's liquid fuels), not water — so you cannot cheese it with a water
  bucket.

**Rule of thumb:** put a barrel of blaze cake on every locomotive and top it up
at a station. For a long line, keep a fuel chest at each terminus.

---

## Route shopping list

The route milestones (quests 8–12) are team checkmarks — the numbers below are
what a real build of that milestone costs, not a quest requirement.

### Route Survey (quest 8)
- Waypoints/markers at both ends and any hard grade changes
- A handcar or a cheap survey train to walk the line
- No track yet — just the plan and the stakes
- **Reward:** 64 track + 4 blaze cake to start laying

### The Thousandth Block (quest 9) — ~1,000 blocks of mainline
- **~1,000 `create:track`.** At ×4 output that is ~250 track crafts, or ~250
  sleepers + ~500 nuggets through the factory. Budget a few factory runs.
- With `maxTrackPlacementLength = 64` you lay up to 64 blocks per drag, so a
  1,000-block run is ~16 placements between stakes.
- 1 station at the far end (**reward** gives one)
- Gravel/dirt for grading; ballast to taste

### The Midpoint (quest 10) — passing loop
- 1 station or a passing siding halfway
- **2 track signals** (reward) to protect the two directions
- 1 track observer if you want auto-switching at the loop
- More track for the loop itself (**reward** gives 64 + fuel)

### The Last Spike (quest 11) — one continuous line
- Enough track to close the final gap
- Every signal block section wired so a scheduled train runs end to end
- 1 display board at a terminus (**reward**) to post arrivals

### Regular Service (quest 12) — daily running
- A **looping** schedule (not a one-shot) in the train controls
- Fuel chests topped up at both ends
- Green signals along the whole line
- Optional: display links posting live arrivals

---

## Quick config reference

| Setting | Value | Where |
|---------|-------|-------|
| Track sequenced-assembly output | **4** | `pack/datapacks/zz_newhaven_create_tweaks/.../sequenced_assembly/track.json` |
| `maxTrackPlacementLength` | **64** | `server/config-overrides/create-server.toml` |
| `realisticTrains` | **true** | `server/config-overrides/railways-server.toml` |
| `realisticFuelTanks` | **true** | `server/config-overrides/railways-server.toml` |
| Quest chapter | Engineering & Rail | `pack/config/ftbquests/quests/chapters/engineering.snbt` |

Structural, contract, and delivery-parity checks for all of the above live in
`scripts/tests/test_railway_questline.py`.
