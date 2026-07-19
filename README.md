# New Haven

A cozy ocean-to-plate Minecraft pack: fish the seas, explore the deep, sail real
ships, cook what you catch and grow — all on a seasonal clock, with no combat
pressure on the water.

- **Minecraft:** 1.21.1
- **Loader:** NeoForge 21.1.235
- **Java:** 21

## Two doors

- **[`server/`](server/)** — run a New Haven server. The [`compose.yml`](server/compose.yml)
  rig stands the pack up with [itzg/minecraft-server](https://github.com/itzg/docker-minecraft-server):
  it pulls the third-party mods, bind-mounts the custom jars from `mods/`, and
  mounts the version-locked worldgen from `pack/worldgen/`.
- **[`client/`](client/)** — install and play. The mod lists (client-side and
  shared) and client settings to match the server.

## What's in the repo

```
mods/     custom mod source — gooddog, hearthfolk, tempo, sleepatdusk,
          newhaven-trees. Each is MIT, has its own README, and builds with
          ./gradlew jar.
pack/     the data-driven pack: datapacks/ (shipping gameplay), config/
          (FTB Quests source), worldgen/ (version-locked Still Life +
          Lithosphere zips).
server/   the run rig (compose.yml).
client/   the install manifest (mod lists + settings).
wiki/     player and pack docs — placeholder for now.
LICENSE   MIT (covers the custom mods).
AGENTS.md agent guide for working in this repo.
```

## Running a server

1. Build the five custom mods — in each `mods/<mod>/`, run `./gradlew jar`.
2. Set `RCON_PASSWORD` in `server/.env`.
3. `docker compose --project-directory server -f server/compose.yml up -d`.

Seed is locked to `424015194276`; worldgen is Still Life + Lithosphere, pinned to
the vendored zips in `pack/worldgen/` so it can't drift.

## Principles

- Nothing is force-ordered. Quests appear as available; dependencies are soft.
- Seasons guide, they don't gate.
- Fishing is the year-round food source, bridging to cooking when winter farming sleeps.
- The ocean has no combat pressure by design.

---

The internal workshop — planning boards, design specs, build/land tooling, and
retired experiments — lives outside this repo in `~/projects/new-haven-archive/`
and in git history.
