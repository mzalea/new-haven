# Hearthfolk — overnight dev brief (ready to fire)

Standing brief for an autonomous overnight run on the Farmer milestone.
Fire only after `hearthfolk/STATUS.md` shows the stores refactor green
(JUnit + rewritten RCON smoke). Work in a `wt` worktree, never `main`.

## Scope (in order; STATUS.md is the live queue)

1. **Farmer buy-offers** — implement spec §3.4/§4.1.1: buy list in the same
   interact-time offer rebuild, remaining uses capped by treasury daily volume,
   bought crops credit stores as resellable stock.
2. **WORK theater** — behaviors executing `FarmPlan` on the brain:
   walk → `TendCrops` → `DepositToStores`, winter `SeekHeat`; layered via
   activities on `EntityJoinLevelEvent`; all schedule bands through `DayClock`.
3. **§4.1 acceptance automation** — fast-forward wake reconciliation,
   farmer-death ledger cleanup, zombify round-trip.

## Standing rules

- Every behavior lands with a passing RCON smoke assertion **and** a
  compile-clean GameTest. Do NOT run `./dev.sh gametest` on Arcturus (NFRT
  asset stall, TESTING.md) — smoke is the gate.
- Design laws (spec §1) are hard; the §6 cut list is not re-litigable.
- Stand code stays parked behind `FarmersMarket.ENABLED` — v1 ships zero
  client content.
- Small imperative commits, no co-author trailers, no push.

## Out of scope overnight (needs human)

- "Does it look natural" — theater review in a real client, morning pass.
- Ledger number tuning (needs playtest).
- The 7 roles-brief questions (`notes/hearthfolk-roles.md` §8).
