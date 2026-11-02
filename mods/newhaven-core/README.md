# New Haven Core

Server-side world rules for New Haven — the home for pack behavior that does
not warrant its own mod:

- Seasonal calendar and day-length control (Serene Seasons / Better Days bridge).
- Crops: bonemeal growth-stage cap, offline growth catch-up on chunk load.
- Wildlife: data-driven spawn authority and rulesets, chunk-load repopulation,
  crowd caps, predator/prey tuning, `/repopcal` calibration commands.
- World feel: snow that only sticks in real snow biomes, empty-server
  hibernation, lie-down rest, zombie-reinforcement nerf, night wolf packs,
  light through slabs and stairs (Bedrock style).
- Blocks: pale oak set, moss slab.
- Integrations: Open Parties and Claims rules (pacified claimed outposts,
  structure-claim blocklist), diet death reset, Dynamic Trees artifact cleanup,
  thrasher spawn guards, Chunky auto-pause, `/feedback` → GitHub issue outbox.

MIT. Built for NeoForge 21.1.235 / Minecraft 1.21.1 / Java 21.

```sh
./gradlew jar
```

## Create generator prediction

When CobbleGen is installed, Core corrects Create's optimized drill predictions from
cobblestone to cobbled deepslate and stone to deepslate, matching the pack's generator
rules. An existing cobblestone/stone block breaks normally before regenerating; matching
deepslate outputs retain cached harvesting. Basalt and other predictions are unchanged.
The optional Create target is skipped when absent; a changed target signature fails
injection validation when present. There is no configuration toggle.

`mise run mod:check newhaven-core` runs both the normal no-Create GameTests and the
generator gate. To run only the latter after building Good Dog:

```sh
./gradlew runGeneratorTestServer -PgeneratorTests
```

This isolated rig loads vendored Create 6.0.10-nh1 and CobbleGen `K4IinUMI`, copies
`server/config-overrides/cobblegen.json5`, and exercises drill/millstone harvesting,
regeneration, cached deepslate harvesting, ordinary mining, and basalt. CobbleGen's
unconditionally registered tests require its own test-only config and are excluded
from this production-config rig. NeoForge's pinned horizontal-interaction registry
does not naturally return stone; a temporary interaction tests that return correction
and is restored immediately. Falling-lava stone regeneration is checked separately.

Delivery requires the normal PR/main build and beta proof before any production
release. Installing this mixin requires a restart; production promotion is a separate
decision. Existing iron and inventories are preserved.

## Chat presentation

- `/help` shows the curated, permission-aware server command list. Vanilla `/help <command>` lookup remains available.
- `/color` previews clickable suggestions; `/color <name>` sets only the caller's public-chat name color.
  Choices: `white`, `gray`, `aqua`, `green`, `yellow`, `gold`, `light_purple`; `/color default` restores
  your stable UUID-derived color. Everyone gets a readable color from `floorMod(UUID.hashCode(), 7)`
  over that fixed ordered palette; colors are not unique and never randomized per session.
  Color arguments are case-insensitive. Only explicit preferences persist by UUID in overworld
  `data/newhaven_chat_colors.dat`; viewing/using the UUID default creates no saved preference entry.
- Normal public player chat uses vanilla `<name> message` and narration, with gray body text and a
  UUID-derived or explicitly chosen name color. Tabs, nameplates, teams, private
  messages, `/say`, and external mod messages are not themed. Explicit body styles such as links survive.
- The server changes only the `ChatType.Bound` argument at the normal chat broadcast call. The original
  `PlayerChatMessage`, signature, filtering, recipients and reportable player-chat packet path remain intact.
  The tiny `data/newhaven_core/chat_type/chat.json` is bundled in the existing core jar and synced through
  Minecraft's chat-type registry. No new client mod, font asset, resource pack, or standalone datapack install.
  Core already ships on both sides for other pack features; keep the normal pack distribution process.

### Deferred presentation choices

**Font recommendation:** retain vanilla's font. No tracked font overrides were found in the pack; this
slice uses ordinary text components and restrained color. A datapack can define chat decoration but
cannot replace glyphs. Strongest dissent: a small client resource pack could improve glyph legibility,
but needs an approved font/license and client delivery, affects text beyond chat if it overrides the
default font, and is not justified by an in-game visual comparison yet.

