# Night Pressure — Design Brief (Lane 11)

**Problem:** SURVIVAL_SPEC says "nights tense but not oppressive," but no candidate mod actually
tunes hostile spawning. With Epic Fight likely cut, we have zero mechanical lever for night danger.

## Recommendation: vanilla Normal, no spawn changes at launch — measure first

Ship **vanilla Normal difficulty with untouched spawn density**, and get night tension from levers
the pack already carries: No Night Skip (nights actually happen), day length (nights arrive on a
real cadence), Serene Seasons winter (long nights when it matters), terrain/distance (getting
caught out is the threat), and scoped danger in YUNG structures and caves. Vanilla Normal is
already "tense but not oppressive" for a cozy pack whose players are fishing near a lit base —
the failure mode to avoid is adding a tuning mod before we have evidence vanilla is wrong.

**The lever, when we need one, is data-driven scope — not global density.** Order of escalation:

1. **NeoForge `biome_modifier` datapack** (built-in, zero mods): add/remove spawns per biome —
   e.g. thin monsters near spawn-region coastal biomes, thicken them in Terralith cave biomes.
2. **In Control** (confirmed NeoForge 1.21.1, `1.21-10.2.x`): rule-based JSON conditions on
   light level, height, biome, distance-to-spawn — the surgical tool if we want "settled land is
   safe, wilderness/depth is not." Server-side, config-only.
3. Reject global mob-cap mods (Enhanced Mob Cap etc.) — uniform density change flattens the
   settled-vs-wild gradient we actually want.

**Revisit triggers:** playtesters wall themselves in every night or stop building outdoors
(too hard → In Control light/distance rules to soften settled areas); OR nights feel like a
skippable loading screen and Wearable Lanterns/shelter feel pointless (too soft → biome-scoped
spawn additions in wilderness, never blanket density).

**Interactions:** Wearable Lanterns must stay a *comfort* choice, not mandatory gear — vanilla
density keeps it that way. Shelter value comes from No Night Skip + winter, not spawn pressure.
Universal Graves means a bad night costs a corpse run, not progress — so Normal-difficulty deaths
are already the right size of consequence; do not add pressure that makes grave runs at night routine.

## Server smoke test (2–3 nights, dedicated server, 2+ players)

- Night 1 (near lit base): can players keep cooking/fishing/building at the settlement edge?
  Count hostile encounters within ~32 blocks of lit ground — expect near zero.
- Night 2 (caught out traveling, lantern worn): tense-but-survivable? Player should reach shelter
  or fight through 2–4 mobs, not a wall of them.
- Night 3 (deliberate night trip: cave mouth or structure): does chosen danger feel meaningfully
  hotter than the overworld surface? Death → grave recovery loop completes without rage.
- Log: mob counts around base, deaths, and whether anyone slept indoors out of fear vs. habit.
