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
| rice | — | **left at parity** — single drop, no multiplier to cut |

Fortune still helps (smaller binomial `extra=1`). Seeds for replanting always
survive; breaking an immature plant still returns its seed.

## Tuning for a feel-pass

- **Too stingy?** Raise the mature-crop `random_chance` from `0.9` toward `1.0`
  (wheat/beetroot/cabbage), or the bonus-roll `extra` from `1` back toward `3`.
- **Still too generous?** Lower the bonus-roll `probability` (`0.5714286`), or
  drop the mature `random_chance` below `0.9`.
- All changes are loot JSON: edit, restage the datapack, `/reload` in-game.
