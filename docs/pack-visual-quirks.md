# Pack Visual Quirks

Living lookup: when the captain posts an in-game screenshot asking "what is this?",
check here first before re-exploring worldgen or mod configs. Append new quirks as they
are triaged and resolved.

## Known Quirks

| What you might see | Almost certainly | Intended? | Where to look |
|--------------------|-----------------|-----------|---------------|
| Clownfish or tropical fish clustering and dying in rivers | Aquaculture 2 spawning fish in river biomes; predatory mobs (e.g. otters) killing them before the player finds them | Partially — fish spawning in rivers is an Aquaculture default; the attack restriction to otters + players was a deliberate fix | `server/beta/compose.yml` Aquaculture config; pack fish-attacker restrictions |
| Excess leaf or azalea clutter on beaches | Worldgen decoration density — azalea/flowering-azalea trees place near water in many biomes | Not ideal, triaged but not tuned | Structure curation datapack; biome modifier overrides |
| Odd blocks (gravel, stone variants) generating on gravel beaches | Vanilla surface rule noise or a mod surface decorator placing coastal features | Expected vanilla behavior; not a bug unless a specific mod is identified | Worldgen surface rules; Tectonic/Still Life beach generation |
| Non-Dynamic-Trees trees appearing (vanilla-shaped trunks/canopy) | Still Life trees (cypress/cedar/larch/olive/pine) or vanilla tree leak — DT and Still Life ran simultaneously before the tree-collision fix | Should be DT-only post-fix; vanilla leak = real bug | `newhaven-trees` mod; `feature_cancellers` in the DT treepack; `REMOVE_OLD_MODS` guard on beta compose |
| Unexpected villages or large structures in unusual biomes | Towns & Trails (T&T) villages; curated per-biome outposts; or vanilla village/outpost that slipped through the suppression datapack | T&T villages are intentional; vanilla suppression is via `zz_newhaven_vanilla_off` — check if it is mounted | `zz_newhaven_vanilla_off` datapack; T&T structure curation in `server/config-overrides/` (cristellib + towns_and_towers) |
| Blank or empty chat messages on the minimap / HUD | Xaero's Minimap waypoint-share spam — the minimap broadcasts share packets as chat payloads that some clients render as blank lines | Not intended; silenced via `/function xaero:autorun/set/silent/fairxaero` on the beta container after each RECREATE | Xaero config; `RCON` one-time command noted in beta compose comment |
| Villagers standing still with arms raised, no trade screen | `newhaven-villagers` ambient stub — arms are intentional (humanoid renderer), trade screen is blocked until full Hearthfolk content ships | Arms = intended; trade block = temporary stub | `mods/newhaven-villagers/` |
| Dogs that "die" but are not gone | `gooddog` runaway mechanic — fatal damage triggers a runaway event, the dog leaves and returns the next morning frail (1 heart); it did not actually die | Fully intended | `mods/gooddog/` `RunawayEvents.java`, `Homecoming.java` |
| Only 3 tamed wolves allowed | `gooddog` pack cap (`MAX_DOGS=3`) — taming a 4th wolf is refused with a pack-full message | Fully intended | `mods/gooddog/` `PackRules.java`, `GoodDogConfig.java` |

## Custom Mod Set

| Mod directory | Display name | What it does |
|---------------|-------------|--------------|
| `mods/gooddog` | Good Dog | Dogs never die — fatal damage triggers a runaway; the dog trots home next morning, hungry. Auto-registers on tame, caps pack at 3, shears = dismiss-to-wild. |
| `mods/hearthfolk` | Hearthfolk | Villagers with jobs, schedules, and shop stands. Living village economy with fisher, butcher, herbalist, cartographer, and more. |
| `mods/newhaven-backpack` | New Haven Backpack | Moves Backpacked's backpack into the Curios back slot. Migrates pre-existing equipped backpacks on login. |
| `mods/newhaven-core` | New Haven Core | Server-side world behavior: crop-growth catch-up on chunk load, empty-server hibernation, snow that only sticks in real snow biomes, lie-down rest (Well Rested buff), zombie reinforcement nerf, mob-cap tuning. |
| `mods/newhaven-inventory` | New Haven Inventory | Five storage actions (sort container, sort inventory, stow all, stow matching, take all) as buttons on compatible container screens; server validates every move. |
| `mods/newhaven-trees` | New Haven Trees | Dynamic Trees species matched to Still Life's cypress, cedar, larch, olive, and pine — prevents the DT/SL tree-collision that produced gappy trunks and vanilla leaks. |
| `mods/newhaven-villagers` | New Haven Villagers | Ambient-only villager stub: gives villagers articulated arms that visibly hold tools; blocks the vanilla trade screen until full Hearthfolk content ships. |
| `mods/tempo` | New Haven Tempo | Independently tunable multipliers for crop growth, animal aging, breed cooldown, and gestation delay. Scales vanilla timers without touching other systems. |

## Xaero / OPAC compatibility pins

The compose files own both OPAC and Minimap versions. Do not also list Minimap
in `CLIENT_ONLY` in `scripts/gen-client-pack.sh`: that second pass used to
overwrite the server pin with latest. The initial generator (`4ef20014`) already
pinned World Map to avoid an OPAC conflict, but left this Minimap override in
place. OPAC itself had stayed at 0.29.3 since the initial compose (`c7c46ddf`).

The known-good NeoForge 1.21.1 set is OPAC **0.29.3** (`h4aUy171`), Minimap
**26.4.2** (`JXvcT1hp`), and World Map **1.44.2** (`55gtOc9Y`). Their actual
`META-INF/neoforge.mods.toml` declarations accept Minecraft 1.21.1 and NeoForge
21.1.235. Minimap and World Map accept installed OPAC >=0.27.0. Floating Minimap
26.5.0 instead requires OPAC >=0.31.6, which caused the beta launch failure.
The generator checks the downloaded jar hashes, shared pin parity, and these
dependency ranges before publication (`scripts/verify-map-compat.py`).

The fix restores the existing production-compatible pair without upgrading OPAC
or changing its core integration. Claims, parties, and player configs remain
under `world/data/openpartiesandclaims/`; the main server config remains
`config/openpartiesandclaims-server.toml`. No data migration, save-directory
rename, or reset is required. Use the existing backup and save-safe handoff,
retaining snapshots.

Existing Prism instances update their managed mod jars on the next launch.
Preserve their Xaero maps, waypoints, configs, and all account/instance data;
reimporting the instance or clearing caches is unnecessary.
