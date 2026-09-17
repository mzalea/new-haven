# Configuration & Tuning

> **Frozen design reference.** A design-era spec the mods were built from, not current-state documentation. Where this and the code disagree, the code wins.

> Edit changelog: Agents making substantive edits should add a timestamped note here.
> 2026-07-14: Lane 06 — added the "Multiplayer economy (Lane 06)" defaults section (claims / teams / shops / voice / spawn protection). This is the config-defaults deliverable the brief named "CONFIG.md"; it lives here instead of a separate `CONFIG.md` to avoid a second, case-colliding config file and to keep Lane 10 reading one assembly-directives doc. Three numbers escalated to NEEDS-CAPTAIN §"Lane 06 Economy Config".
> 2026-07-10: Retired old Tectonic/Terralith/Terratonic worldgen guidance from active tuning; launch worldgen tuning now targets Still Life + Lithosphere through `zz_new_haven_still_life_tuning` only.
> 2026-07-05: Added edit-log prompt; no config directive changes.
> 2026-07-06: Updated Better Days directive to the decided 25/10 day length (SURVIVAL_SPEC §5.1); clarified the Serene Seasons conflict is the SEASON speed mode, not day length itself.
> 2026-07-07: Lane 09 split spike — clarified the GTX 1070-class baseline profile and the Distant Horizons/shader posture Lane 10 should package against.
> 2026-07-07: Added Lane 04 Create launch-trim directives: admin-gate Power Loader, boot-test the unofficial Steam 'n' Rails port, and defer Navigator/Central Kitchen until live smoke proves need.

Assembly-time directives — *how* the pack is tuned, separate from the mod index ([modlist.md](../modlist.md)) and the design intent ([vision.md](vision.md)). Versions and URLs still get confirmed at packwiz time.

## World generation

Rugged, ocean-forward terrain; variety from shape and coherent placement, not biome-stacking. The launch path is **Still Life + Lithosphere** with New Haven's overlay at `server/datapacks/zz_new_haven_still_life_tuning/`.

Tune only the active overlay before final seed selection:

1. **Lithosphere continent scale** — adjust `data/lithosphere/worldgen/density_function/continents.json` and related `data/lithosphere/worldgen/noise/*` only if the finalist maps are consistently too large or too fragmented.
2. **Lithosphere island placement** — adjust `data/lithosphere/worldgen/density_function/volcanic_islands.json` only if ocean landfall is too sparse or too cluttered.
3. **Still Life climate feel** — adjust `data/still_life/worldgen/density_function/temperature.json` and `vegetation.json` only after the map shape is good.

Do not spend launch time on the retired Tectonic/Terralith/Terratonic path unless the Still Life path hard-fails. Final seed, spawn, world border, and pregen radius all depend on this overlay being frozen.

## Structure density

Goal: settlements are **landmarks you find, not clutter you wade through.** A few-thousand-block sail should reveal **1–2 towns, not 5–10**, leaving pristine coast to claim.

Separate **variety** from **frequency**:
- **Leave full (variety only):** Towns & Towers, Villages & Pillages, most of Repurposed Structures (variants into existing pools); YUNG's suite (replaces vanilla structures).
- **Turn down (new spawns):** Tidal Towns, Ribbits, and Repurposed Structures' standalone extras stack *on top of* vanilla villages.

How:
1. **One structure-density datapack** overriding `worldgen/structure_set` spacing for settlement sets — vanilla villages, Tidal Towns, Ribbits, RS settlements — to a "landmark" tier.
2. **Repurposed Structures config** — thin or disable redundant standalone extras there (its config is thorough).
3. Leave the variety mods at full so each town you find is unique.

**Starting target:** villages default ~34 spacing / 8 separation → bump settlements to **~48–64 spacing**. Playtest: fly ~3–5k blocks, count settlements, adjust.

Side benefits: fewer structures = less free loot flooding the player-stand economy ([Hearthfolk](HEARTHFOLK_SPEC.md); Lootr keeps what remains per-player and fair); rarer settlements + big terrain + large oceans = long pristine coastlines to claim via Open Parties and Claims.

## Biomes & seasons

