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
