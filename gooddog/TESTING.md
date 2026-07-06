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
  XP, multi-level grants, the level cap, and negative input. `LevelCurve` is
  deliberately Minecraft-free so this stays fast; `DogXp` and `GoodDogConfig`
  delegate to it, so the tested path is the one players hit.

Keep this layer dependency-free. Anything that needs a live `Wolf`, the data
attachment, or loaded config belongs in the smoke test below, not here.

## 2. In-game smoke test — RCON against the test server

`scripts/gooddog-smoke.sh` drives the `/gooddog` debug commands against the
throwaway server (`compose.gooddog-test.yml`, port 25800) and asserts on the
replies. This is the only layer that exercises brigadier dispatch, the
attachment on a real entity, config-loaded XP values, and skill-unlock
validation.

```
cd gooddog && ./dev.sh deploy      # build jar + (re)start the test server
cd .. && ./scripts/gooddog-smoke.sh
```

It spawns its own uniquely-tagged tamed wolf (plus an untamed one for the
"not a tamed wolf" path), checks level-up math, XP carry-over, point grants,
unlock rules (success / duplicate / unknown skill), and that training data
serializes onto the entity, then kills its wolves on exit. Exit 0 means every
assertion passed. Prereq-chain checks land in Phase 2 when a skill with a
prerequisite exists to test against.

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

## Not yet automated

From DOG_MOD_SPEC.md §8, still manual (need a graphical client or save/reload):
attachment persistence across restart, multi-client XP/GUI sync, second player
locked out of another's dog, and vanilla-behaviour regressions (sit, follow,
breeding, collar dye, wolf armor). Automate these as the phases that introduce
them land.
