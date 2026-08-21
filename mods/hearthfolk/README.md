# Hearthfolk

A villager economy mod: trade with villagers on their vanilla trading screen,
backed by real per-village stores. Roles do daily work that stocks and consumes
those stores, and a seasonal day-clock drives their schedules.

Minecraft 1.21.1 · NeoForge · Java 21 · mod id `hearthfolk` · version 0.1.0 · MIT

## What it does

- **Working roles** — Farmer, Fisher, Butcher, Shepherd, Lumberjack, Herbalist,
  Tinker, and Cartographer install on their matching vanilla professions and each
  perform real, visible daily work (harvest, fish, cook, shear/breed, fell/replant
  trees, brew, forge, sell sea charts).
- **Conserved emerald economy** — each village keeps a per-item stock ledger.
  Offers rebuild from live stock (items sell out and restock), a daily-capped buy
  faucet lets players sell crsource notes back, and item/emerald totals are conserved
  by construction.
- **Seasonal day-clock** — a day-band schedule (via Serene Seasons when present)
  drives work bands and seasonal production multipliers; both are data-driven
  (`data/hearthfolk/season_overrides/`, `data/hearthfolk/stock_tables/`).
- **Persistent residents** — roled villagers are enrolled as village residents:
  they respawn at their bed on death, relink after a zombie cure, and re-pair to
  the nearest free bed, so a village keeps its cast.
- **Ambient theater** — any professioned villager without a working role still
  visibly works at its job-site block; nitwits idle believably.
- **Predominantly server-side** — v1 registers no client content and uses no
  mixins; behavior rides vanilla AI and first-class Brain/POI APIs.

Stock tables, season overrides, chart targets, and ambient beats are all
datapack JSON — tuning the economy needs no mod rebuild.

## Build

```sh
cd mods/hearthfolk && ./gradlew build
```

The jar lands in `build/libs/`.

## Design

Full design and behavior authority: `HEARTHFOLK_SPEC.md` in the project archive (`~/projects/new-haven-archive/docs/specs/`) and in git history.
