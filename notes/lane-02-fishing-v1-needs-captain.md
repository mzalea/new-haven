# Lane 02 fishing-v1 datapack — captain flags

## 1. lockbox in junk.json (weight 2)

Brief says remove `aquaculture:lockbox` from junk entirely, but junk is its only
fishing drop source in V1. Removing it leaves crates completely unobtainable
until the catch-wrapper lane adds a dedicated per-cell pool. Design keeps it in
junk at weight 2 (down from Aquaculture's shipped value) as an interim faucet.

**Captain call:** accept the interim weight-2 lockbox in junk, or pull it now
and accept /give-only lockbox testing until the catch wrapper lands.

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
