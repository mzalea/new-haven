# Hearthfolk — needs human eyes

The irreducible visual checks that can't be verified headless (spec §9.3). Each
is built behind the automated layer; a human just has to join a **stock unmodded
client** and look. The dev `runClient` does NOT count — it has the mod loaded.

## How to run any check here

```sh
cd mods/hearthfolk && ./dev.sh deploy        # build jar + start test server on :25900
```
Then join `localhost:25900` with a vanilla 1.21.1 client (offline mode is on).
Op yourself if needed: `OPS=<yourname> docker compose --project-directory . -f archive/compose.hearthfolk-test.yml up -d`.

---

## Queue

### Store-backed trading screen on a stock client — ready now
- **Server half verified:** `scripts/hearthfolk-smoke.sh` (stores → offers →
  trade loop, 10/10) + `RoleGameTests` (compile-clean; execution blocked here,
  TESTING.md).
- **Setup:** `./dev.sh deploy`, join `localhost:25900`, op yourself, then:
  summon a farmer-profession villager, stand next to it and run
  `/hearthfolk stores add minecraft:wheat 20`, right-click the villager.
- **Look for:** the vanilla trading screen showing a wheat offer priced in
  emeralds with **5 uses** (20 wheat / 4-batch); buy it out → the offer shows
  sold-out crosses; re-open after `/hearthfolk stores add` → restocked. No mod
  on the client, no custom UI — pure vanilla screen (Law 6).
- **Known risk:** low — offers are plain vanilla `MerchantOffers`; the check is
  that the sell-out/restock rhythm *feels* right on a real screen.

### Shop stand renders in the world — PARKED (Farmer's Market branch, spec §6)
- The stand block no longer registers in v1 (`FarmersMarket.ENABLED` = false);
  its assets live in `parked/farmers-market/`. The old render check (oak-planks
  placeholder model, chat wares readout, later a BlockEntityRenderer) moves to
  that branch wholesale.

### Fisher v1 stagecraft reads from a distance — built, needs a look
- **Built:** the full §4.2.2 GoFish chain (locate → walk → stand at the water's
  edge → rod in hand → cast swing → splash/bubble particles + vanilla fishing
  ambience → catch moment → ~30-tick catch reveal → deposit). v1 is
  particles + sound; **no bobber entity, no sitting** (rulings note §3). The
  catch chain is GameTested on a real server (synthetic terrain); these checks
  are the "does it read right" pass a headless test can't make.
- **Setup:** `./dev.sh deploy`, join a stock 1.21.1 client, build a small dock
  or shoreline over 2-deep water near a Fisher (or `/hearthfolk fish <villager>`
  to force a catch for inspection). Watch a dawn→dusk day.
- **Look for:** the Fisher walks to the water's edge and stands facing it, rod
  in hand; splash/bubble particles + fishing splash sounds play over the bob
  point; on a catch the rolled fish is held up for a beat before it banks; at
  dusk he stops and MEETs. From ~20 blocks it should read as "that villager is
  fishing" without any client mod.
- **Known risk:** low — all vanilla-client-safe primitives (held item, swing,
  server particles, positional sounds). The open question is purely aesthetic
  cadence (particle density, catch interval), tunable via `FishTuning`.

### Fisher picks a structure-mod dock (Tidal Towns) — needs a structure world
- **Built:** `LocateFishingSpot` prefers plank/fence blocks over plain
  shoreline; a GameTest proves the preference with a synthetic plank dock. A
  Tidal Towns dock is exactly that block pattern, so it should qualify with zero
  integration — but that's unverified against the real structure.
- **Setup (not cheap headless):** generate a world with Tidal Towns, find a
  coastal village with a dock, drop a Fisher, watch where he stands.
- **Look for:** the Fisher stands on the structure's actual dock planks, not the
  bare shoreline beside it.
- **Known risk:** low-to-medium — depends on the dock being plank/fence-tagged
  and reachable within the leash; if he picks shoreline instead it's a scoring
  tweak, not a failure.

### Villager-owned fishing bobber — retired spike, future follow-up lane
- The old FishingHook owner-type mixin spike is **retired** (rulings note §3).
  If the Fisher ever gets a real line-in-the-water it will be our own registered
  `VillagerBobberEntity` + client renderer reusing the vanilla bobber model — a
  separate follow-up lane, not a mixin. v1 ships particles + sound and does not
  need it; no eyes required until that lane is built.
### Ambient job-site beat reads on a stock client — ready now
- **Server half verified:** `AmbientBeatGameTests` (7/7 — swing, held item,
  dusk release, winter fireside, POI skip, classifier, degraded cases) +
  `AmbientBeatCodecTest`/`BeatScheduleTest`/`NitwitLeisureTest` (25 JUnit).
