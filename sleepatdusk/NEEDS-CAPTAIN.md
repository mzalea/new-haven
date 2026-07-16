# Sleep at Dusk — needs captain

Open calls surfaced by the sleepatdusk lane. **None block landing the mod** — it
is vanilla-neutral at its defaults (every per-mob flag `false`, so nothing
settles). These gate turning the behavior *on* for launch.

## 1. Which kinds settle, and the on/off launch call (2026-07-12)

The mod ships every `mobs.*` flag `false`. The "Done when" acceptance (cows +
≥1 Naturalist mob visibly settled at dusk in a plains/meadow biome) needs a
config that turns the relevant kinds on. Suggested launch starting point to react
to, not a decision:

```toml
[mobs]
cow = true
pig = true
sheep = true
chicken = true
deer = true   # Naturalist (ignored if absent)
duck = true   # Naturalist (ignored if absent)
```

Decide whether settle-at-dusk is on at all for launch, and for which kinds. A
smaller set (e.g. cows + deer only) reads as "some animals bed down" rather than
"the whole farm freezes."

## 2. Live verification against the real pack (the acceptance test)

Headless GameTests prove the mechanism (goal applied at dusk, cleared at dawn,
hostiles untouched) but the sleepatdusk-test env has **no Naturalist**, so the
deer/duck path is proven only as a clean no-op. On the full-pack server, confirm:

- At dusk in a plains/meadow biome, configured vanilla cows **and** a Naturalist
  deer or duck visibly stop wandering and hold position.
- Hostiles (zombies, skeletons) are unaffected.
- At dawn the animals resume normal wandering (no stuck/frozen mobs).

## 3. Naturalist entity class names (soft-dep)

`NaturalistSoftDep` resolves deer/ducks by class name, trying both
`com.starfish_studios.naturalist.common.entity.{Deer,Duck}` (the real Starfish
Studios package) and the brief's `naturalist.common.entity.{Deer,Duck}`. If the
installed Naturalist build uses a different class name or splits deer/duck into
variant subclasses, the check silently won't match (mod stays a no-op for those
kinds — never crashes). Verify item 2 catches this; if deer/ducks don't settle
with `deer`/`duck` enabled and Naturalist present, the class names in
`NaturalistSoftDep` need updating to match the shipped jar.

## 4. Settle feel tunables

If the live pass reads wrong, these are the knobs (currently in-code in
`SettleGoal`, promotable to config if a feel pass wants them): the −75% movement
slowdown, the 2-block drift leash, and the priority-4 slot (below vanilla panic,
so a scared animal still flees a hostile at night — intended). The dusk/dawn tick
band is already config (`window.dusk_tick` / `window.dawn_tick`).
