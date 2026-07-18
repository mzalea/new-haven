# Good Dog — testing

Two layers, fast to slow. Run the fast one constantly; run the slow one before
committing a phase.

## 1. Unit tests — pure logic, no Minecraft

`src/test/java`, JUnit 5, runs on a plain JVM in well under a second on a warm
daemon. Covers the game-independent math that would otherwise only be
observable in-game.

```
cd gooddog
./dev.sh test          # or: ./gradlew test
```

- `LevelCurveTest` — the XP→level curve and roll-over: thresholds, carried-over
  XP, multi-level grants, the level cap, and negative input; plus the §5 points
  curve (a full life grants exactly the careers slate's 9-point spend, roughly
  two of every three levels, first point at level 2). `LevelCurve` is
  deliberately Minecraft-free so this stays fast; `DogXp` and `GoodDogConfig`
  delegate to it, so the tested path is the one players hit.

Keep this layer dependency-free. Anything that needs a live `Wolf`, the data
attachment, or loaded config belongs in the smoke test below, not here.

## 2. In-game smoke test — RCON against the test server

`scripts/gooddog-smoke.sh` drives the `/gooddog` debug commands against the
throwaway server (`archive/compose.gooddog-test.yml`, port 25800) and asserts on the
replies. This is the only layer that exercises brigadier dispatch, the
attachment on a real entity, config-loaded XP values, and skill-unlock
validation.

```
cd gooddog && ./dev.sh deploy      # build jar + (re)start the test server
cd .. && ./scripts/gooddog-smoke.sh
```

It spawns its own uniquely-tagged tamed wolf (plus an untamed one for the
"not a tamed wolf" path), checks level-up math, XP carry-over, points-curve
grants, the basic unlock-rule matrix on the careers slate (success / duplicate
/ unknown / missing-prereq / no-points / ordered W1→W2 chain / career
declaration), and reset, then kills its wolves on exit. Exit 0 means every
assertion passed.

### Careers slate — `scripts/gooddog-careers.sh`

Phase 4 step 1 (DOG_MOD_SPEC §5, locked 2026-07-07). Proves the careers
plumbing end to end: a max-level life grants exactly the 9-point full-life
spend, cross-line 1pt commands coexist on one dog, the first 2pt job buy
declares the career, other lines' jobs/stories are refused (`Career locked`),
a finished dog ends at 0 unspent, and the retraining ceremony splits refunds
correctly — career (2+4) points come back, commands persist — via both
`/gooddog retrain <dog> now` (debug force) and the real biscuit path
(`/gooddog retrain <dog>` + `time add 24000` for the night at home).

```
cd gooddog && ./dev.sh deploy
cd .. && ./scripts/gooddog-careers.sh
```

### Bark + posture framework — `scripts/gooddog-signals.sh`

Phase 4 step 2 (DOG_MOD_SPEC §5's one legibility language: postures = threats,
barks = status, never a third channel). Drives `/gooddog signal <dog> [name]`
to fire every `DogSignal` on demand and asserts the emitter echoes the right
enum + channel (+ pose key for postures), the last-signal query tracks the
most recent emit, unknown names are refused, and the server log carries the
enum-per-stimulus trace the G/C line behaviors build on.

```
cd gooddog && ./dev.sh deploy
cd .. && ./scripts/gooddog-signals.sh
```

### G line (Patrol) — `scripts/gooddog-patrol.sh`

Phase 4 step 3 (DOG_MOD_SPEC §5 G tables). Builds a stone yard across the
forceloaded area, sets night (zombies mustn't burn; the watch needs dark),
and proves: G1 Alert's three threat postures (creeper → crouch-growl, ranged
→ stiff-ears, group → forward stance), the single harassing lunge on a
closing warned threat (chip lands once, cooldown holds, heel logged) and its
passive (sitting) warn-only suppression; G2 Intercept's bodyblock via the
`/gooddog intercept` debug verb (zero damage, cooldown, untrained/sitting
refusals); G3 ★Take Hold's commanded pin (`/gooddog hold|release`): anchored
target, zero damage, one-hold-at-a-time, boss and non-hostile refusals, pin
breaks after two hits on the dog; and the stationed-at-home night watch
(patrol-career home dog calls an intruder in the posture language at night).
Dogs are NoAI — the patrol systems are tick-driven, not AI goals, so warnings
work while sitting and positions stay deterministic; the pinned zombie keeps
AI so the pin has something to freeze.

```
cd gooddog && ./dev.sh deploy
cd .. && ./scripts/gooddog-patrol.sh
```

### Shared Lead behavior — `scripts/gooddog-lead.sh`

Phase 4 step 4 (DOG_MOD_SPEC §5 "Shared behavior: Lead"). The guide dog keeps
its AI (it must pathfind); the follower is an armor stand the test teleports
to simulate following and lagging. Proves: the trot-ahead starts on
`/gooddog lead <dog> <follower> <x y z>`, the dog waits when the follower
lags past `leadLagDistance`, resumes inside `leadResumeDistance`, and the
guide completes when the *follower* reaches the waypoint; plus stop-on-command
and the log trace. Long guides walk in ~12-block legs (a wolf's pathfinder
only reaches its follow range). Rides on `WorkingDogGoal`/`DogWork` goal
arbitration — vanilla's sit-when-ordered goal auto-runs for owner-offline
tamed mobs and would otherwise stop mod-driven navigation every tick.

```
cd gooddog && ./dev.sh deploy
cd .. && ./scripts/gooddog-lead.sh
```

