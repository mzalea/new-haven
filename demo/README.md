# New Haven demo showcase

A dev/validation harness: one server running **both** custom mods — Hearthfolk
(villagers) and Good Dog (trainable wolves) — with the spawn area pre-built so you
can walk a short loop and see every unique behavior in the least in-person time.
Ships nothing into the pack.

The two mods have opposite tempos, so the demo drives them differently:

- **Hearthfolk** work on a day-clock schedule. Everything they need (jobsite, bed,
  crops/water/pen/bushes/grove, stocked stores) is pre-placed, so you don't wait for
  the schedule — `/function demo:work` forces every villager's work beat at once.
- **Good Dog** behaviors are command-triggered and need *you* as the owner, so the
  dogs are staged to you and each behavior fires from a one-line function.

## Launch

```bash
# 1. build the custom jars if stale
(cd gooddog && ./gradlew assemble) && (cd hearthfolk && ./gradlew assemble)

# 2. assemble the mod set (109 pack jars + the two fresh custom jars)
./demo/assemble-mods.sh

# 3. boot — set DEMO_PLAYER to YOUR Minecraft name (needed to run /function and own dogs)
DEMO_PLAYER=YourMcName docker compose -f demo/compose.demo.yml up -d
#    wait for "Done" (docker logs -f new-haven-demo | grep Done)

# 4. install the demo datapack
./demo/stage.sh

# 5. join  localhost:26700  (offline mode), then in chat build the whole scene:
/function demo:go
```

`/function demo:go` builds everything in one go — the plaza ring, every villager at
its stall (jobsite + bed + crops/water/pen/bushes/grove), the stocked stores, the Good
Dog yard, and your three career dogs — then prints the walkthrough in chat. It runs
in-game on purpose: villagers summoned while no player is online get culled by the
pack's optimizers, so the scene is built around you, where chunks are ticking. Re-run
it any time to reset the scene. Delete `demo/data/world` for a brand-new world; re-run
`./demo/assemble-mods.sh` after rebuilding a jar.

> If `/function` says "unknown or insufficient permission", you weren't opped — set
> `DEMO_PLAYER` before `up`, or run `op YourMcName` in the server console once.

## The one command that does the most

`/function demo:work` — forces **every** hearthfolk to run its work beat right now.
Stand in the plaza, run it, and the whole ring animates at once: Farmer harvesting,
Fisher casting, Butcher's smoker, Shepherd shearing, Tinker's anvil, Herbalist's brew,
Lumberjack heading for the grove, Cartographer surveying.

## Layout — a tight ring around spawn (0, 64, 0)

Central bell = the village meeting point. Stalls face inward; each has a sign, its
jobsite, a bed, and the environment its role needs. The Good Dog yard is just north.

| Dir | Stall | See it | Trade |
|-----|-------|--------|-------|
| E   | **Farmer** | `demo:work/farmer` — harvest + replant, midday deposit | buys crops for emeralds |
| SE  | **Fisher** | `demo:work/fisher` — cast cycle at the pool, catch reveal | sells cod/salmon |
| S   | **Butcher** | `demo:work/butcher` — smoker raw→dish, meal display at bell | buys raw fish/meat, sells FD dishes |
| SW  | **Shepherd** | `demo:work/shepherd` — shear real wool (spring also breeds) | sells wool/leather |
| W   | **Lumberjack** | `demo:work/lumberjack` — walk to grove, fell, haul log | sells logs |
| NW  | **Herbalist** | `demo:work/herbalist` — berry round + brew loop | sells potions/berries |
| N   | **Tinker** | `demo:work/tinker` — anvil clang beat | sells iron tools |
| NE  | **Cartographer** | `demo:work/cartographer` — waterside survey | sells sea charts |
| —   | **Librarian** (ambient) | generic job-site beat at the lectern | none (ambient tier) |
| —   | **Nitwit** (by the dock) | waterside idle / work-watch | none |

