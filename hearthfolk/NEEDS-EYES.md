# Hearthfolk — needs human eyes

The irreducible visual checks that can't be verified headless (spec §9.3). Each
is built behind the automated layer; a human just has to join a **stock unmodded
client** and look. The dev `runClient` does NOT count — it has the mod loaded.

## How to run any check here

```sh
cd hearthfolk && ./dev.sh deploy        # build jar + start test server on :25900
```
Then join `localhost:25900` with a vanilla 1.21.1 client (offline mode is on).
Op yourself if needed: `OPS=<yourname> docker compose -f compose.hearthfolk-test.yml up -d`.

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
