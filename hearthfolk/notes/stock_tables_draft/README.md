# Draft stock tables (NOT loaded)

Schema-shaped starting points for future working roles, transcribed from the
behaviors note §4 draft tables (`notes/hearthfolk-behaviors-2026-07-10.md`).
They live here, **outside** `src/main/resources/data/hearthfolk/stock_tables/`,
so the reload listener never loads them and no installed role serves them. When
a role's lane fires, copy its file into the loaded directory and tune.

**Unverified — do not ship as-is:**

- All `weight`/`batch_size`/`base_price` numbers are §8.2-style placeholders,
  same as the ported `farmer.json`/`fisher.json` — tune on a live village.
- Butcher item ids reference Farmer's Delight; verify each against the pack's
  installed FD version at Butcher-lane time (behaviors note §6 watch item).
- `season_mult` is carried by the schema but not yet applied to the economy;
  it is here so the shape is ready, not because it changes numbers today.

Row shape matches the loaded files: each row maps 1:1 onto `StockTable.Entry`
(`item` / `weight` / `batch_size` / `base_price`).
