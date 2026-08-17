# Good Dog

Turns tamed vanilla wolves into companions that grow up with you. A dog earns XP
by living and working at your side, becomes calmer and better-behaved as it
levels, and learns a handful of show-off-worthy talents you choose from a
training screen.

Minecraft 1.21.1 · NeoForge 21.1.235 · Java 21 · mod id `gooddog` · version 0.1.0 · MIT

## What it does

- **Raise a vanilla wolf.** No custom entity or model — it attaches data and AI to
  `Wolf`, so vanilla taming, breeding, collars, and wolf armor keep working.
- **Training civilizes the dog.** As it levels, its Composure improves
  automatically (less crowding, begging, and wandering) — no points spent.
- **Careers and talents.** Spend earned points across three lines (Working, Patrol,
  Trail) — one career per dog — for behaviors like Fetch, Herd, Take Hold, Scout,
  Courier, and Lead Home, capped by a starred capstone.
- **A household, not an army.** Keep as many dogs as you like; a small party
  (default 3) travels and works with you while the rest stay home.
- **Death and revival.** A downed party dog drops a keepsake collar carrying its
  identity; revive it to bring the dog back reset-but-whole.
- **Server-authoritative.** All state lives on the server; the GUI is a view.
  Multiplayer-safe from day one, built on NeoForge events — no mixins.

## Build

```
cd mods/gooddog && ./gradlew build
```

The mod jar lands in `build/libs/` (e.g. `gooddog-0.1.0.jar`). Requires a Java 21
toolchain (auto-provisioned via the foojay resolver).

## Design

Full design lives in `DOG_MOD_SPEC.md` in the project archive (`~/projects/new-haven-archive/docs/specs/`) and in git history.