**Trades:** right-click any working villager to open the trade screen — offers are
rebuilt live from the stocked village stores, so buy/sell faucets are visible on the
first interact.

## Good Dog yard (north gate)

`demo:go` gives you three maxed, bonded career dogs — **Rex** (Working), **Duke**
(Patrol), **Skip** (Trail) — each with its full career line. Trigger any behavior:

| Function | Dog | What to watch |
|----------|-----|---------------|
| `demo:dog/fetch` | Rex | retrieves a dropped bone to your feet |
| `demo:dog/herd` | Rex | nudges the penned cows toward the lantern post |
| `demo:dog/muster` ★ | Rex | gathers livestock and drives them to the pen autonomously |
| `demo:dog/alert` | Duke | creeper → crouch-growl (THREAT_SNEAK) |
| `demo:dog/alert-ranged` | Duke | skeleton → stiff-ears (THREAT_RANGED) |
| `demo:dog/alert-group` | Duke | three mobs → forward stance (THREAT_GROUP) |
| `demo:dog/intercept` | Duke | bodyblocks a zombie (knockback, 0 dmg) |
| `demo:dog/hold` ★ | Duke | pins a zombie (frozen). Release: `/gooddog release Duke` |
| `demo:dog/scout` | Skip | ranges ahead; two barks = FOUND, whine = can't path |
| `demo:dog/courier` | Skip | off-screen run — spawns in from a distance, runs in |
| `demo:dog/leadhome` ★ | Skip | trails to your last death point and leads you back |
| `demo:dog/howl` ★ | any | Pack Howl (needs 2+ ★ dogs) — weak mobs scatter |

`/gooddog signal Duke` prints Duke's last posture if you miss it. `/gooddog info <dog>`
shows level/career/points. `★` = career capstone.

**Composure ladder:** `/function demo:composure` spawns five bonded dogs at levels
3/6/9/12/15 — Manners → Heel → Sense → Poise → Bonded. `/gooddog composure <dog>`
reads each band. Higher-level dogs visibly shed vanilla wolf jank (follow distance,
auto-sit, won't drown, settle by fire).

## Clock & seasons (for schedule-gated reads)

- Clock: `demo:morning` `demo:midday` `demo:dusk` `demo:night` — jump the day band
  (daylight cycle is frozen so it stays put). `demo:work` is faster for the work beats.
- Seasons: `demo:season/spring|summer|autumn|winter`, then `demo:work` to see seasonal
  variation — Herbalist's spring berry peak, Shepherd's spring breeding, winter
  fireside idle.

## Cleanup

`/function demo:reset` clears the mobs/items spawned by the dog triggers (keeps
villagers, dogs, and the herd cows). Tear down the server with
`docker compose -f demo/compose.demo.yml down`.

## Notes

- Flat world, surface grass at y=63; the scene is built on y=64. Creative + flight,
  `keepInventory`, mob spawning off (summoned demo mobs are persistent).
- **Roles run two ways.** Farmer/Fisher/Shepherd/Butcher have force commands
  (`demo:work/*` fires an instant beat). Lumberjack/Herbalist/Tinker/Cartographer are
  driven by per-tick drivers gated on the day band — their `demo:work/*` sets the clock
  to MORNING and they perform over the next ~10-20s. `demo:work` does both at once.
- **Lumberjack felling is real Dynamic Trees.** The grove is three genuine DT oaks
  (rooted `settree` trees with the trunk base thickened to a mature radius), so the
  Lumberjack detects a fellable DT trunk and runs its real DT fell path — walks out,
  fells an oak, hauls the log home — not a vanilla stand-in.
- The mod set is the confirmed-core pack (109 jars) plus the two custom jars — the same
  set that boots clean for pack-boot — so every companion-dependent behavior (Farmer's
  Delight dishes, Aquaculture catch, Serene Seasons, Better Days) is present.