**Zeno starvation messages:** deferred, with vanilla behavior intact. No verified target UUID or approved
message list is present in the inspected project evidence. Existing death hooks handle drops and diet,
not player death-message substitution. A later bounded slice should target the death-message component
inside `ServerPlayer.die` only when its actual `DamageSource.is(DamageTypes.STARVE)` and configured UUID
match, using an empty-by-default approved list. Preserve vanilla death packets, gamerules, team visibility,
and combat tracking; do not cancel death or broadcast a second system message from `LivingDeathEvent`.
That needs focused death-packet/filter tests, so no inert hook or speculative joke list is added here.

Verification: core unit tests plus `ChatPresentationGameTests` cover the live registered `/help` replacement,
lookup retention, permissions, self-only color commands, unsafe input rejection, saved-data NBT round trips,
registry decoration and identity/link preservation. A signed, two-client in-game visual/reporting smoke
test remains a coordinator follow-up after review; headless GameTests do not establish visual contrast.

## Ambient bird companions

Registered, standing Naturalist birds fly locally and report visible threats to their owner's minimap.
Head perches last at most 100 ticks, followed by at least 300 ticks before another perch attempt.
Movement uses the bird's flying navigation, with bounded path retries; blocked terrain can prevent flight.
The pinned Naturalist 2.0.2 `BirdWanderGoal` excludes tame birds, and its head mount has no expiry,
so `BirdAmbientGoal` supplies those two missing behaviors. Parking stops both flight and detection.

GoodDog sends optional v2 payloads with bird UUID, dimension, and lifetime. Each bird owns one temporary
Xaero waypoint, with at most 16 markers per client. Cleanup uses exact object references in the previous
waypoint set, including on set/world changes, disconnect, and expiry. The JXvcT1hp pin is Xaero 26.4.2
(`xaerominimap`); its constructor's first boolean is `temporary`, its save loop skips temporary markers,
and `getList()` is the live set. Markers bypass waypoint-creation events and carry a third-party origin.

Build `../gooddog` first, then run `./gradlew test build runGameTestServer` here. The native-bird rig uses
an externally supplied current pack jar, without changing a running world:

```sh
./gradlew runBirdTestServer -PnaturalistTestJar=/path/to/naturalist-2.0.2-neoforge-1.21.1.jar
```

`BirdAmbientGameTests` checks actual perch expiry, flight, park/stop, and outgoing detection/clear packets.
GoodDog's unit tests round-trip those codecs and drive the production marker state with pinned Xaero
objects. These headless checks do not establish minimap rendering or the visual feel of flight.

## Nether travel and optional polygon borders

Ordinary portals reverse vanilla scaling: Overworld → Nether multiplies displacement
from `portal_origin` by eight; return travel divides it by eight. Creative-only
`/give @s newhaven_core:elder_portal` retains vanilla absolute coordinate scaling.
An Elder trip returns to its recorded Overworld Elder portal through either kind
of Nether exit. A missing/destroyed Elder anchor, or entering a Nether Elder exit
without an anchor, falls back to a safe position near world spawn. Ordinary round
trips supersede older Elder anchors. Trip state is serialized with the player.

The shipped configuration preserves saved spawn and the existing vanilla world
border (currently 25,000 blocks wide on production, observed 2026-11-02). It does
not change the border size or center. `polygon_borders` lists are empty by default;
setting an ordered `x,z` polygon adds a restriction inside the vanilla border.
`portal_origin.use_as_world_spawn` stays false. The example 15,000-coordinate spawn
and restrictive example polygons from the initial proposal are not shipped.

Landings require dry, collision-free space, safe solid support, and the complete
entity footprint inside both borders. The local search stays within eight blocks
horizontally and sixteen vertically; it cancels travel if no safe position exists
and never builds a landing platform. Portal frame creation also requires its full
footprint to fit. Existing exits are filtered before choosing the nearest one.

`mise run mod:check newhaven-core` includes native destination-method tests for
normal/Elder routing, actual frame creation, landing hazards, and player NBT
save/load. These are not a real client connection or a process-restart test.
The normal exact beta client-join gate remains required before release; visual
polygon-wall inspection remains relevant when an operator enables polygons.
