# Xaero Radar Policy

New Haven uses **two** Xaero mechanisms together, because either one alone leaks:

1. **Fair-play (`fairxaero`), armed silently on every join** by the
   `xaeros_map_server_utils` datapack (`data/xaero/function/autorun/onjoin`). This
   turns OFF the client's own entity detection, so the minimap can only show entities
   the server broadcasts — never client-side "normal" mobs/players. This is the part
   that actually stops the entity leak; the profile config below is only a *filter*
   and does not disable client detection on its own.
2. **Server-side profile enforcement** — `default_radar_categories_server.json`,
   bind-mounted by both prod and beta compose files to Xaero's primary and fallback
   default paths — decides WHICH entities the server broadcasts (currently: dropped
   items only).

Net policy: dropped items only, from the server. Player, mob, and generic entity
radar stay off. Armed by the datapack, so it needs no RCON and survives restarts —
an earlier profile-only setup (RCON `autorun/set/disabled`) kept regressing because
client-side detection was never disabled.

## Useful Rule IDs

Confirmed from Xaero's Minimap `26.4.2` bytecode:

- Hard include rules: `nothing`, `items`, `tamed`
- Include/exclude list rule prefixes: `entity`, `item`, `player`, `custom-name`
- Server default file: `/config/xaero/minimap/default_radar_categories_server.json`
- Fallback default file: `/config/defaultconfigs/xaero/minimap/default_radar_categories_server.json`

## Add Tamed Pets

Add this as another object in the root `subCategories` array:

```json
{
  "name": "gui.xaero_entity_category_friendly_tamed",
  "hardInclude": "tamed",
  "includeList": [],
  "excludeList": [],
  "excludeMode": "ONLY",
  "settingOverrides": {
    "displayed": true
  },
  "subCategories": [],
  "protection": true,
  "includeListInSuperCategory": true
}
```

Xaero's `tamed` rule appears to be relative to the viewing player for vanilla
tameable/trusted ownership checks, so it is the first thing to try for "my pets".

## Add One Entity Type

Use an include-list category with the `entity:` prefix:

```json
{
  "name": "newhaven.entity_category_wolves",
  "hardInclude": "nothing",
  "includeList": [
    "entity:minecraft:wolf"
  ],
  "excludeList": [],
  "excludeMode": "ONLY",
  "settingOverrides": {
    "displayed": true
  },
  "subCategories": [],
  "protection": true,
  "includeListInSuperCategory": true
}
```

For modded entities, use their registry ID, for example `entity:naturalist:hedgehog` if
that is the actual entity type ID.

## Add One Dropped Item Type

Use an include-list category with the `item:` prefix. This applies to dropped
item entities carrying that item:

```json
{
  "name": "newhaven.entity_category_diamonds",
  "hardInclude": "nothing",
  "includeList": [
    "item:minecraft:diamond"
  ],
  "excludeList": [],
  "excludeMode": "ONLY",
  "settingOverrides": {
    "displayed": true
  },
  "subCategories": [],
  "protection": true,
  "includeListInSuperCategory": true
}
```

## Custom Dots

Xaero radar can only display entities it can categorize client-side.

- Existing entity: add `entity:namespace:id`.
- Dropped item: add `item:namespace:id`.
- Named entity: try `custom-name:<name>`.
- Non-entity world object: needs a marker entity or custom mod integration;
  config alone cannot make a block/position appear as an entity radar dot.

## Validation

Useful lightweight checks after editing:

```bash
node -e "JSON.parse(require('node:fs').readFileSync('server/config-overrides/defaultconfigs/xaero/minimap/default_radar_categories_server.json','utf8'))"
python3 scripts/ci/validate-datapacks.py
docker compose -f server/beta/compose.yml config --quiet
```

Runtime proof still requires a beta/server canary with a Xaero client joining and
confirming that item dots show while players/mobs do not.
