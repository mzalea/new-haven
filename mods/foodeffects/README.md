# New Haven Food Effects

A data-driven food-effects mod: it attaches nutrition/saturation and season-gated potion
effects to items via a single JSON, and hosts the in-house loot-firewall global loot modifier.

Minecraft 1.21.1 · NeoForge · Java 21 · mod id `foodeffects` · version 0.1.0 · MIT

## What it does

- Reads `data/foodeffects/food_effects.json`, which ships empty so the mod is vanilla-neutral
  until a datapack fills it. Each entry names an item plus optional nutrition, saturation, and
  an effects array.
- Attaches `minecraft:food` component values (nutrition/saturation) to configured items via
  NeoForge's `ModifyDefaultComponentsEvent`, preserving each item's existing food properties.
- Applies potion effects when a configured food is eaten, with optional season gating driven by
  a reflection-based Serene Seasons soft dependency (loads cleanly whether or not Serene Seasons
  is present; a config flag is the kill switch).
- Hosts `LootFirewallModifier`, a tag-driven global loot modifier that strips rare/trophy fish
  and prestige ingredients from loot tables.
- Server-relevant, with a client side for item/effect sync (declared side `BOTH`).

## Build

```
cd mods/foodeffects && ./gradlew build
```

## Design

The food-economy and effect-map design lives in `docs/specs/TABLE_SPEC.md` and
`docs/specs/RECIPE_BOOK.md`.