### Pack roster — `scripts/gooddog-pack.sh`

Phase 3 System 1 (DOG_MOD_SPEC §6). Summons four dogs under one owner UUID so
the default party cap of 3 can be hit, then drives `/gooddog bond|unbond|call|
home|earn` over RCON: the bond act (tame ≠ bond), cap enforcement, the
send-one-home swap keeping training intact, and the party-only XP gate (a home
or unbonded dog earns nothing). Same throwaway server as the smoke test.

```
cd gooddog && ./dev.sh deploy
cd .. && ./scripts/gooddog-pack.sh
```

### Composure bands — `scripts/gooddog-composure.sh`

Phase 3 System 5 (DOG_MOD_SPEC §4). Uses `/gooddog setlevel` + `/gooddog
composure` to assert the cumulative band goal-set (Manners→Heel→Sense→Poise→
Bonded) attaches and detaches at the level boundaries 1/4/7/10/13, and that only
bonded dogs earn composure. Bands are inert markers (`canUse=false`) at priority
20, so they can't fight vanilla follow/sit. The pure level→band map is
unit-tested in `ComposureBandTest`; `gooddog-persistence.sh` proves the band
re-attaches across a real restart (same `SkillGoalManager.sync()` path).

```
cd gooddog && ./dev.sh deploy
cd .. && ./scripts/gooddog-composure.sh
```

### Death → keepsake → revival — `scripts/gooddog-revival.sh`

Phase 3 System 2 (DOG_MOD_SPEC §3.3). Bonds and trains a dog to a partial-level
state with non-zero positive states, `/kill`s it, and asserts the dropped
keepsake collar carries the banked identity (level/points/skills) with its XP bar
and positive states at the shaken baseline; then `/gooddog revive`s the collar
and asserts the dog comes back reset-but-whole and the collar is consumed.

```
cd gooddog && ./dev.sh deploy
cd .. && ./scripts/gooddog-revival.sh
```

### XP blend + care loop — `scripts/gooddog-care.sh`

Phase 3 System 4 (DOG_MOD_SPEC §3.1–3.2). Drives `/gooddog bucket <dog>
<meal|activity|time> <amount>` to assert per-bucket accrual, the daily cap,
the balanced-diet (Liebig) level gate (feed-spam stalls; rounding out the
neglected buckets finally levels), craving rotation on satisfy with the bond
bonus, and the forgiving day-over-day streak. Pure math is unit-tested in
`CareMathTest`.

```
cd gooddog && ./dev.sh deploy
cd .. && ./scripts/gooddog-care.sh
```

### Neglect → regen scaling — `scripts/gooddog-regen.sh`

Phase 3 System 3 (DOG_MOD_SPEC §3.3). Bonds two dogs, sets one well-tended
(full bond) and one run-down (no bond), wounds both to the same health, lets the
server tick ~20s, and asserts the cared-for dog heals while the neglected one
doesn't. The pure heal-rate math is also unit-tested in `DogRegenTest`.

```
cd gooddog && ./dev.sh deploy
cd .. && ./scripts/gooddog-regen.sh
```

## 3. Persistence test — survives a real restart

`scripts/gooddog-persistence.sh` covers the DOG_MOD_SPEC.md §8 "attachment
persists across a full restart" item: it trains a dog, `save-all flush`es,
`docker restart`s the whole server, and confirms level/XP/points/skills — and
the declared career — came back, plus that the composure band goal-set was
re-attached on entity load. It restarts the server (~30-60s), so it's separate
from the fast loop; run it before committing a phase.

```
cd gooddog && ./dev.sh deploy      # ensure the server is up on the new jar
cd .. && ./scripts/gooddog-persistence.sh
```

## The inner loop

`gooddog/dev.sh` wraps the common steps:

| command            | does                                            |
|--------------------|-------------------------------------------------|
| `./dev.sh test`    | fast unit tests (warm daemon)                   |
| `./dev.sh build`   | compile + test + assemble the mod jar           |
| `./dev.sh deploy`  | build, then restart the test server on new jar  |
| `./dev.sh logs`    | follow the test server log                      |
| `./dev.sh rcon`    | open an rcon console into the test server        |

The Gradle daemon is on (`gradle.properties`) so repeat builds are sub-second
instead of paying a cold JVM start each time.

## Manual client checks

The training screen and item use can't go through RCON — join the test server
(`localhost:25800`, offline mode) with a NeoForge 1.21.1 client and verify:

- Sneak + right-click your own tamed dog with an empty hand opens the training
  screen; plain right-click still sits/stands it (no flicker).
- The screen shows the three career-line columns (Working / Patrol / Trail,
  the declared career starred); only affordable, prereq-met, unowned,
  non-career-locked nodes are clickable. Clicking one spends a point and the
  screen refreshes from the server (owned node gets a ✔, points drop).
- A second player can't open or spend on someone else's dog.
- Crafting cookie + bone + gold ingot yields a Retraining Biscuit; feeding it
  to your career dog requests retraining, which completes after a night at
  home (server validates via the same `Retraining`/`SkillTree.retrain` path
  `/gooddog retrain` exercises).

The server-side logic behind all of these is covered by `gooddog-smoke.sh`
(unlock rules, reset) and the dedicated-server boot (payload registration is
dist-safe); the manual pass only confirms the client rendering and input.

## Not yet automated

From DOG_MOD_SPEC.md §8, still manual (need a graphical client): multi-client
XP/GUI sync and vanilla-behaviour regressions (sit, follow, breeding, collar
dye, wolf armor). Automate these as the phases that introduce them land.
