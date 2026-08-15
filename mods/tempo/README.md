# New Haven Tempo

A server-side pacing mod: independent rate multipliers for crop growth, baby
growth, and breed cooldown, plus a novel gestation delay. It is the lever for
launch husbandry and growth pacing instead of the global `randomTickSpeed` trap.

Minecraft 1.21.1 · NeoForge · Java 21 · mod id `tempo` · version 0.1.0 · MIT · server-side

## What it does

- Configuration lives in `tempo-common.toml` via NeoForge `ModConfigSpec`.
- Each category has a default multiplier plus an override list; override entries
  are `"key=value"` strings where a `#`-prefixed key is a tag and any other key
  is a concrete registry id (concrete id beats tag beats category default).
- Crop growth is scaled through `CropGrowEvent.Pre` (slow-down is exact,
  speed-up is monotonic and approximate).
- Baby-to-adult aging and post-breed cooldown are scaled on the `AgeableMob` age
  step; a larger multiplier drains the cooldown faster.
- Gestation is a per-mother serialized `AttachmentType`: on a successful breed
  the instant baby is deferred and the mother delivers after the configured
  delay.
- Vanilla-neutral at its defaults — every multiplier is `1.0` and gestation is
  `0` ticks, so an un-tuned pack behaves exactly like vanilla.
- Written entirely against events, no mixins.

## Build

```
cd mods/tempo && ./gradlew build
```

## Design

Configuration and tuning intent are documented in `config.md` in the project
archive (`~/projects/new-haven-archive/docs/specs/`) and in git history.
