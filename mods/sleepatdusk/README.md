# New Haven Sleep at Dusk

A server-side micro-mod: passive animals settle where night falls at dusk and wake at dawn.

Minecraft 1.21.1 · NeoForge · Java 21 · mod id `sleepatdusk` · version 0.1.0 · MIT · server-side

## What it does

- A `LevelTickEvent.Post` handler samples each server level's time of day and runs a settle window between configurable `dusk_tick` (default 13000) and `dawn_tick` (default 23000) ticks; the window may wrap past midnight.
- Inside the window, `SettleGoal` pins each covered passive mob near where night fell — claiming its MOVE/JUMP AI flags, stopping navigation, and applying a transient movement-speed slowdown so it holds position instead of wandering.
- At dawn the goal is removed, clearing the slowdown and handing control back to vanilla AI; a per-chunk-per-day set makes settling once-per-night without re-touching already-settled chunks.
- Covers vanilla Cow, Pig, Sheep, and Chicken by type, plus Naturalist deer and ducks via a soft-dep class-name check (guarded by `ClassNotFoundException`, so the mod loads clean with or without Naturalist).
- Hostiles are never touched — `Monster` and its subclasses resolve to no settle kind regardless of config.
- Tuned through a NeoForge `ModConfigSpec` (`sleepatdusk-common.toml`): every per-kind flag defaults `false`, so the mod is vanilla-neutral until a pack opts kinds in.

## Build

```
cd mods/sleepatdusk && ./gradlew build
```
