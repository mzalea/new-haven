# Hearthfolk — dev & test flow

Server-driven villager mod for New Haven ([spec](../docs/specs/HEARTHFOLK_SPEC.md)).
Same workflow as `gooddog/` — each mod is a self-contained gradle project;
they share nothing but the global `~/.gradle` dependency cache.

## Toolchain

- NeoForge **21.1.235** / Minecraft **1.21.1** — pinned to what
  `server/compose.yml` runs; bump both together, never one alone.
- Java 21 toolchain, auto-provisioned by the foojay resolver (system JDK 25
  is fine — gradle fetches 21 itself).
- Parchment 2024.11.17 mappings, ModDevGradle 2.0.141.

## Build

```sh
./gradlew build --no-daemon
```

Jar lands at `build/libs/hearthfolk-0.1.0.jar`. First build decompiles
NeoForge (~5 min); after that it's seconds.

## Quick iteration (dev runs)

```sh
./gradlew runClient   # dev client with the mod loaded
./gradlew runServer   # dev server, --nogui
```

Dev runs use `run/` (git-ignored). Good for fast loops; NOT valid for
vanilla-client questions (the dev client has the mod loaded — see below).

## Test server (throwaway, clean baseline)

From the repo root:

```sh
docker compose --project-directory . -f archive/compose.hearthfolk-test.yml up -d
OPS=YourName docker compose --project-directory . -f archive/compose.hearthfolk-test.yml up -d   # with op powers
docker compose --project-directory . -f archive/compose.hearthfolk-test.yml exec minecraft-hearthfolk-test rcon-cli
```

- NeoForge server with ONLY the hearthfolk jar mounted (rebuild first —
  the jar is volume-mounted read-only, so `./gradlew build` then restart
  the container to pick up changes).
- Offline mode: any client can join without auth at `localhost:25900`
  (RCON on 25910; 257xx = seed-scan, 258xx = gooddog, **259xx = hearthfolk**).
- World state in `../hearthfolk-test/` (git-ignored); delete it for a
  fresh world.
- Full-pack compat smoke tests go against `server/compose.yml`, not this.

## Vanilla-client tests (Law 6 checks)

Anything the spec claims "reads on a vanilla client" (the store-backed trading
screen, bobber spike, sitting pose) must be verified by joining the test server above
with a **stock unmodded client** — the dev `runClient` proves nothing there,
because it has the mod (and its registrations) loaded.
