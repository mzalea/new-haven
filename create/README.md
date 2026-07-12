# create/ — Lane 04 Create Infrastructure workspace

Working folder for the Create lane (workstreams.md §04). No root spec yet — the
lane's operating context is §04 itself. This folder holds the *materials*: the
lane's mod jars and the catalogs scraped from them.

Design guardrail: **Create is cozy settlement infrastructure, not a tech-grind
destination.** Catalog passes should serve that framing (what supports harbors,
kitchens, rail, decor), not maximize automation depth.

## Layout

```
create/
  mods/        the lane's mod jars (copies from server/data/mods; gitignored)
  catalog/     scraped item + recipe catalogs (tracked)
  scripts/     tooling that produces the resources
```

## mods/

Copies of the Create stack, pulled read-only from the canonical pack at
`server/data/mods/` (a sensitive, pipeline-owned path — we copy out, never edit
it). That path is gitignored runtime data, so it only exists in the **main
working tree**; `sync_mods.sh` falls back to `~/projects/new-haven/server/data/mods`
when run from a lane worktree. Jars are gitignored. Current set:

| Mod | Role |
|-----|------|
| Create 6.0.10 | **base engine** (workstreams §04 said 6.0.2; pack has moved on) |
| Slice & Dice | Farmer's Delight automation |
| Steam 'n' Rails (railways) | trains and track |
| Copycats+ | hidden-machinery vibe win |
| Create Deco | harbor / industrial decor |
| Interiors | matching furniture |
| Central Kitchen | cooking automation (recipe bridge — adds no items of its own) |
| Railways Navigator | train schedules (**beta** build) |
| Create: Connected | contraption QoL |
| Create Power Loader | chunk loading — policy still open (§04) |
| Create: Dragons Plus | **required dependency of Central Kitchen** (≥1.11.1), not in §04 scope on its own |

**Not in the pack:** Bells & Whistles (§04 lists it as Planned; no jar exists —
keep/cut call pending, see workstreams §04).

To refresh the set:

```sh
create/scripts/sync_mods.sh           # mirror jars + rebuild catalog + manifest
create/scripts/sync_mods.sh --check   # FRESH/STALE freshness report, no changes
```

## catalog/

Basic scrape of every item/block and recipe per mod — raw inventory for the §04
addon-stability pass and the config.md options work.

- `INDEX.md` — one row per mod, item/block counts, source jar.
- `<modid>.md` — per-mod table: kind, id, display name.
- `items.csv` — master list (`modid, kind, id, name, jar`).
- `recipes.csv` / `recipes.md` — flat inputs → output per recipe.
- `.manifest` — jar set + sizes the catalog was built from (drives `--check`).

Stdlib only, no deps. The scrapers read whatever jars are in `mods/`.

## Known gap — kinetic values are not in jar data

Create component values (stress impact, stress capacity, speed requirements,
generator output) live in **Java code**, not data files, so no jar scrape can
produce them. Any "small mills should suffice" stress analysis from this catalog
is heuristic until an in-game dump (e.g. via a KubeJS/console dump on the test
server). The catalog answers *what exists* and *what crafts into what*, not
*what it costs to spin*.

## Findings from the first scrape

- **Railways (Steam 'n' Rails) is huge**: 409 items / 617 blocks — mostly track
  types, buffers, bogeys, and palette blocks. The §04 stability question matters
  more than the content volume.
- **Create Deco is 389 blocks** of pure decor palette — zero gameplay risk,
  biggest cozy payoff per config effort.
- **Railways Navigator is tiny** (1 item / 9 blocks) and a **beta** jar
  (`beta-0.9.1-C6`) — the stability watch item in the addon set.
- **Central Kitchen adds no registry content**, only recipes/ponders bridging
  Create ↔ Farmer's Delight (plus Dragons Plus content it depends on).
