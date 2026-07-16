# Lane 02 — v1 loot-datapack smoke (2026-07-12)

Proves the Aquaculture fishing-loot override surface works via a datapack
before any larger catch-table authoring (SEA_SPEC §11.1 first smoke test).
Aquaculture-only dedicated server, one boot, no client.

## What was loaded

- **Mods:** Aquaculture 2 `2.7.21` **only** (hardlinked from
  `server/data/mods/Aquaculture-1.21.1-2.7.21.jar` into the gitignored
  `server/aquaculture-smoke/mods/`; not copied into git).
- **Toolchain:** Minecraft `1.21.1` / NeoForge `21.1.235` (matches
  `compose.pack-boot.yml` / `compose.still-life.yml`).
- **Datapack:** `datapacks/newhaven-fishing-v1/` bind-mounted into the fresh
  world at `/data/world/datapacks/newhaven-fishing-v1`.

## Boot outcome

- `docker compose -f server/compose.aquaculture-smoke.yml up -d` → reached
  **`Done (2.619s)!`**, container health `healthy`.
- **Zero `ModLoadingException`**; no loot-table parse errors; no stray
  ERROR/Exception lines beyond the benign JNA `--enable-native-access` warning.
- Log confirms auto-load:
  `Found new data pack file/newhaven-fishing-v1, loading it automatically`.
- `reload` after boot completed clean (`Reloading!`, no errors) — the override
  tables re-parse on a live datapack reload too.

## Datapack list (RCON `datapack list`, port 26210)

```
There are 3 data pack(s) enabled: [vanilla (built-in)], [mod_data], [file/newhaven-fishing-v1 (world)]
There are no more data packs available
```

The New Haven pack is **enabled** (world scope), not merely present.

## What was overridden and why

Datapack loot tables **fully replace** the mod's file, so each override ships
the complete table with the targeted change.

1. **`data/aquaculture/loot_table/gameplay/fishing/fish.json`** — the shipped
   Aquaculture table, with two §4.7 fish-outlier rows restricted:
   - `aquaculture:red_grouper` — "warm ocean only" (§4.7): predicate gains
     `"exclude": ["c:is_cold"]`, so it no longer surfaces in cold/frozen oceans.
   - `aquaculture:jellyfish` — "saltwater, warm-leaning; no jelly in a frozen
     ocean" (§4.7): same `exclude ["c:is_cold"]`.
   These are the two clearest §4.7 rows whose species **actually ship in
   Aquaculture**. The brief's suggested targets (`clownfish`, `lionfish`) are
   Upgrade Aquatic fish and are **not** in Aquaculture's table, so they cannot
   be overridden in an Aquaculture-only smoke.
2. **`data/aquaculture/loot_table/gameplay/fishing/neptunium.json`** — the
   Neptune bounty pool emptied to a single `minecraft:empty` entry (§5.1
   "Neptune resolution: Neptunium armor swapped out via loot datapack"). A
   Neptunium rod now rolls nothing from its special bounty table.

### Critical path correction

The mod ships these tables under **`loot_table/`** (singular) — MC 1.21's
registry rename from `loot_tables/`. The lane brief said `loot_tables/`
(plural); a plural-path datapack would have loaded clean and **silently failed
to override**. Verified against the jar's real layout before authoring; the
`Found new data pack … loading it automatically` + clean `reload` confirm the
singular path is what the mod reads.

## Captain escalation — real-client fishing verification

The datapack surface is boot-verified, but the actual catch behavior needs a
real Minecraft client (a dedicated server cannot fish for itself). Test card:

**Setup**
1. Launch a 1.21.1 client with Aquaculture 2.7.21 only (or connect to a server
   booted from `server/compose.aquaculture-smoke.yml`).
2. Confirm `/datapack list` shows `file/newhaven-fishing-v1` enabled.

**Test A — override wins (warm ocean)**
3. Teleport to a **warm ocean** (`c:is_ocean`, not cold — e.g. warm/lukewarm
   ocean). Fish 20–30 open-water catches.
4. Expect: `red_grouper` and `jellyfish` **still appear** (warm ocean is their
   home); ordinary Aquaculture/vanilla catches (cod, tuna, junk) also appear.

**Test B — override wins (cold water)**
5. Teleport to a **cold/frozen ocean or a cold taiga river** (`c:is_cold`).
   Fish 20–30 open-water catches.
6. Expect: **no `red_grouper`, no `jellyfish`** (the override excludes
   `c:is_cold`); cold-water fish (atlantic cod, halibut, salmon) and junk still
   roll. This is the override winning.

**Test C — Neptunium absent**
7. With a Neptunium rod, fish in any water for ~20 casts (or `/give` a
   Neptunium rod). Expect: **no Neptune's Bounty crate / Neptunium bonus** from
   the emptied `neptunium.json` — only ordinary fish/junk/treasure.

**Pass criteria:** override wins in both biomes, ordinary
vanilla/Aquaculture fishing still works, Neptunium bounty is gone, and no
client-only mod was required. On pass, escalate the full §4 matrix to the
KubeJS/custom-mod path (SEA_SPEC §11.1 last paragraph) — this datapack proves
only the override surface, not the full `WaterClass × ClimateBand` grid.

## Reproduce

```
cd server
docker compose -f compose.aquaculture-smoke.yml up -d
docker logs -f new-haven-aquaculture-smoke          # wait for "Done ("
docker exec new-haven-aquaculture-smoke \
  rcon-cli --port 25575 --password newhaven "datapack list"
docker compose -f compose.aquaculture-smoke.yml down
```

The `server/aquaculture-smoke/` world + mods dir is gitignored throwaway; the
compose, datapack JSON, and this note are the tracked artifacts.
