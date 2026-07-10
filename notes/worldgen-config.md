# World Gen Configuration Reference

> Edit changelog: Agents making substantive edits should add a timestamped note here.
> 2026-07-10: Replaced the retired worldgen-stack reference with the active Still Life + Lithosphere tuning surface.

Active launch stack: **Still Life + Lithosphere**.

Active tuning overlay: `server/datapacks/zz_new_haven_still_life_tuning/`.

Do not tune the retired worldgen stack for launch seed selection unless the Still Life path hard-fails. The current job is to pick and freeze a final overlay, seed, spawn, world border, and pregen radius.

## Tuning Order

1. **Map scale first** — continents and ocean distances must feel playable before biome flavor matters.
2. **Island density second** — add or reduce landfall only after the main continent/ocean scale is right.
3. **Climate last** — temperature and vegetation should support the chosen map, not rescue bad geography.

## Active Knobs

| File | Owns | Use When |
|------|------|----------|
| `data/lithosphere/worldgen/density_function/continents.json` | continent/ocean shape and effective macro scale | finalist maps are too huge, too fragmented, or too landlocked |
| `data/lithosphere/worldgen/noise/continentalness.json` | continent noise basis | continent scale changes need a broader/noisier adjustment than spline constants |
| `data/lithosphere/worldgen/noise/continent_regions.json` | broad continent-region mask | the whole map reads too sparse or too giant at 30k-40k scale |
| `data/lithosphere/worldgen/density_function/volcanic_islands.json` | island occurrence in ocean zones | ocean landfall is too sparse, too dense, or too speckled |
| `data/still_life/worldgen/density_function/temperature.json` | climate band size and warmth | a finalist has good shape but bad warm/cold distribution |
| `data/still_life/worldgen/density_function/vegetation.json` | wet/dry vegetation bands | a finalist has good shape but bad lush/arid balance |

## Scale Doctrine

The gallery's `40k x 40k` tiles are final-world context, not the launch play box. Judge candidates by the `5k`, `10k`, and `15k` guide frames first.

For launch, prefer a home region where:

- `6k-8k` contains several viable coastal settlement pockets.
- `10k-15k` contains expedition islands, deep ocean, and at least one long-range direction.
- The full `40k` tile promises longevity without making the launch region feel empty.

If the whole map feels like a good `40k` shape but too stretched for play, test a small overlay variant that tightens Lithosphere continent-region scale, then rescan a fixed seed set. Do not start a full hunt until the overlay feels right.

## Freeze Rule

Once a finalist seed is chosen, freeze this overlay before BlueMap confirmation, spawn placement, Chunky pregen, and server launch. Any overlay edit after that invalidates the seed review.
