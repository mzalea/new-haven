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

_(none ready yet — items land here as their server half passes GameTests)_

<!--
Template for each item:

### <feature> — <one-line what to look for>
- **Server half verified:** <which GameTest / RCON script proves the logic works>
- **Setup:** <exact commands / coordinates>
- **Look for:** <the specific visual>
- **Known risk:** <prior art / expected failure mode>
- **If it fails:** <the shipping fallback>
-->
