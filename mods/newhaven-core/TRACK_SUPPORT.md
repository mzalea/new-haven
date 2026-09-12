# Create track support gate

## Pinned source and call chain

Pack pin: `create:UjX6dr61`, **Create 6.0.10 for Minecraft 1.21.1**.
The distributed jar reports source commit
[`ac0c444d9828da3453ae8cc65338e8de063286fb`](https://github.com/Creators-of-Create/Create/tree/ac0c444d9828da3453ae8cc65338e8de063286fb).
Jar SHA-1: `0e97e49837bed766e6f28a4c95b04885d6acc353`.
Signatures and mutation order were checked against that jar with `javap` and CFR.

Sources below are under `com/simibubi/create/content/trains/track/`:

- **Ordinary placement:** `TrackBlockItem.useOn` delegates to vanilla `BlockItem.useOn`
  when no start rail is selected (also for offhand/null-player placement). Inherited
  `BlockItem.place -> getPlacementState -> canPlace` runs before `placeBlock` or item
  consumption. `TrackItemSupportMixin` adds a denial there only for `TrackBlockItem`.
  A direct `BlockItem.place` call and server `ServerPlayerGameMode.useItemOn` cannot
  bypass this gate. Stock placement/permission/collision checks still run on success.
- **Connections:** `TrackBlockItem.useOn -> TrackPlacement.tryConnect` calculates
  straight extents and the optional `BezierConnection`. `TrackPlacementSupportMixin`
  validates immediately before the **first** `placeTracks(..., simulate=true)` call.
  The final plan is available, but Create has not consumed inventory, paved blocks,
  placed track endpoints, changed BEs, or added graph connections. A denial returns
  invalid `PlacementInfo` through Create's own message/preview path.
- Only after that hook does stock Create simulate costs, scan/consume inventory,
  `paveTracks(..., false)` and `placeTracks(..., false)`, followed by
  `TrackBlockEntity.addConnection` and smoothing. An endpoint-only place event would
  miss both the extended straights and the curve between these BEs.
- `PlaceExtendedCurvePacket` only sets the selected item's extended-curve component;
  final placement still takes the same `useOn -> tryConnect` path.

## Support policy

Build the deck/support **before** laying new rails. Every proposed straight track
cell and every column along the curved centreline needs support underneath. A pair
of supported endpoints does not support an empty middle. Support is local beneath
the track; this is not a terrain-grounding, pillar-spacing, or collapse simulation.

For ordinary/straight track, the block directly below must be non-replaceable,
not another rail, and satisfy vanilla
`BlockState.isFaceSturdy(..., Direction.UP, SupportType.CENTER)`.
This uses the block's real `getBlockSupportShape`, not an arbitrary mod whitelist.

- Full blocks and top/double slabs work.
- Real Create girders work, including horizontal and waterlogged girders.
  `GirderBlock.getBlockSupportShape` explicitly adds an eight-voxel vertical pole,
  which satisfies `CENTER` even when its visible girder shape is horizontal.
- Other structural blocks work when their actual top support API satisfies the
  same predicate. A waterlogged support is still a support.
- Air, bare fluids, replaceable plants and other rails do not work. A bottom slab
  one block below a flat track leaves a gap and is not accepted.
- Curved/sloped decks use Create's own face-normal interpolation and paver offset
  (`rail + 3/16 up - 1 1/8 along the face normal`). The lowest deck height in each
  crossed column determines its full/top-slab support cell. Where stock paving
  steps up by a half block, a bottom slab in the cell above is accepted as well.
  Tests build those decks with **Create's actual `TrackPaver`**, not our predicate.

The curve traversal follows Create's segments and splits each at **every X/Z grid
crossing**. It does not use `BezierConnection.rasterise()`: that rendering helper
deliberately prunes some centreline columns. A regression test removes the actual
midpoint column that the thinned raster previously missed.

An offhand block is not itself existing support. Offhand auto-paving still works
over an already supported route; it cannot authorize an empty route. In particular,
`TrackPaver.paveCurve` for metal girders returns a cost without placing curve support
blocks: `BezierConnection.hasGirder` renders girders, but is not proof of a built
deck. Build real support under the centreline. Side-only girder decoration or an
isolated pillar is not a substitute for that continuous support.

Unknown support chunks reject without force-loading them. No survival/creative/op
exemption exists. Old tracks/connections are never swept, removed, or migrated;
removing support after placement does not trigger destruction. Recipes, stock item
costs and `maxTrackPlacementLength = 64` are untouched.

## Optional integration and preview

The separate Create mixin config follows core's optional-mod separation. Its plugin
skips all three mixins when Create is absent. With Create present the config is
**required**, with required injection counts: hook drift must fail visibly instead
of silently allowing floating rails.

Both logical sides use the same validation. Client connection caching is cleared
before planning because Create's stock cache key does not include the support
blocks. This lets a stationary preview refresh after a deck edit. Client rendering
has not been visually exercised by the headless integration test.

## Reproducible verification

From the repository root:

```sh
./mods/gooddog/gradlew -p mods/gooddog build
./mods/newhaven-core/gradlew -p mods/newhaven-core build runGameTestServer
bash mods/newhaven-core/test-track-support.sh
```

The last command compiles the integration-only source directory, loads the exact
Modrinth Create jar and its bundled dependencies, and enables only `newhaven_tracks`
in a disposable local GameTest world. It requires both the scenario receipt and
the GameTest success line: an early Minecraft loading error can otherwise exit zero.
CI runs this gate for core after the normal Create-absent suite.

Coverage in the pinned-Create test:

- Full blocks, top/double slabs, vertical/horizontal/waterlogged girders succeed.
- Air, water, replaceable grass, a low bottom slab and another rail reject through
  item `useOn`, direct inherited `place`, server game-mode `useItemOn` and offhand use.
- A 16-block span with supported endpoints rejects with an unsupported middle;
  adding the complete deck succeeds at stock cost, in survival and creative.
- Real turns, ascending connections and an inclined-to-flat transition succeed on
  Create-built full/slab decks; floating paths and a removed midpoint column reject.
- Offhand rendered-girder mode cannot bypass the missing curve support.
- Rejection snapshots compare all blocks/BEs in the test volume, serialized
  **nonempty** railway graphs, both item stacks and selection components.
- A pre-existing unsupported curve and its graph survive all checks and real BE ticks.

The old wheat-growth GameTest failed once locally and passed on retry; this test's
immediate light/random-growth timing is independent of the track hooks.

## Beta human-test station (coordinator-owned)

After reviewed integration onto the final beta revision, prepare a fresh marked
station away from existing player builds:

1. A single-block/top-slab/girder supported placement row and an adjacent air row.
2. Two supported straight endpoints with an empty middle; count tracks before/after
   denial, then add the deck and place successfully.
3. A full-deck turn and a stepped-slab incline, each with a marked removable middle
   support column; verify denial with the hole and success after restoring it.
4. Check that adding/removing that middle support refreshes the stationary preview
   and that denial reads “Tracks need a block or support underneath the whole path.”
5. Include a pre-existing floating-rail fixture to confirm continued train use and
   unchanged connections, without modifying existing player builds.

The coordinator owns final revision/artifact compatibility, actual station
coordinates, launch/join proof and the combined human-test readiness notification.
