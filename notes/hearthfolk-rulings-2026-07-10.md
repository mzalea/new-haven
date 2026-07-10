# Hearthfolk — captain rulings 2026-07-10

Captain decisions from the 2026-07-10 planning session. These override the
conflicting spec wording cited below; propagation into VILLAGE_MOD_IDEA.md
and notes/hearthfolk-roles.md is a pending docs pass (grep the old wording,
clear every hit).

## 1. Yield is real farming, gated on planted crops

Overrides the §3.5 "hydrated farmland" capacity definition and the
formula-only deposit beat.

- **Awake (players within the fidelity gate):** the Farmer's tend beat really
  harvests and replants (currently via the reused vanilla `HarvestFarmland`
  routine inside our `FarmWork` behavior — an implementation detail we own
  and may replace). The deposit beat banks **what was actually harvested**,
  not the FarmPlan's computed number. No crops planted → nothing harvested →
  nothing banked.
- **Asleep (abstract fidelity):** closed-form yield stands, but surveyed
  capacity counts **farmland with a crop planted on it**, not bare hydrated
  farmland. Empty fields contribute zero offline yield. (The env-survey lane
  landing tonight builds the survey to the old bare-farmland definition;
  changing the qualifying predicate is a small follow-up, the machinery is
  unchanged.)
- **Replanting is a Farmer-role responsibility.** There is no independent
  vanilla farmer to assume; spring replant from held seed stock is part of
  the role. Watch item: after a frost-kill winter, a village with no seeds
  in villager inventories and no player help stays at zero until replanted —
  acceptable (spring planting matters), verify in playtest.
- Same principle applies to future gathering roles (Forester/lumberjack:
  real trees felled while watched, formula while asleep).
- Open, not ruled: hibernating villages in *loaded* chunks (near bases/spawn)
  use the formula same as unloaded. Fine for launch.

## 2. Client posture: predominantly server-side, not server-side-only

Overrides "fully server-side" / Law 6 "hard constraint" framing (spec §1,
roles brief preamble).

- The simulation core (ledger, schedules, hibernation, reconcile) is
  server-side by nature. The vanilla-client-safe theater primitives remain
  the **default** because they are cheap — not because client content is
  forbidden.
- The pack ships to every client, so client-side additions (custom poses,
  models, UI, sounds) are legitimate options when a beat earns them. Spend
  deliberately; do not require a client mod for economic correctness.
