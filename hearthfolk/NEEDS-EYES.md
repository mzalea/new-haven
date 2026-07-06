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

### Shop stand renders in the world + wares readout — ready now
- **Server half verified:** `scripts/hearthfolk-smoke.sh` (block registers,
  places, claims) + `StandGameTests`.
- **Setup:** `./dev.sh deploy`, join `localhost:25900`, op yourself, then:
  `/setblock ~ ~ ~ hearthfolk:shop_stand`, right-click it, `/give @s minecraft:wheat`
  and (as the owner is a villager, not you) just watch the chat readout.
- **Look for:** a solid block with the **oak-planks placeholder model** (NOT a
  black/magenta missing-texture cube — that would mean the blockstate/model JSON
  didn't load). Right-clicking prints a wares line in chat.
- **Known risk:** low — placeholder model uses a vanilla texture, so no custom
  art is required yet.
- **Follow-up (not yet built):** wares rendered *on* the stand need a
  BlockEntityRenderer (client content-registration, Law 6). Until then the chat
  readout is the wares surface. File a NEEDS-EYES update when the BER lands.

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
