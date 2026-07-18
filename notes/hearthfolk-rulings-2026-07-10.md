# Hearthfolk — captain rulings 2026-07-10

Captain decisions from the 2026-07-10 planning session. These override the
conflicting spec wording cited below; propagation into docs/specs/HEARTHFOLK_SPEC.md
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

## 3. No vanilla hacks — first-class mod implementations

Captain ruling 2026-07-10 (slate review): no repurposed-vanilla workarounds
where a straightforward mod implementation exists. "A nice clean mod that
simply does everything we need — straightforward, pragmatic, just immersive
enough." Ruling #2 removed the constraint those hacks were serving; they are
now just debt. Concretely:

- **Sitting: cut from the MVP entirely** (captain, same session). No seat
  entity of any kind ships at launch — every beat is a standing beat (the
  Fisher stands at the water's edge casting; the librarian stands at the
  lectern reading). This deletes the ArmorStand hack, the entity
  registration, and the leak-proofing test surface in one stroke. If sitting
  ever returns post-launch, it is a first-class `SeatEntity` registered by
  the mod (the pattern Create's seats use) — never a repurposed ArmorStand.
- **Bobber:** the FishingHook owner-type mixin spike (spec §4.2.2, §8) is
  retired. If/when the Fisher gets a real line-in-the-water, it is our own
  `VillagerBobberEntity` + client renderer reusing the vanilla bobber
  model — no mixin, render guaranteed, NEEDS-EYES risk gone. v1 Fisher still
  ships the particle/sound path first; the entity bobber is the follow-up,
  no longer a spike.
- General rule for future beats: prefer (in order) plain behaviors/schedules
  → data rows → our own registered entities/blocks/renderers. Mixins into
  vanilla internals only when there is no first-class alternative, and never
  to dodge writing a small client component we're allowed to have.
