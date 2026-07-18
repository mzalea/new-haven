# New Haven Sleep at Dusk — STATUS

The fifth New Haven custom mod (`com.newhaven.sleepatdusk`, mod id `sleepatdusk`),
MC 1.21.1 / NeoForge 21.1.235, mirroring the `tempo/` / `foodeffects/` harnesses.
It makes passive animals visibly **settle at dusk** to sell the 25-min day /
5-min night rhythm (SURVIVAL_SPEC §5.1) and to tie Naturalist's ambient wildlife
into the time-of-day feel (Lane 07 Building Atmosphere).

Ports: game **26040**, RCON **26050** (`archive/compose.sleepatdusk-test.yml`).
Inner loop: `cd sleepatdusk && ./dev.sh test && ./dev.sh gametest`.

## What ships

Entirely **server-side and event-driven** — one game-bus handler on
`LevelTickEvent.Post`, no mixins, no client code path, no world data. Vanilla-
neutral by default: `enabled` is true but every per-mob flag is `false`, so an
unconfigured pack (or one without Naturalist) behaves exactly like vanilla.

1. **Config** — `sleepatdusk-common.toml` via NeoForge `ModConfigSpec`
   (`SleepConfig`): `enabled` (bool, default true); `window.dusk_tick`
   (default 13000) / `window.dawn_tick` (default 23000); and per-kind booleans
   `mobs.{cow,pig,sheep,chicken,deer,duck}` (all default **false**).
2. **Dusk detection** — each server-level tick samples `level.getDayTime()`.
   `SleepWindow.isSettleTime` (pure, unit-tested) tests the normalized
   time-of-day against `[dusk_tick, dawn_tick)`; the window may wrap past
   midnight (`dawn_tick <= dusk_tick`). Default 13000–23000 is the tick band of
   the 25/5 dusk-to-pre-dawn stretch.
3. **Settle sweep** — inside the window, at most once per 20 ticks (and on the
   first settle tick), the driver iterates the covered passive mobs and settles
   each chunk not yet settled this night. A per-dimension chunk set (cleared at
   dawn and on day rollover — the "chunk+day" set the brief describes) makes it
   once-per-day-per-chunk, so newly-loaded chunks still settle without re-touching
   already-settled ones.
4. **The settle behavior** — `SettleGoal` (priority 4, below vanilla panic at 1)
   claims the MOVE + JUMP AI flags so wander/stroll goals cannot run, stops
   navigation, and pins a transient −75% `movement_speed` modifier. It holds the
   mob within 2 blocks of where night fell (slow amble back if it drifts). At
   dawn the driver removes the goal, whose `stop()` clears the slowdown and hands
   control back to vanilla AI.
5. **Coverage** — vanilla `Cow`/`Pig`/`Sheep`/`Chicken` by `instanceof`;
   Naturalist deer/ducks by **soft-dep class-name check** (`NaturalistSoftDep`,
   guarded by `ClassNotFoundException`), so the mod compiles and loads with no
   Naturalist jar. **Hostiles are never touched** — `Monster` and its subclasses
   resolve to no `MobKind`, so a Zombie can never be settled regardless of config.

## Why `ModConfigSpec`, not a datapack

Same call as Tempo: a pack's atmosphere is set once at build time, so
reload-without-restart buys nothing, and a single tunable `.toml` is the
vanilla-simple way to ship it with no datapack registry or reload plumbing.

## Naturalist soft-dep — class-name uncertainty

The brief names the Naturalist entity classes `naturalist.common.entity.*`;
Starfish Studios' Naturalist actually ships under
`com.starfish_studios.naturalist.common.entity.*`. `NaturalistSoftDep` tries
**both** fully-qualified names per target (deer, duck) and uses whichever
resolves — so the check is correct whichever package the installed jar uses.
This is unverified against a live Naturalist install (no Naturalist jar in the
sleepatdusk-test env); the class names should be eyeballed once on the full pack
(see `NEEDS-CAPTAIN.md`). The vanilla path needs no such check.

## Out of scope (pointers, not work)

- **Day/night length** — DECIDED: 25-min day / 5-min night (Better Days MINUTES
  mode), tuned in the pack-boot config pass, not this mod. This mod's defaults
  (dusk 13000, dawn 23000) already sit inside that night band.
- **Dynamic Trees growth** — unrelated; owned by DT's own config.

## Tests

- `./dev.sh test` — **10 JUnit** (pure dusk-window math + per-kind config
  resolution), green.
- `./dev.sh gametest` — **4 headless GameTests** over the live config path, green
  (`All 4 required tests passed`): dusk sweep settles a cow and skips a zombie;
  settle-then-wake applies and clears the slowdown and restores AI (on a pig, the
  kind the sweep leaves alone under test config, so parallel tests never race);
  hostiles + disabled kinds are never covered; the Naturalist soft-dep is a clean
  no-op when Naturalist is absent.
