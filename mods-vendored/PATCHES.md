# Vendored patched jars

Jars here are **modified copies** of upstream mods, renamed with a `-nhN` suffix so they are
visibly non-stock. Each patch is SERVER-ONLY and minimal (usually removing one mixin), and must
never be shipped in the client pack — clients keep the stock upstream jar. Re-apply on any version
bump (we pin MC 1.21.1 / NeoForge 21.1.235, so bumps are deliberate).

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
