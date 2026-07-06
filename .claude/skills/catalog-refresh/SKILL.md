---
name: catalog-refresh
description: Refresh and verify the food-economy data catalogs (table/ cooking lane + sea/ fishing lane) that feed RECIPE_BOOK.md planning — item/ingredient/recipe scrapes, seasonal and rare-item views, food-value caveats. Use before a recipe-planning or balance session, after the pack's mod set changes, or when asked whether the catalogs are current.
---

# Catalog Refresh

The pack's food planning runs on two generated catalogs — `table/catalog/` (Lane 03
Cooking & Seasons) and `sea/catalog/` (Lane 02 Fishing & Oceans). They answer "what
exists"; `RECIPE_BOOK.md` answers "what role should it play." This skill keeps the
generated layer current and reports what changed, so planning never runs on a rotted
table.

## Procedure

1. **Check freshness of both lanes** (read-only, safe to always run):

   ```sh
   table/scripts/sync_mods.sh --check
   sea/scripts/sync_mods.sh --check
   ```

   Each prints `FRESH` or `STALE` plus the exact jars added/removed/updated since the
   last build (from `catalog/.manifest`).

2. **If a lane is STALE, rebuild it** by running the same script without `--check`.
   It re-mirrors the lane's jars from `server/data/mods/` (read-only source — never
   modify that path) using the lane's `modset.txt` allowlist, then re-runs the whole
   scrape/classify chain.

   - If the staleness is because a mod was intentionally added to or dropped from the
     lane, update the lane's `modset.txt` (name substrings, version-agnostic) first.
   - If a jar disappeared from `server/data/mods/` unexpectedly, surface that instead
     of silently rebuilding without it.

3. **Re-sync the cross-lane copy.** `table/catalog/from-sea/` is a plain copy of
   `sea/catalog/` (no script owns it). After rebuilding sea's catalog:

   ```sh
   cp sea/catalog/* table/catalog/from-sea/
   ```

   If only checking, `diff -rq sea/catalog table/catalog/from-sea` and report drift.

4. **Report the delta.** Catalog files are git-tracked, so after a rebuild summarize
   `git diff --stat` on `table/catalog/` and `sea/catalog/`, and call out things that
   matter for planning: new edibles (INGREDIENTS.md categories), new catch-pool
   entries (CATCHES.md), new recipes, and any RECIPE_BOOK.md rows whose inputs or
   scarcity gates reference items that no longer exist.

## Where the planning data lives

| Question | Source |
|----------|--------|
| What edibles exist, by category (crops, seafood, dishes, drinks…) | `table/catalog/INGREDIENTS.md` / `ingredients.csv` (`category`, `food_tags`) |
| What recipes exist, inputs → outputs | `table/catalog/recipes.md` / `recipes.csv`; sea equivalents in `sea/catalog/` |
| What fishing yields, catch pools, loot kind | `sea/catalog/CATCHES.md` / `catches.csv` |
| Seasonal items | `table/catalog/sereneseasons.md`, `vinery.md`, `meadow.md`, `beachparty.md`; season-gating policy lives in TABLE_SPEC and RECIPE_BOOK "Scarcity gate" rows |
| Rare items / rare-ingredient gates | RECIPE_BOOK.md is the contract (Lane 02 supply ↔ Lane 03 demand); raw candidates come from `catches.csv` loot kinds and SEA_SPEC §4–5 |
| Role, tier, value band, effect role of a food | RECIPE_BOOK.md row shape — hand-authored, never generated |

## Hunger / saturation / effect values — known gap

Food nutrition and effects live in item **components** (Java code), not in jar data.
The classifier is a heuristic built on tags + name patterns, so the catalogs say
*what is edible*, not *how filling*. Real hunger/saturation/effect numbers require an
in-game dump (JEI or `/data get`) from a running prototype — the "food-truth pass" in
`table/README.md`. Until that exists, treat RECIPE_BOOK.md food-value bands as design
targets, not measurements, and never present catalog edibility as verified in-game
truth.

## Rules

- `server/data/mods/` is pipeline-owned: copy out, never write to it.
- Jars in `table/mods/` and `sea/mods/` are gitignored mirrors; catalogs are tracked.
- Generated catalog files are only ever changed by re-running the scripts — no hand
  edits (fix the classifier instead).
- RECIPE_BOOK.md is hand-authored; this skill reads it for cross-checks but only the
  human (or an explicitly asked agent) edits its rows.
