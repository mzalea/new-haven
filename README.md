# New Haven

A cozy Minecraft pack: fish the seas, explore the deep, sail real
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
mods/     custom mod source — gooddog, hearthfolk, tempo, newhaven-trees,
          newhaven-core, newhaven-backpack, newhaven-villagers, and
          newhaven-inventory. Each is MIT and builds with ./gradlew jar
          (newhaven-trees is the verified prebuilt exception).
pack/     the data-driven pack: datapacks/ (shipping gameplay), config/
          (FTB Quests source), worldgen/ (version-locked Still Life +
          Lithosphere zips).
server/   the run rig (compose.yml).
client/   the install manifest (mod lists + settings).
wiki/     player and pack docs — placeholder for now.
LICENSE   MIT (covers the custom mods).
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

## Live dashboard

Run the local status dashboard on Arcturus:

```bash
python3 scripts/dashboard.py
```

Then open `http://127.0.0.1:8765`.

It shows the current pipeline state, desired `main` and `release/prod` SHAs,
beta/prod runtime health, and the published beta/prod client pack signals in one
place. It is loopback-only. Runtime and GitHub observations are read-only;
pipeline block controls write host-local state that self-hosted workflow gates
enforce.

For a persistent local instance:

```bash
systemctl --user link ~/projects/new-haven/systemd/new-haven-dashboard.service
systemctl --user daemon-reload
systemctl --user enable --now new-haven-dashboard.service
```
