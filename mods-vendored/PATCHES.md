# Vendored jars

Patched jars here are **modified copies** of upstream mods, renamed with a `-nhN` suffix so they are
visibly non-stock. Most patches are SERVER-ONLY and minimal (usually removing one mixin), and are
never shipped in the client pack — clients keep the stock upstream jar. The exception is the Dynamic
Trees fork: it changes rendering, so server and client run the same patched jar and the client pack
ships it. Re-apply on any version bump (we pin MC 1.21.1 / NeoForge 21.1.235, so bumps are deliberate).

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

## create-1.21.1-6.0.10-nh1.jar
- **Upstream:** Create 6.0.10 (Modrinth `create:UjX6dr61`), MIT. Stock SHA-256
  `ef87fe5709f1ba1f5b8bb20a2925b5afb4669e178fd6d8bf10c167759eefe37a`, built from Create commit `ac0c444d`.
- **Change:** 3 class files swapped into the stock jar (`Contraption`, `Contraption$1`,
  `PulleyBlockEntity`); everything else is byte-identical. Rope placement and contraption block
  placement now replace unbreakable blocks when they are replaceable, instead of skipping them.
- **Why:** Still Life caps hanging vines with invisible level-0 `minecraft:light` blocks. A rope pulley
  moved through them, then on stop left a gap in the rope and dropped the carried block, so the next
  start came up at the wrong height (an elevator that vanished at y88 and snapped back to y99).
  Bedrock and barriers are still skipped. Submitted upstream from `mzalea/Create` branch
  `fix/pulley-light-blocks`; drop this jar once a Create release includes it.
- **Server-only is safe:** both code paths run only on the server, so clients keep stock Create
  (pulled in `scripts/gen-client-pack.sh` `CLIENT_ONLY` at the same version).
- **Delivery:** delisted from `MODRINTH_PROJECTS` and bind-mounted as `create.jar` in server/compose.yml
  + server/beta/compose.yml. itzg removes the stock download on the next boot.
- **Re-apply:** check out Create at the release's `Git-Hash` (jar manifest), confirm a plain
  `./gradlew jar` reproduces the stock class bytes, apply the upstream commit, build, and swap the
  changed classes into the stock jar with `zip`. Bump the `-nhN` suffix.
- **Verified:** Create gametest `ropePulleyLightBlocks` (fails stock, passes patched; all 65 pass);
  scratch-server replay of the prod region with the affected elevator (see the PR).

## dynamictrees-neoforge-1.21.1-1.7.2-nh3.jar (both sides)
- **Upstream:** Dynamic Trees 1.7.2 (Modrinth `dynamictrees:G4uJ0UA0`), MIT. Fork base is upstream
  `release/1.21.1` at `8bf66d83` (the 1.7.2 release branch head).
- **Source:** `mzalea/DynamicTrees` branch `nh/1.21.1`, commit `5b4b3f54`.
- **SHA-256:** `ee8328a2f9522e1fbadb0e18b5b13d29e8917b23c331f06ba88138b647d834b6`
- **Change:** a rebuilt jar, not a class swap. Pad-shaped crowns, a column leaf kit for narrow
  columnar trees, chamfered log models, buttress roots, branch stubs, moss and biome tint; the
  `bole_taper` species property and the `spreading` growth logic the treepack's species use. The leaf
  fringe is off by default. Worldgen rot stops when a branch could not be removed, which fixes a
  recursion that hung chunk generation.
- **Why:** the tree overhaul (#351). The overhaul treepack's species use `bole_taper` and `spreading`,
  which stock DT does not have.
- **Both sides:** the models are client rendering and the growth logic is server-side, so server and
  client must match. This is the first patched jar both sides run. Shipped as a raw jar in
  `scripts/gen-client-pack.sh` `VENDORED_JARS`; the stock `dynamictrees.pw.toml` that Dynamic Trees
  Plus pulls in as a dependency is removed there.
- **Delivery:** delisted from `MODRINTH_PROJECTS` and bind-mounted as `dynamictrees.jar` in
  server/compose.yml + server/beta/compose.yml. itzg removes the stock download on the next boot.
- **Re-apply:** rebase `nh/1.21.1` onto the new upstream release, bump `mod_version` to the next
  `-nhN`, `./gradlew :neoforge:build` with JDK 21 (runs the fork's JUnit tests), copy
  `neoforge/build/libs/dynamictrees-neoforge-1.21.1-<version>.jar` here and update both composes and
  `VENDORED_JARS`.
- **Verified:** fork JUnit tests 16/16 (`ChamferProfileTest`, `FoliageBlendTest`, `BarkUvTest`,
  `PadCellKitTest`).
