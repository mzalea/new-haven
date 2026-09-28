# Vendored jars

Patched jars here are **modified copies** of upstream mods, renamed with a `-nhN` suffix so they are
visibly non-stock. Each patch is SERVER-ONLY and minimal (usually removing one mixin), and must
never be shipped in the client pack — clients keep the stock upstream jar. Re-apply on any version
bump (we pin MC 1.21.1 / NeoForge 21.1.235, so bumps are deliberate).

## irisscalefix-1.3.1.jar (stock, client-only)
- **Upstream:** [Window Resize Fix (Iris & Distant Horizons)](https://www.curseforge.com/minecraft/mc-mods/window-resize-fix-iris-distant-horizons/files/8626217), by aimZG/mzg, MIT.
- **Source:** `https://edge.forgecdn.net/files/8626/217/irisscalefix-1.3.1.jar`
- **SHA-256:** `b1a35bace0247fbce0b005c414990d5fa9b74fff44e6cf7d9f1ab831dadb28cf`
- **Change:** none; stock 1.21.1 NeoForge release, vendored because it is not on Modrinth.
- **Why:** repairs Iris's stale depth attachments after resizing; prevents DH terrain drawing over nearby blocks.
- **Delivery:** raw Packwiz-managed client JAR via `scripts/gen-client-pack.sh`, both channels. Not installed on the server.
- **Verified:** owner reproduced the glitch by resizing, then reported it resolved with this JAR on DH 3.2.0-b / Iris 1.8.14-beta.1 / Sodium 0.8.13 / Sildur's Enhanced Default 1.20 Fancy, RTX 3060 on Linux. Lower-end hardware remains untested.

## letsdo-vinery-neoforge-1.5.3-nh1.jar
- **Upstream:** Let's Do Vinery 1.5.3 (Modrinth `lets-do-vinery:ZywXpLC6`), license "Custom".
- **Change:** removed `BoneMealItemMixin` from `vinery-common.mixins.json` and deleted the class.
- **Why:** that mixin refunds bonemeal (grows the stack back) whenever the player wears the full
  Winemaker armour set — an infinite-bonemeal exploit. It has no other effect. Removing it makes
  bonemeal consume normally; the Winemaker armour is otherwise untouched (still craftable/wearable).
- **Server-only is safe:** the mixin gated on `instanceof ServerLevel`, so a stock client jar is a
  no-op client-side — no desync, no need to distribute the patched jar to players.
- **Delivery:** delisted from `MODRINTH_PROJECTS` and bind-mounted in server/compose.yml +
  server/beta/compose.yml (so REMOVE_OLD_MODS prunes the stock download and only this loads).
- **Re-apply:** `unzip` upstream jar, drop `BoneMealItemMixin` from `vinery-common.mixins.json`,
  `rm net/satisfy/vinery/core/mixin/BoneMealItemMixin.class`, rezip, bump the `-nhN` suffix.
- **Verified:** newhaven-core bonemeal GameTest (real Vinery loaded) — full-set wearer consumes
  bonemeal (was refunded with the stock jar).
