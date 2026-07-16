# Lane 02 fishing-v1 datapack — captain flags

## 1. lockbox in junk.json — RESOLVED (auto) 2026-07-13

`catch-wrapper-v1` (lane-02-catch-wrapper-v1) landed on main 2026-07-13 and is
now the V1 crate source: `ItemFishedEvent` appends `aquaculture:lockbox` at the
biome-cell's crate weight. The "no V1 fishing source" concern is gone.

`aquaculture:lockbox` has been **removed from junk.json** in this commit,
honouring the brief's original intent. No captain action needed on this item.

## 2. neptunium_ingot in lockbox.json (weight 1)

`aquaculture:neptunium_ingot` is placed as a trophy-material keepsake at weight 1
(one-in-~four-chests expected frequency). SEA_SPEC §5.1 tones down Neptunium
gear; this drops the raw material rather than finished tools, which is consistent.
But it's the only non-vanilla material in the lockbox table.

**Captain call:** keep neptunium_ingot as the rare trophy keepsake, or cut it.

## 3. warm saltwater reach into temperate coasts

`red_grouper`, `jellyfish`, and `upgrade_aquatic:lionfish` all use
`include [ocean, beach], exclude [cold, snowy]` — meaning they appear at temperate
coasts (not just hot ones). The §4.7 table lists them in Warm Saltwater but the
biome-tag surface has no "warm" predicate; `c:is_hot` would over-restrict and miss
untagged Still Life temperate oceans (§11.2). Accepted as the least-bad option.

**Captain call:** endorse the temperate-coast reach, or add a second island-species
to compensate if this feels like too many non-local fish in cold-ish water.
