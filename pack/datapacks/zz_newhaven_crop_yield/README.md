# zz_newhaven_crop_yield

Reduced harvest drops for vanilla + Farmer's Delight crops. Farming stays
sustainable (you never lose your ability to replant) but no longer scales
geometrically — a mature harvest returns roughly one crop, not a pile.

Loot-table overrides only. Applies on `/reload` or restart; **no world regen**.
Load LATE (after vanilla + Farmer's Delight, after other loot packs) so these
win — it is listed near the end of the `DATAPACKS` block in the compose files.

## Dials

Each override is byte-faithful to the mod's own table except:

| Crop | Table | Change vs vanilla/FD |
|------|-------|----------------------|
| wheat | `minecraft/blocks/wheat` | mature crop 90% wheat / 10% seed; bonus-seed roll `extra 3 -> 1` |
| beetroot | `minecraft/blocks/beetroots` | mature crop 90% beetroot / 10% seed; bonus-seed roll `extra 3 -> 1` |
| carrot | `minecraft/blocks/carrots` | bonus roll `extra 3 -> 1` (guaranteed 1 carrot kept) |
| potato | `minecraft/blocks/potatoes` | bonus roll `extra 3 -> 1` (guaranteed 1 potato + 2% poisonous kept) |
| cabbage | `farmersdelight/blocks/cabbages` | mature crop 90% cabbage / 10% seed; bonus-seed roll `extra 3 -> 1` |
| onion | `farmersdelight/blocks/onions` | bonus roll `extra 3 -> 1` (guaranteed 1 onion kept) |
| tomato | `farmersdelight/blocks/tomatoes` | product `1-2 -> 1` (seeds + 5% rotten kept) |
| grape bush (x8) | `vinery/blocks/*_grape_bush*` | propagation seeds `2-3 -> 1-2` at maturity, `1-2 -> 1` at age 2 |

Fortune still helps (smaller binomial `extra=1`, kept `uniform_bonus`). Seeds for
replanting always survive; breaking an immature plant still returns its seed.

The 8 Vinery grape bushes (red/white x plains/taiga/savanna/jungle) drop only
*propagation seeds* when broken — grapes themselves come from right-click harvest
and are untouched. Cutting the seed drop stops a vineyard doubling every break
while still allowing slow expansion.

## Full plantable accounting

Every plantable in the pack was audited; each is either reduced above or is
**deliberately left at vanilla** for the reason below, so nothing is unaccounted:

- **rice / rice_panicles** (Farmer's Delight) — flat single drop, no multiplier.
- **cocoa, sweet_berry_bush, pitcher_crop, budding_tomatoes, melon, ecologics
  coconut** — regrow-in-place fruit / wild forage. These do not compound the
  *plant count* (one plant keeps producing), and trimming wild forage reads as
  punitive rather than cozy. Left at vanilla by design.
- **sugar cane, bamboo, cactus, kelp, cave vines, chorus, nether wart, stems** —
  linear (vertical/aquatic) or single-fruit; no per-harvest seed multiplier.

Only crops that **compound via replant seeds** (tilled crops + grape bushes) are
reduced — that is the whole sustainability lever. Bonemeal on crops is separately
capped by `newhaven-core`'s `CropBonemealMixin` (all `CropBlock` crops); non-
`CropBlock` bonemealables (bushes, stems, cane) keep vanilla bonemeal, as they do
not gate the core farming loop.

## Tuning for a feel-pass

- **Too stingy?** Raise the mature-crop `random_chance` from `0.9` toward `1.0`
  (wheat/beetroot/cabbage), or the bonus-roll `extra` from `1` back toward `3`.
- **Still too generous?** Lower the bonus-roll `probability` (`0.5714286`), or
  drop the mature `random_chance` below `0.9`.
- All changes are loot JSON: edit, restage the datapack, `/reload` in-game.