- **Serene Seasons** needs a season-mapping pass for Still Life biomes so seasonal color/temperature read correctly (Lane 41 dependency; if biome temp/color reads wrong after the day/night config lands, that mapping pass — not the time config — is the fix).
- **Better Days** — day/night length lever. Shipped on server **and** clients (SURVIVAL_SPEC §5.1). Exact keys in `config/betterdays-common.toml [time]`:
  - `speedMethod = "MINUTES"` — **never** `"SEASON"` (the latitude/day-length override that conflicts with Serene Seasons) and never `"RATIO"` (the mod default).
  - `daySpeedMinutes = 25.0`, `nightSpeedMinutes = 5.0` — real-minute day/night length (25/5, RCON-verified `notes/config-verify-daynight.md`).
  - `enableSleepFeature = false` — hands sleep to No Night Skip so the two mods don't fight over the night (see below). With it `true`, Better Days' `sleepSpeedMax = 110` fast-forwards a single sleeping player through the night, which is exactly the skip No Night Skip exists to prevent.
- **No Night Skip** is **authoritative** for unskippable night (zero-config mod: sleep still heals, sets spawn, and clears phantoms via vanilla, but does not advance time). Do **not** also set `gamerule playersSleepingPercentage 101` — that vanilla lever is the fallback only if No Night Skip is ever removed; don't ship both.
- **Serene Seasons** advances by world dayTime delta: `config/sereneseasons/seasons.toml` has `day_duration = 24000`, so one full stretched 25/5 cycle (still 24000 dayTime ticks) counts as exactly one season-day — no season config change is needed for the day-length stretch (RCON-confirmed). `sub_season_duration = 8` keeps TABLE_SPEC's 24-day seasons. Set `progress_season_while_offline = false`.

## Performance baseline

Target floor: **GTX 1070 · Skylake quad-core (i5-6600K / i7-6700K) · 16 GB RAM.** Bottleneck is the CPU, not the GPU — push work to the server, keep client native render low.

**Server (Orchard) does the heavy lifting:**
- **Chunky** pre-generates the world to the border before launch — clients never pay worldgen CPU cost.
- **Distant Horizons server-side** — distant generation on; the server builds and serves LODs to clients. Pre-genned chunks make this fast.
- **ServerCore** + low **simulation-distance** (5–6); keep **view-distance** generous enough to feed clients and DH.
- **Create: Power Loader** chunk-loaders cost server tick, not client FPS — cap loaded chunks modestly.

**Client (1070-class floor):**
- Allocate **8 GB** RAM (GC sweet spot).
- **Low vanilla render distance (6–8 chunks)** + **DH** for the far view — short native render, long LOD horizon.
- **Simulation distance 5–6**; Sodium defaults; reduced entity distance.
- Treat the no-shader profile as the real floor: Sodium + ImmediatelyFast + Entity Culling + JEI/Jade/AppleSkin/Xaero should feel playable before any optional atmosphere extras are layered on.
- **Shaders off by default.** Optional Sildur's Enhanced Default "Medium" @ 1080p ≈ 45–70 fps; toggle off near large Create contraptions.
- If Distant Horizons stays in the baseline, keep the first playable profile conservative: low native render distance, default DH quality, and no assumption that shaders or extra atmosphere mods are enabled together.

## Long-distance transport

Ships and rail are the preferred cheap transport: ships need little infrastructure and open the world early; rail costs more to build but makes repeated travel between settlements fast and cheap.

**Sea travel should stay genuinely viable at long range.** Boats are allowed to be
fast enough that a 5k-10k block voyage feels like a planned adventure, not a chore.
They should remain the preferred way to discover coasts, islands, monuments,
shipwrecks, and ocean towns because the trip itself is the content. Nether travel can
exist as a later logistics shortcut for established routes, but it should not become
the default answer for first discovery or ocean-facing play.

**Small Ships speed target:** keep everyday ships around vanilla-plus speed, but let
the fastest long-voyage vessel sit in the mid/high 30s km/h if playtesting feels good.
Avoid pushing ships so fast that islands blur past or Distant Horizons becomes the
only thing that matters; the target is comfortable voyage pacing, not instant travel.

**Elytra stays useful without becoming the default:**
- Keep Elytra Slot so players can carry and use an elytra for ordinary gliding without sacrificing armor.
- Use Aileron to disable firework boosting. Fireworks may keep their cosmetic contrails.
- Disable Aileron's Cloudskipper enchantment; it restores sustained high-speed, long-distance flight.
- Keep vanilla acquisition — End-gated and uncraftable.
- Leave elevation- and weather-assisted gliding available. These are situational opportunities, not an always-on replacement for transport infrastructure.

Do not add further elytra restrictions unless playtesting shows that ordinary gliding displaces ships or rail.

