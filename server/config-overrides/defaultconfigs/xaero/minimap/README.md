# Xaero Radar Policy

New Haven uses Xaero's Minimap server-side profile enforcement instead of the
older `fairxaero` tellraw mode. The active policy lives in
`default_radar_categories_server.json` and is bind-mounted by both prod and beta
compose files to Xaero's primary and fallback default paths.

Current policy: show dropped items only. Player, mob, and generic entity radar
stay off.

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

For modded entities, use their registry ID, for example `entity:gooddog:dog` if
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