- **Setup:** `./dev.sh deploy`, join `localhost:25900`, op yourself, then
  spawn a professioned villager that has no working role and let it claim a
  job site — e.g. a librarian (needs a lectern) or a mason (needs a
  stonecutter). Stand a player within 48 blocks so the beat's driver runs.
- **Look for two things, both unverified headless:**
  1. **Held item** — does a *vanilla* villager render the row's main-hand item
     (book for librarian, brick for mason) during its work band? Vanilla
     villagers do not normally render hand items; this may show nothing on a
     stock client. If it doesn't render, the swing+particle+sound still read —
     flag it and we decide whether the held item is worth a client component.
  2. **Particle + sound cadence** — enchant/page-turn (librarian), crit/
     grindstone (mason), or the furnace-crackle fallback for anything else —
     emitted at the job-site block, swing every 60–100 ticks, sound jittered
     per villager. Two of the same profession must **not** clang in phase.
- **Nitwit at-leisure:** with surface water nearby, a nitwit should loiter
  facing the water (standing, no seat); near a working villager it should walk
  over and watch. In a bare flat village it just wanders — verify nothing
  errors or freezes.
- **Known risk:** medium on the held-item render (see above); low on
  particle/sound (plain server-side primitives).

### Lumberjack fell-trip on the real Dynamic Trees jar — client-bound, DT boundary verified
- **DT boundary verified headless (2026-07-11, throwaway DT server, hearthfolk +
  dynamictrees-1.7.2 + DynamicTreesPlus-1.3.2 on NeoForge 21.1.235):** the three
  mods co-load clean (DT even registers a hearthfolk tree pack), and the exact
  registry ids `DynamicTrees.java` binds all resolve in the real jar —
  `dynamictrees:oak_sapling` (block), `dynamictrees:oak_branch` (trunk block),
  and `dynamictrees:oak_seed` item (summons as "Oak Acorn"). `birch`/`spruce`
  etc. live under the `dynamictrees` namespace, which the two-namespace lookup
  already handles (`dynamictreesplus:birch_sapling` is correctly absent). So the
  integration binds — it will not silently no-op. Surfaced nothing to fix.
- **Why the fell trip itself needs a client (not RCON):** `LumberjackDriver`
  gates on a player within `WAKE_RADIUS`=128 (§3.6 hibernation bubble) and there
  is **no `/hearthfolk lumberjack` force command** — unlike `fish`/`cook`/`work`,
  the Day Trip has no RCON window past the proximity gate. And the default
  `archive/compose.hearthfolk-test.yml` mounts only the hearthfolk jar (no DT), so
  `:25900` as shipped is a vanilla-tree world; a DT-bearing server is required.
- **Setup:** stand up a NeoForge 1.21.1 server with the hearthfolk jar **and**
  the DT + DTPlus jars in `mods/` (the throwaway used
  `server/data/mods/dynamictrees-neoforge-1.21.1-1.7.2.jar` +
  `DynamicTreesPlus-neoforge-1.21.1-1.3.2.jar`), join a stock client, and drop a
  `fletcher`-profession villager in a village near standing DT trees. Watch a
  spring→autumn set of days.
- **Look for (the fell-trip day, lane brief §4.3):** at the village edge a
  `<species>_sapling` gets placed and **grows** on DT's own random tick; a
  mature trunk gets **felled to inventory logs** (the flood-fill clears the DT
  branch/leaf blocks); the **axe→log swap reads** in-hand at the fell midpoint;
  and the **stump replants**. Then the captain feel pass.
- **Known risk:** medium — the headless boundary proves the ids bind and the
  mods coexist, but the plant→grow→fell→replant round-trip and the held-item
  swap are visual/temporal and only read on a live client.

### Villager-owned fishing bobber renders — pending Fisher milestone
- **Server half:** spike done (see spec §4.2.2) — a villager owner makes vanilla
  discard the hook on tick 1, so it needs an owner-type mixin. Not built yet
  (Fisher is milestone 2; Farmer is current).
- **Setup (once the Fisher bobber lands):** `./dev.sh deploy`, join a stock
  client, find a Fisher on a dock mid-cast.
- **Look for:** the bobber entity + line rendering over the water.
- **Known risk:** high. Prior art (Create Deployer) fails client-side with
  "null is not a valid owner" → expect an invisible hook + a logged error, not a
  crash. If it renders, that's the win; if not, we ship the fallback.
- **If it fails:** the §4.2.2 particle/sound stagecraft ships regardless and
  reads correctly from any dock-watching distance.
