# New Haven — Recommended Client Settings

The pack does the heavy lifting on the server: Chunky pre-generates the
world and Distant Horizons builds LODs server-side. The client's job is to render
and enjoy. This profile ships alongside [INSTALL.md](../INSTALL.md) and tells a player
how to set up a client that stays smooth on the target hardware floor.

Sources: the client/server mod split and the pack performance baseline.

## 1. Minimum specs

The target floor is a **GTX 1070-class** machine. New Haven is CPU-bound, not
GPU-bound, so a mid-range GPU is fine; the CPU and RAM allocation matter more.

| Component | Floor | Notes |
|-----------|-------|-------|
| GPU | GTX 1070-class | Playable with shaders off; GPU is not the bottleneck |
| CPU | Skylake quad-core (i5-6600K / i7-6700K) | The real bottleneck; work is pushed to the server |
| System RAM | 16 GB | So 8 GB can go to the game without starving the OS |
| Java | **Java 21** | Required by NeoForge 1.21.1 |
| RAM allocation | **8 GB** to Minecraft | The GC sweet spot; more is not better here |

## 2. Required client mods

These are the `modlist.md` Side = Client rows. Every one must be installed on the
client for the intended experience; the render/UI/perf helpers are the smallest
profile that still supports the loop and onboarding.

**Render / performance:**

- **Sodium** — render engine; cuts CPU-side render overhead. Replaces Embeddium and enables Iris.
- **Iris** — shader loader. Installed so shaders are *available*, but shaders stay **default off** (see §5).
- **ImmediatelyFast** — immediate-mode rendering speedup.
- **Window Resize Fix (Iris & Distant Horizons)** — client-only depth-buffer fix for resizing or switching fullscreen with shaders and DH enabled.
- **Entity Culling** — skips rendering off-screen entities.
- **ModelFix** — fixes entity model rendering artifacts.

**Interface / info:**

- **JEI (Just Enough Items)** — recipe viewer; essential with the Farmer's Delight addon recipes.
- **AppleSkin** — shows food saturation and hunger on the HUD.
- **Jade** — block and mob info tooltips.
- **Xaero's Minimap** — minimap with death waypoints.
- **Xaero's World Map** — full-screen map; pairs with the Minimap.
- **New Haven Inventory** — five compact storage actions: sort box/bag, stow all,
  stow matching items, and take matching items out.

**Atmosphere (shipped in the base client install):** AmbientSounds, Sound Physics
Remastered, Cool Rain, and the Visual & Animation mods (Not Enough Animations,
3D Skin Layers, Subtle Effects, Traveler's Titles, and the rest of the
`modlist.md` Atmosphere Client rows). These are part of the required install per
the client profile, but they carry a modest FPS cost; move them to optional extras
if the baseline profile needs more headroom.

FerriteCore, ModernFix, Noisium, and Clumps are shared both-sided performance
mods; they come with the pack on both sides, not just the client.

## 3. Recommended render settings

The 1070-class baseline:

| Setting | Value | Why |
|---------|-------|-----|
| RAM allocation | **8 GB** | GC sweet spot |
| Render distance | **6–8 chunks** | Short native render; Distant Horizons carries the far view |
| Simulation distance | **5–6** | Keeps client-side entity/tick cost low |
| Shaders | **Off** | The no-shader profile is the real floor (see §5) |
| Entity distance | Reduced | Sodium's reduced-entity-distance option; pairs with Entity Culling |
| Graphics | Sodium defaults | Tune down further only if FPS dips near Create/harbors |

The rule: the no-shader stack (Sodium + ImmediatelyFast + Entity Culling +
JEI/Jade/AppleSkin/Xaero) should feel playable **before** any atmosphere extras or
shaders are layered on. If it doesn't, fix the baseline first — don't paper over
it with more mods.

## 4. Distant Horizons guidance

**Distant Horizons 3.2.0-b is enabled in the baseline.** It
renders terrain to the true horizon as LODs — the biggest visual win over open
ocean. The server serves LODs to clients, and the pre-genned world makes that fast.

