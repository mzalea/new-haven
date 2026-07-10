# Needs captain — decisions only a human should make

Escalations per the unattended-lane standing rules. Newest first.

## 2026-07-10 — fidelity divergences under the harvest-coupling ruling

The 2026-07-10 ruling (`notes/hearthfolk-rulings-2026-07-10.md` §1) is
implemented: awake production = real harvests banked by the deposit beat,
asleep = closed-form expected value from planted fields. Two places where the
fidelities can diverge enough to matter, both AFK-near-village vs. absent:

1. **Awake deposits bypass the stock cap.** Abstract days halt production at
   the tier's `stockCap` ("full stock halts production", spec §3.5). Awake,
   `FarmWork.deposit` → `Village.depositToStores` is uncapped, so an
   AFK-near-village player lets the stores grow past the cap indefinitely
   (bounded per day only by real crop regrowth). Cheap fix if wanted: clamp
   the deposit to remaining cap room and leave the surplus in the villager's
   inventory — the theater performance of "production halted" (full pack,
   idle farmer). Not done in this lane: the brief limits changes to the input
   gate and the deposit source, and the clamp is balance-adjacent.

2. **Awake yield rate ≠ formula rate.** The formula caps one farmer at
   `perWorkerYieldCap` (32/day) regardless of field size; awake yield is
   whatever vanilla `HarvestFarmland` actually harvests, which depends on
   crop growth speed, work-activity hours, and pathing. On big fields the
   awake rate is probably *below* 32/day (one crop per work stop), meaning a
   player parked near their village earns the village less than being absent
   would — an anti-AFK incentive, but a strange one ("leave town so the
   farmer works better"). With player help (bone meal) it can also exceed the
   cap. The ruling accepts exact-vs-expected in principle; the open question
   is whether the magnitude needs the awake rate tuned (e.g. faster tend
   cycle) or the formula tuned down. Suggest measuring in the 48h-launch
   playtest before touching §8.2 numbers.

Neither blocks launch: both are bounded by real crop growth, conserve items,
and cannot print emeralds.
