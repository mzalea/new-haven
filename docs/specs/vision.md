# Vision — New Haven

> **Frozen design reference.** A design-era spec the mods were built from, not current-state documentation. Where this and the code disagree, the code wins.

> Edit changelog: Agents making substantive edits should add a timestamped note here.
> 2026-07-10: Updated the worldgen north-star implementation from the retired Tectonic/Terralith path to the active Still Life + Lithosphere stack.
> 2026-07-05: Added edit-log prompt; no vision changes.

The north star. Not a spec — the feeling we're building toward. When a decision is unclear, this is the tiebreaker; the modlist and quests are downstream of it.

## The essence

A cozy ocean-to-plate life. Fish the seas, explore the deep, sail real ships, cook what you catch and grow — all on a seasonal clock, with no combat pressure on the water. A world you *live in*, not one you strip-mine.

## The loop

The pack turns on one gentle loop: **fish and forage → cook and store → weather the seasons → build a settlement → sail out for more.** Fishing is the year-round anchor; cooking turns the catch into comfort; seasons set the rhythm; the settlement is home; the sea is the horizon that keeps pulling you back out. Engineering and trade are how settlements grow and connect — never the reason to play.

Fishing should support long, social sessions: people sitting together on Discord, casting for food, trade goods, odd junk, and the rare catch that makes everyone react. The rhythm stays close to vanilla: anticipation, catch, reveal. Mandatory catch-failure minigames are not the target. Biome flavor matters, but as loose realism: lakes, rivers, swamps, caves, cold water, and oceans should feel different without turning fishing into a simulation.

## The world we want

Realism through *shaping*, not *stacking*. Most packs add nature by bolting on biome mods until the map is a sampler platter. New Haven earns its nature by shaping the world itself: rugged, eroded terrain with real mountain ranges and fjord coasts; deep, wide, navigable oceans dotted with islands; rivers that flow by climate; forests that grow from saplings, spread, and fall whole. Variety comes from terrain and coherent placement, not from a new biome every two hundred blocks.

The benchmark in our heads is AI-diffusion terrain — coherent, geological, continent-scale. We can't run it (Fabric-only, GPU-bound, server-side infeasible), so we approximate its *coherence* by hand: Still Life + Lithosphere for naturalistic terrain and biomes, Distant Horizons for true-horizon scale, and New Haven's own overlay for deliberate continents, island-dotted seas, and readable climate. Restraint is the aesthetic.

### What it should feel like

- **To a vanilla player:** vanilla, grown up. Familiar blocks and biomes, but the horizon stretches for real, mountains are ranges, oceans are voyages, and the forest you chop grows back.
- **To a biome-mod player:** curated, not crammed. Fewer novelty blocks, bigger coherent regions, geography that makes sense — variety from terrain, not biome salad.
- **To a modpack player:** the world is the content. The ocean is the map, not a backdrop. Themed and lived-in, not kitchen-sink.

## Pillars

- **The sea is the heart.** Fishing is the year-round food source; the ocean is a place to explore, not a hazard to survive. The water is cozy by default, not toothless: threats belong in storms, depth, structures, caves, and chosen expeditions, not in constant harassment of ordinary fishing and early sailing.
- **Seasons guide, they don't gate.** A clock you feel, never a lock that stops you.
- **Nothing is force-ordered.** Quests appear as available; dependencies are soft. Play your way.
- **Cozy over hardcore.** No combat pressure on the water by design. Comfort, craft, and place over grind.
- **Coherence over maximalism.** Shape the world; don't drown it in mods. Cull before you cram. Settlements, structures, and loot are landmarks you *find*, not clutter you wade through — wilderness should outweigh civilization, so there's always an untouched coast to make your own.
- **A coast worth sharing.** Multiplayer is neighbors, not rivals — settlements, shops, and rail lines that connect people, plus shared milestones that pull the server together briefly, then let everyone scatter back to what they love. The rhythms run on systems, not on one organizer: seasonal quests that announce and reward themselves, a build-once spawn that greets every newcomer. Leadership is optional and shared — nobody is conscripted into running the place.
- **Accessible by design.** It should run on modest hardware — our floor is a GTX 1070 and a 2015-era quad-core. The server does the heavy lifting (pre-generating the world, serving distant terrain) so weak clients just render and enjoy.
- **Built to be lived in.** Atmosphere counts as content — sound, weather, vistas, and the feel of distance matter as much as mechanics.
- **Built to age.** There's no win condition to exhaust — the plateau of fishing, seasons, building, and trade *is* the game. The world accumulates memory (photos, maps, lived-in towns) and becomes a keepsake, so when the tide finally goes out it reads as a closing chapter, not a deleted save.

## What we accept

Honest limits, so we don't chase them:

- Shaders are an optional, lowkey, default-off client treat (Sodium + Iris, a DH-aware pack like Sildur's Enhanced Default). The world must look right *without* them — a bonus, not a baseline.
- No true AI watersheds — rivers are coherent, not perfect.
- NeoForge 1.21.1, locked. Fabric-only dreams (Terrain Diffusion) stay dreams.

## Not goals

- Not a kitchen-sink pack.
- Not a combat or difficulty pack.
- Not a tech-grind pack — Create is cozy settlement infrastructure (mills, kitchens, trains, harbor cranes, decor), not an energy grid, oil refinery, or weapons platform. Engineering serves the settlement; it isn't the destination.
- Not a biome catalog — we cull before we cram.