The pack-owned [DH config](config/DistantHorizons.toml) ships with Window Resize
Fix 1.3.1. It restores rendering at 128 chunks, medium horizontal/vertical quality,
textured LODs, four worker threads, Auto overdraw, and disabled curvature. The owner
confirmed window-resize recovery on RTX 3060 / Linux with Iris 1.8.14-beta.1,
Sodium 0.8.13, and Sildur's Enhanced Default 1.20 Fancy.

**Existing profiles:** midsummer.12 replaces the old disabled/custom DH config on
the next pack update. This is a managed base file, not an apply-once Default Options
seed. Later updates preserve player adjustments unless the shipped DH config
changes again. The fix JAR is also Packwiz-managed; a manually installed copy with
the same filename becomes managed without creating a duplicate.

The lower-end hardware floor still needs an in-game performance check:

- Low native render distance (6–8 chunks) with DH providing the far horizon.
- **Medium DH quality** — reduce distance/quality if needed on the 1070 floor.
- Do not assume shaders and DH are enabled together; treat each as independent.

**Live-verification gate:** DH stays in the baseline **only if** server-side LOD serving
and low-render-distance ocean play prove reliable on the target floor. If DH shows
stutter spikes, visual corruption over open ocean, or fragile server LOD serving in
live testing, it moves to the **optional client extras** profile instead.

## 5. Optional client extras

- **Shader pack** — Iris ships Sildur's Enhanced Default (lowkey, DH-aware).
  **Default off.** Sildur's "Medium" @ 1080p runs roughly 45–70 fps on the floor;
  toggle it off near large Create contraptions. Support is never gated on shaders.
- **Atmosphere mods pending a modest-client FPS pass** — AmbientSounds, Sound
  Physics Remastered, Cool Rain, and the Visual & Animation mods are in the base
  install today, but any that cost noticeable FPS or audio CPU can move
  into an optional extras profile after a modest-client pass. If that happens, the
  base floor is unaffected: the pack is designed to play normally with these off.

## 5a. Voice chat (optional)

The server runs **Plasmo Voice** (proximity voice) but does **not** require the
client mod — join without it and you simply won't hear or send voice. If you do
install the Plasmo Voice client:

- Set **activation to Push-to-Talk** (Voice settings → Activation). This is the
  recommended default; the server does not force it.
- The server shows an icon above players who don't have the mod or have voice
  turned off, so it's visible when someone can't hear you.

## 6. First-join checklist

Steps a new player takes to confirm the client is configured correctly:

1. **Java + RAM** — launch with Java 21 and 8 GB allocated. Confirm in the launcher.
2. **Mods present** — verify all §2 required client mods loaded (check the mod list in-game).
3. **Render settings** — set render distance to 6–8, simulation distance to 5–6.
4. **Shaders off** — confirm Iris shaders are disabled (shaders default off).
5. **FPS baseline** — with shaders off, stand in an ordinary area and confirm a
   comfortable frame rate. This is your floor; everything optional is layered on top of it.
6. **DH horizon** — look out over open terrain or ocean and confirm Distant Horizons
   is drawing the far horizon without stutter spikes or visual corruption.
7. **Stress check** — walk near Create machinery or a harbor. If FPS dips, keep
   shaders off there (see §7).

## 7. Known caveats

- **Small Ships config parity** — generated beta and production packs manage the
  exact common config mounted by their server through packwiz. That one
  server-authoritative file updates on existing profiles; unrelated local client
  preferences remain untouched. Ship attributes already persisted in entity NBT
  may need a later measured migration; this parity change does not rewrite ships
  or choose final hull roles.
- **Distant Horizons over open ocean** — DH is a beta build. Watch for LOD artifacts,
  stutter, or corruption over open water; report it. This is the live-test gate in §4.
- **GTX 1070 FPS near Create machinery and harbors** — large contraptions and busy
  harbor scenes are the heaviest spots on the floor. **Keep shaders off in those
  areas.** The no-shader baseline is tuned to stay playable there.
- **Shaders are optional, not expected** — Iris is installed only so shaders are
  available. Support is never gated on running them; the intended experience is the
  shaders-off floor.

---

For the server install and launch procedure, see [INSTALL.md](../INSTALL.md). For the
full mod list with per-mod Side values, see [modlist.md](../modlist.md). For the
performance-baseline rationale, see [config.md](config.md) Performance baseline.