**Teleportation is intentionally absent from the initial build:**
- Do not ship Via Romana; instant road travel duplicates rail's infrastructure role.
- Do not ship Waystones initially. Test whether ships, rail, and ordinary travel become tedious before adding teleportation.
- If playtesting demonstrates genuine travel fatigue, reconsider Waystones only as a limited civic or emergency system: disable world generation and player crafting, use curated locations or single-use returns, and avoid a player-built settlement-to-settlement network.

## Engineering (Create)

Create as cozy settlement infrastructure, not a tech grind ([vision.md](vision.md)).
- **All addons must target Create 6.x** (the 5→6 update broke the addon API), not just 1.21.1 — confirm per addon.
- **Launch trim:** keep base Create, Slice & Dice, Steam 'n' Rails, Copycats+, Create Deco, Interiors, Connected, and Bells & Whistles. Defer Railways Navigator and Central Kitchen until a live smoke test proves they are needed; if Central Kitchen is deferred, remove Dragons Plus too.
- **Steam 'n' Rails gate:** the in-pack train addon is an unofficial NeoForge 1.21.1 port. It must pass a dedicated-server boot, two-station route, schedule, restart, and reconnect before quests depend on trains.
- **Power Loader policy:** ship chunk loaders admin-gated or recipe-disabled until a live TPS test proves a safe player-facing cap. Treat loaded chunks as server budget, not convenience QoL.
- **Config nudge:** modestly raise generator output so small water wheels/windmills power a cozy build without large stress arrays, but only after a booted server emits the real Create config files.

## Community systems (self-sustaining)

Dissolve the "Mayor" role into systems so the server doesn't depend on one organizer:

- **Seasonal rituals → repeatable, season-scoped FTB Quests** with shared-chest delivery and automatic rewards. The quest book runs the calendar; no one has to host an event.
- **Season-change announcements** → a small datapack reading the Serene Seasons season broadcasts the prompt and opens the quest (verify Serene Seasons exposes the season to commands/scoreboard). Optionally a Discord bridge or Orchard cron + RCON.
- **Onboarding built once** → a spawn hub: welcome signs, public waystone + rail station, starter shop, and an FTB Quests/Patchouli intro chapter. Lootr keeps latecomer loot fair.
- **Standing gathering** → a permanent market square (Hearthfolk player stands, [HEARTHFOLK_SPEC.md](HEARTHFOLK_SPEC.md)) + always-available server quests; no host needed.

For a 5–8 person core, the self-running seasonal quests + the build-once spawn hub carry the load; the announcement layer is optional. Automation covers the recurring chores — it doesn't replace the one-time setup, which the core does together before launch.

## Multiplayer economy (Lane 06)

The social-layer config: land claims, teams, player shops, proximity voice, and
spawn protection. Goal is **neighbors, not rivals** — systems carry the server so
no one has to be mayor ([workstreams.md §06](../../ops/workstreams.md); [vision.md](vision.md)).
Mods and sides confirmed against [modlist.md](../modlist.md): FTB Teams (Both), Open
Parties and Claims (Both), Hearthfolk (Server; the shop layer — no third-party
economy mod, [HEARTHFOLK_SPEC.md](HEARTHFOLK_SPEC.md)), Plasmo Voice (Both),
Lootr (Both). OPAC default values below were read from the mod's
`ServerConfig.java` (`maxPlayerClaims = 500`, `maxPlayerClaimForceloads = 10`,
`partyOwnedClaims = false`, `claimBonusPerPartyMember = 100` are the upstream
defaults we are changing away from).

### Recommended defaults

