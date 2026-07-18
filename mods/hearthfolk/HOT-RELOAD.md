# Hearthfolk Hot Reload Spike

Purpose: cut the edit-test loop for Hearthfolk behavior and visual stagecraft from
"rebuild jar, restart server, relaunch client" to "save Java file, recompile,
observe next tick" where Minecraft's lifecycle allows it.

## What This Is

This is an opt-in NeoForge development harness. It does not change normal builds,
GameTests, RCON smoke tests, or the packaged demo server.

The hot path runs Minecraft from Gradle's class-directory runtime instead of a
packaged jar, then relies on HotswapAgent/JBR enhanced class redefinition to
replace loaded classes after `compileJava` writes new `.class` files.

The wrapper scripts stage the full demo modpack from `demo/data/mods` into
`runs/hot-client/mods` and `runs/hot-server/mods` before launch, skipping
`hearthfolk*.jar` and `ClimateRivers*.jar`. Hearthfolk is loaded from
classes/resources by ModDevGradle. ClimateRivers is skipped only for this dev
launcher because vanilla command/registry validation runs before FML's mod list
is populated, which trips ClimateRivers through PuzzlesLib; the packaged Docker
demo still runs the normal full mod set.

## Requirements

- JetBrains Runtime 21/25 or another DCEVM-capable JDK that accepts:
  `-XX:+AllowEnhancedClassRedefinition -XX:HotswapAgent=core`
- `hotswap-agent-core.jar` installed where that runtime expects it:
  `$HOT_RELOAD_JAVA_HOME/lib/hotswap/hotswap-agent-core.jar`
- `HOT_RELOAD_JAVA_HOME` exported to that runtime before launching Gradle, unless
  using this machine's staged marker file below

This machine has been staged with a local runtime marker at:

```text
~/.local/share/new-haven/hot-reload/current-jbr-home
```

Recreate or update that local runtime with:

```bash
cd hearthfolk
./scripts/hot-reload-install-runtime.sh
```

The wrapper scripts auto-detect this marker when `HOT_RELOAD_JAVA_HOME` is not
already set, and force Gradle's Java toolchain lookup to that runtime so the game
JVM gets the hotswap-capable JBR.

The hot runs use HotswapAgent `core` mode, not `fatjar` mode. Minecraft/ModLauncher
owns Log4j2 classloading very early, and the generic Log4j2 framework plugin in
`fatjar` mode throws during bootstrap. Core mode keeps the JVM hotswap pieces we
need without framework plugins trying to patch Minecraft's bootstrap stack.

Check the shell:

```bash
cd hearthfolk
./scripts/hot-reload-doctor.sh
```

## Run Loop

Terminal 1, continuous compile:

```bash
cd hearthfolk
./scripts/hot-reload-loop.sh
```

Terminal 2, client:

```bash
cd hearthfolk
./scripts/hot-reload-client.sh
```

Optional terminal 3, dedicated server:

```bash
cd hearthfolk
./scripts/hot-reload-server.sh
```

Connect the hot-reload client to `localhost:25565`. Do not connect it to the
packaged Docker demo server on `localhost:26700`; that server is for Prism/jar
acceptance and is not hot-reload-backed.

For fastest early proof, start with `runClientHotReload` and a single-player test
world. For near-full-pack client/server testing, run `hot-reload-loop.sh`,
`hot-reload-server.sh`, and `hot-reload-client.sh`, then join `localhost:25565`.

## Expected To Reload

- Method-body changes in existing role drivers, planners, command handlers, and
  render helpers.
- Most small helper changes once the class has already been loaded.
- Datapack-backed Hearthfolk tables after `/reload`: stock tables, chart targets,
  season overrides, and ambient beat rows.
- Asset/resource edits after `F3+T`.

## Expected To Need A Manual Reset Or Restart

- New blocks/items/entities/attachments/activities/schedules: NeoForge registries
  are startup/frozen state.
- New `@EventBusSubscriber` classes: discovery and registration happen during mod
  construction.
- Renderer/layer registration: Minecraft stores providers/instances that must be
  rebuilt explicitly.
- Changing superclass/interface hierarchy: HotswapAgent documents this as outside
  enhanced redefinition.

## First Proof Test

1. Launch `hot-reload-loop.sh`.
2. Launch `runClientHotReload`.
3. Enter a world and trigger an existing Hearthfolk command or driver beat.
4. Change only a string, particle choice, sound choice, or timing constant used
   inside an already-loaded method.
5. Wait for `compileJava` to finish.
6. Trigger the same behavior again without restarting Minecraft.

If this works, the next investment is a stable dev dispatcher: register one set of
events at startup, then delegate into reloadable role/render services. That avoids
the startup-only `@EventBusSubscriber` boundary for most day-to-day behavior work.
