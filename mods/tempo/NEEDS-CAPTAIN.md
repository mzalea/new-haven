# Tempo — needs captain

Open calls surfaced by the tempo lane. None block *landing the mod* (the code is
vanilla-neutral at its defaults: every multiplier is `1.0`, gestation `0`, so an
un-tuned pack behaves exactly like vanilla). These gate the launch **tuning
pass** that fills in `tempo-common.toml`.

## 1. The actual pacing numbers (2026-07-12)

The mod ships all knobs at vanilla defaults. What the launch pack should set is a
captain feel call, informed by the day/night decision (day stays 25 min, night
`10→5`). Candidate starting points to react to, not decisions:

- `crops.default_multiplier` — a slow-down (e.g. `0.5`) stretches the farm arc so
  a season means something. Composes with the Serene Seasons winter pause.
- `animals.baby_growth.default_multiplier` — a slow-down lengthens childhood so
  a herd is a project, not an afternoon.
- `animals.breed_cooldown.default_multiplier` — `<1` lengthens the wait between
  breeds (the vanilla cooldown is 6000 ticks / 5 min).
- `animals.gestation.default_ticks` — the headline new lever. `0` keeps vanilla
  instant; a real delay (e.g. `1200` = 1 min) makes breeding a commitment. Decide
  whether this is on at launch at all.

## 2. Serene Seasons composition is contract-level, not live-verified

The crop handler is proven to preserve a `DO_NOT_GROW` vote at multiplier `1.0`
(GameTest), but Serene Seasons is not installed in the tempo-test env. Before
launch, confirm on the full-pack server that a winter-paused crop is still not
advanced when a `crops` multiplier is set — the design guarantees it (we never
override a non-DEFAULT vote at `≤1`; only an explicit `>1` can force), but it
should be eyeballed once against the real SS build.

## 3. Good Dog wolf pups + Shepherd breeding

Tempo scales vanilla timers underneath these systems and applies once per vanilla
breed (no double-count — GameTest asserts the post-breed cooldown is set exactly
once). Two things to decide when tuning:

- If `animals.gestation` or `animals.baby_growth` is set pack-wide, it also
  applies to **wolves** — so a Good Dog pup would gestate / grow on the tempo
  clock. If that fights Good Dog's own pup lifecycle, exclude wolves with an
  override, e.g. `animals.gestation.overrides = ["minecraft:wolf=0"]` and
  `animals.baby_growth.overrides = ["minecraft:wolf=1.0"]`. Left to the tuning
  pass; no conflict exists at the vanilla defaults.
- Shepherd cap-gated breeding triggers a normal vanilla breed, so gestation would
  delay the lamb it expects to see immediately. Confirm the Shepherd's flock
  survey tolerates a delayed birth (it re-surveys on its beat, so a late lamb is
  counted next pass) or exclude sheep from gestation if it reads wrong.