| Mod | Setting | Recommended value | Rationale |
|-----|---------|-------------------|-----------|
| Open Parties and Claims | `maxPlayerClaims` (chunks/player) | **144** — *captain to confirm exact number* | Upstream 500 chunks/player is sprawl on a 5–10 player cozy server. 144 chunks ≈ a 12×12-chunk (192×192-block) homestead each — generous without carpeting the coast. Exact number escalated to NEEDS-CAPTAIN. |
| Open Parties and Claims | `maxPlayerClaimForceloads` | **0** | Player forceloads keep chunks ticking on Orchard and would bypass the admin-gated Create Power Loader path (see *Engineering (Create)* above). Keep chunk-loading an admin / Power-Loader decision, not a per-player faucet. |
| Open Parties and Claims | `claimsEnabled`, `partiesEnabled` | **true** (upstream default) | Claiming + parties are the anti-grief spine; available day-one. |
| Open Parties and Claims | `partyOwnedClaims` | **true** (change from default `false`) | Neighbors-not-rivals: OPAC party members co-build inside shared claims instead of each fencing a private plot. Note: OPAC parties are a **separate** system from FTB Teams — see papercut below. |
| Open Parties and Claims | `claimBonusPerPartyMember` | **100** (upstream default) | Teams get proportional extra room on top of the per-player base without raising the base. |
| Open Parties and Claims | server claim over spawn/market hub | **Claim the hub chunks as an OPAC server claim** (OP-only edit, interactions allowed); exact extent = *captain / build call* | Precise, visible on Xaero's map, lets players use shops and paths inside the hub while blocking griefing. Replaces vanilla spawn-protection (see below). Extent depends on the market square, which isn't built yet — escalated. |
| Vanilla (`server.properties`) | `spawn-protection` | **0** | Turned off in favor of the OPAC server claim. Two overlapping protections is the papercut to avoid — vanilla `spawn-protection` blocks legitimate block interaction (e.g. using a shop/door) for non-ops inside its radius, which fights the hub's purpose. |
| FTB Teams | team creation | **Open day-one** (no permission node denied) | Co-op from the first session; `command.ftbteams.party.create/join/invite/leave` stay granted. No progression gate. |
| FTB Teams | shared quest progression | **On** (default) | Play-together pack: FTBQuests progression is shared within an FTB party. Solo-in-team progression is not supported by FTB by default — accepted, not worth a Java workaround for a co-op server. |
| FTB Teams | party type | **Invite-only** (default) | Prevents accidental joins; "allies" cover trusted non-members without a full invite. |
| Hearthfolk | shop access (v1) | **Open day-one, no permission node** | v1 trade is *talking to the villager* backed by village stores — there is no player-run stand yet (parked on the Farmer's Market branch, [HEARTHFOLK_SPEC.md](HEARTHFOLK_SPEC.md) §6). No FTB Teams / OPAC node gates villager trade. This corrects the brief's premise that a "shop open" permission node is needed at launch — it isn't. |
| Hearthfolk | player-run stand access (**deferred**) | OPAC claim membership + Hearthfolk `ShopClaim` owner | When the Farmer's Market branch lands: the stand block-entity is theft-proof by design; who may place/break a stand follows the OPAC claim the chunk sits in; the `ShopClaim` records the owner. Still no separate shop-permission node — access is claim-based + owner-based. |
| Plasmo Voice | `modlist.md` Side | **Both** (bundle client-side; no change — already Both) | Proximity voice needs a **client** mod to hear/speak; it is **not** server-side-only. Ship it in the client pack. A client that opts out degrades gracefully to silent — the server still runs. |
| Plasmo Voice | required vs optional | **Included, not required** | On by default as a convenience; not a gate on playing. |
| Plasmo Voice | voice transport / port | ⚠ **UDP — escalated** | Plasmo Voice carries audio over UDP. The ship's ingress is **Cloudflare Tunnel only, zero port forwards**, which does not proxy arbitrary UDP. "Voice works" cannot pass smoke until this is resolved (dedicated relay host/port, LAN-only voice, or accept-broken). Escalated to NEEDS-CAPTAIN. |
| Lootr | claims/teams intersection | **No Lootr-specific claim/team config needed** | Lootr's per-player loot is orthogonal to claims and teams; Lane 05 already verified Lootr copies post-firewall loot per player ([STRUCTURES_SPEC](STRUCTURES_SPEC.md) §10.3). No setting here. |

### Two-systems papercut (FTB Teams vs OPAC parties)

FTB Teams (quest progression + team identity) and OPAC parties (shared claim
editing) are **independent** — forming one does not form the other, and OPAC does
not auto-sync FTB team membership. On a small cozy server the practical guidance
is: form an **FTB Team** for questing together, and an **OPAC party** for
co-building in shared claims; they can have the same members. This is a minor UX
papercut, not a blocker, and does not need a bridge mod at launch. Flag for
onboarding docs (Lane 08 quest intro) so the two "team" concepts aren't confusing.

### Smoke test (from §06)

- Two players can form an FTB Team, form an OPAC party, claim adjacent land, trade
  at a Hearthfolk villager, and each open Lootr chests separately (independent loot).
- Claims render on Xaero's map (OPAC integration).
- Hearthfolk villager trade works with no admin intervention.
- Voice works **or fails gracefully** — pending the UDP/Cloudflare resolution.
