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

The dashboard lives in [`apps/pipeline-dashboard/`](apps/pipeline-dashboard/) — a
dependency-light TypeScript app (Node stdlib plus `gh`/`docker`/`ssh`). Run it on
Arcturus:

```bash
cd apps/pipeline-dashboard
npm ci
npm run build
npm start
```

Then open `http://127.0.0.1:8765`.

It shows each release lane as a stage graph — source, checks, deploy, server, and
client pack flow along a rail whose colour and commit token track where the latest
commit is and how each stage is doing. It surfaces the desired `main` and
`release/prod` SHAs, beta/prod runtime health, live player counts, published client
pack signals, and the promotion drift between main and prod. Each stage streams its
live console (logs of the running or last run); the server stage streams the live
Minecraft server log; and build/beta stages can be re-run from the same commit in
place. It is loopback-only.

The pipeline is defined by a declarative spec and driven through a pluggable
provider (GitHub Actions today), so the same dashboard can front other projects
and hosts. Pipeline block controls write host-local state that self-hosted
workflow gates enforce. The only path to production is a guarded **Promote**: it
fast-forwards `release/prod` to `main` (which fires the prod deploy) and refuses
unless prod is empty and `main` is a clean fast-forward, behind a typed
confirmation. Prod stage re-runs are never triggerable from the dashboard.

For a persistent local instance:

```bash
systemctl --user link ~/projects/new-haven/systemd/new-haven-dashboard.service
systemctl --user daemon-reload
systemctl --user enable --now new-haven-dashboard.service
```
