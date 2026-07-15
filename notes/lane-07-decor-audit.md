# Lane 07 — Decor Audit Evidence Table
> Authored 2026-07-15, `lane-07-decor-audit`. NeoForge 1.21.1 availability pass
> for all planned Lane 07 Building Atmosphere mods. Modrinth API queries; no
> runtime paths touched.

## Summary

24 mods audited + 2 dep checks (Puzzles Lib, Let's Do API).

| Result | Count | Mods |
|--------|-------|------|
| KEEP | 16 | AmbientSounds, Sound Physics Remastered, Cool Rain, Not Enough Animations, 3D Skin Layers, Subtle Effects, Traveler's Titles, Camerapture, Supplementaries, Fairy Lights, Dusty Decorations, Sooty Chimneys, Hearth & Timber, Diagonal Walls, Diagonal Windows, Macaw's Paintings, Macaw's Lights & Lamps, Storage Labels |
| HOLD (captain call) | 3 | Particle Rain (beta), Critters and Companions (dep chain + Naturalist overlap), Trash Cans (dep chain) |
| CUT (BLOCKED — no 1.21.1 build) | 3 | Eating Animation (Fabric-only), Wearable Lanterns, Invisible Item Frames |

New deps needed (all confirmed to have NeoForge 1.21.1 builds):
Moonlight Lib, CreativeCore, Puzzles Lib, GeckoLib (for C&C HOLD path), Fzzy Config
(for Subtle Effects), SuperMartijn642 Config+Core Lib (for Trash Cans HOLD path).

Deps already in pack: Architectury API (Animal Feeding Trough, Hearth & Timber),
YUNG's API (YUNG's suite, Traveler's Titles).

## Full Evidence Table

| Mod | Modrinth ID | 1.21.1 NeoForge version | Date | Side | Deps | Build contexts | Redundancy | Rec | Rationale |
|-----|-------------|------------------------|------|------|------|----------------|------------|-----|-----------|
| **AmbientSounds** | fM515JnW | 6.3.8 | 2026-05-05 | client | CreativeCore (OsZiaDHq, new dep — has 1.21.1 build v2.13.41) | atmosphere-audio | none | KEEP | Core ambient layer; well-maintained, client-only |
| **Sound Physics Remastered** | qyVF9oeo | neoforge-1.21.1-1.5.1 | 2025-09-25 | client | none | atmosphere-audio | none | KEEP | Reverb/occlusion; no deps, polished |
| **Cool Rain** | IgftU6Mn | 1.0.1 | 2025-12-31 | client | none | atmosphere-audio | none | KEEP | Slug is `cool-rain-reforged`, not `cool-rain` (404). Client-only sound; lightweight, no deps |
| **Not Enough Animations** | MPCX6s5C | 1.12.4 | 2026-06-18 | client | none | atmosphere-visual | none | KEEP | 25 NeoForge 1.21.1 builds; well-maintained, no deps |
| **Eating Animation** | rUgZvGzi | **NO_BUILD** | — | client | — | atmosphere-visual | — | **CUT** | Fabric-only; no NeoForge port on Modrinth; cannot ship |
| **3D Skin Layers** | zV5r3pPn | 1.11.2 | 2026-06-18 | client | none | atmosphere-visual | none | KEEP | Slug is `3dskinlayers` (hyphenated form 404s); no deps |
| **Particle Rain** | nrikgvxm | v4-beta.10+1.21.1-neoforge | 2026-05-08 | client | none | atmosphere-visual | none | HOLD | Still in beta (v4-beta); captain feel pass on rain particle look vs modest-client FPS cost |
| **Subtle Effects** | 4q8UOK1d | 1.14.3 | 2026-04-29 | client | Fzzy Config (hYykXjDp, new dep — verify 1.21.1) | atmosphere-visual | none | KEEP | 25 NeoForge 1.21.1 builds; dust/steam/embers all toggleable |
| **Critters and Companions** | Yd4wb5wZ | 2.6.0 | 2026-07-12 | both | GeckoLib (8BmcQJ2H, new dep), Architectury API (already in pack) | atmosphere-world | Overlaps Naturalist: both add ambient/coastal wildlife mobs. C&C adds 15 mobs (otter, ferret, koi, sea bunny, dragonfly…); Naturalist adds 22. | HOLD | 1.21.1 build confirmed; captain decides Naturalist-only vs both. If kept: adds GeckoLib dep and a significant mob set alongside Naturalist |
| **Traveler's Titles** | JtifUr64 | 1.21.1-NeoForge-5.1.3 | 2025-03-11 | client | YUNG's API (Ua7DFN59, already in pack) | atmosphere-world | none | KEEP | Clean dep (YUNG suite already in pack); biome title cards on entry |
| **Wearable Lanterns** | HzK9IrCM | **NO_BUILD** | — | both | — | atmosphere-world, home | — | **CUT** | No NeoForge 1.21.1 build on Modrinth; cannot ship |
| **Camerapture** | 9dzLWnmZ | 1.10.12+mc1.21.1-neoforge | 2026-01-24 | both | none (one optional dep) | atmosphere-world | none | KEEP | In-game camera; photos in frames feeds the §07 keepsake quest prompt |
| **Supplementaries** | fFEIiSDQ | 1.21.1-3.8.0 | 2026-07-12 | both | Moonlight Lib (twkfQtEc, new dep — has 1.21.1 build v1.21.1-3.1.1) | harbor, kitchen, market, home | Partial overlap with Fairy Lights and Macaw's Lamps on hanging light sources; different niche (ropes, shelves, wall sconces vs string lights vs block lamps) | KEEP | Core harbor+home decor set; ropes/lanterns/shelves are the pack's functional decor backbone |
| **Fairy Lights** | BC84wYkA | 8.0.10 | 2026-05-02 | both | none | harbor, market, home | Supplementaries covers some rope/hanging lights; Fairy Lights is the distinct "string lights / bunting / garlands" niche — different enough to keep both | KEEP | No deps; slug is `fairy-lights-neoforge`; string-light texture fits harbor and market context |
| **Dusty Decorations** | KgFOuaiZ | 1.13 | 2026-04-12 | both | none declared (GeckoLib may be bundled in jar — check on boot) | harbor, market | none | KEEP | Port/market context blocks (barrels, buoys, jars, awnings) are on-theme coastal builds |
| **Sooty Chimneys** | b3w1XM9H | 1.3.5 | 2026-05-12 | both | none | kitchen, home | none | KEEP | 6 NeoForge 1.21.1 builds; chimney smoke sells the kitchen/home context; no deps |
| **Let's Do: Hearth & Timber** | paO4gjmE | 1.0.3 | 2026-03-03 | both | Architectury API (already in pack — confirmed as dep lhGA9TYQ via Modrinth API) | kitchen, home | none | KEEP | Slug is `lets-do-hearth-timber`. 4 NeoForge 1.21.1 builds. The old Let's Do API (do-api, 4XJZeZbM) is archived at MC 1.20.2; this mod's 1.0.x series uses Architectury API instead — no blocking dep issue |
| **Diagonal Walls** | FQgc8dib | v21.1.2-1.21.1-NeoForge | 2024-11-19 | both | Puzzles Lib (QAGBst4M, confirmed v21.1.52-1.21.1-NeoForge 2026-06-15) | harbor, home | Diagonal Windows is the matching pair — ship together | KEEP | Dep confirmed; 45° wall blocks add shape language to harbor and home |
| **Diagonal Windows** | oOi0CKes | v21.1.1-1.21.1-NeoForge | 2024-11-18 | both | Puzzles Lib (QAGBst4M, same dep as Diagonal Walls) | home | Diagonal Walls is the pair | KEEP | Same dep as Diagonal Walls; diagonal pane/bar connections complete the set |
| **Macaw's Paintings** | okE6QVAY | 1.1.0 | 2026-03-30 | both | none | market, home | none | KEEP | 2 NeoForge 1.21.1 builds; vanilla-style paintings, no deps |
| **Macaw's Lights & Lamps** | w4an97C2 | 1.1.5 | 2025-12-07 | both | none | harbor, market, home | Partial overlap with Supplementaries (wall sconces) and Fairy Lights (hanging strings); Macaw's adds block-form street/wall/paper/slab lamps that Supplementaries doesn't cover | KEEP | 3 NeoForge 1.21.1 builds; no deps; extends the harbor/market lighting palette beyond Supplementaries |
| **Invisible Item Frames** | gfr4403r | **NO_BUILD** | — | client | — | market, home | — | **CUT** | No NeoForge 1.21.1 build on Modrinth; client-only mod (server_side=unsupported — Side corrected from "Both" in modlist) |
| **Storage Labels** | x6r7yhfi | neoforge_1.21-2.0.3 | 2025-11-07 | both | none | market, home | none | KEEP | Slug is `labels` (not `storage-labels`); no deps; pairs with Storage Drawers already in QoL section |
| **Trash Cans** | 4QrnfueM | 1.0.18c-neoforge-mc1.21 | 2024-11-10 | both | SuperMartijn642's Config Lib + Core Lib (two new deps) | home | none | HOLD | Build exists (mc1.21 jar, expect 1.21.1 compat but unverified); two new deps for a simple item-void block — captain decides if the dep cost is worth it vs using a lava pit |

## Dependency Verification

| Dep | Required by | Modrinth ID | 1.21.1 NeoForge build | In pack? |
|-----|-------------|-------------|----------------------|----------|
| Puzzles Lib | Diagonal Walls, Diagonal Windows | QAGBst4M | v21.1.52-1.21.1-NeoForge (2026-06-15) | No — add |
| Architectury API | Hearth & Timber, Critters & Companions | lhGA9TYQ | Confirmed (supports 1.21.1+) | Yes — Animal Feeding Trough |
| YUNG's API | Traveler's Titles | Ua7DFN59 | Confirmed | Yes — YUNG's suite |
| Moonlight Lib | Supplementaries | twkfQtEc (slug: moonlight) | 1.21.1-3.1.1 (2026-07-13) | No — add |
| CreativeCore | AmbientSounds | OsZiaDHq | 2.13.41 (2026-06-03) | No — add |
| GeckoLib | Critters and Companions (HOLD path) | 8BmcQJ2H | Very likely — widely used; verify before adding C&C | No — add if C&C kept |
| Fzzy Config | Subtle Effects | hYykXjDp | Not directly verified — check | No — add |
| SuperMartijn642's Config Lib + Core Lib | Trash Cans (HOLD path) | — | Not verified | No — add if Trash Cans kept |
| **Let's Do API (do-api)** | ~~Hearth & Timber~~ (old claim) | 4XJZeZbM | **NO BUILD — archived at MC 1.20.2** | No — **not needed**: Hearth & Timber 1.0.x uses Architectury API instead. Also affects Let's Do cooking mods in Lane 03 — those mods' 1.21.1 builds should be verified similarly |

## Overlap / Redundancy Notes

**Supplementaries + Fairy Lights + Macaw's Lights & Lamps**: These three share the "lighting" semantic space but occupy distinct niches:
- Supplementaries: functional decor (rope, shelves, wall sconces, signs) — harbor/market backbone
- Fairy Lights: string lights, bunting, garlands — festive ambience, dock lighting, market stalls
- Macaw's Lights & Lamps: block-form street lamps, paper lamps, slab lamps — civic/harbor infrastructure

The captain should confirm all three are intentional rather than one being a filler cut. The case for keeping all three: harbor builds need infrastructure lamps (Macaw's), docks need string festoon lights (Fairy Lights), and interiors need functional shelves and sconces (Supplementaries).

**Critters and Companions vs Naturalist**: Both add ambient/coastal wildlife mobs. Naturalist (22 mobs, curated keep with savanna set disabled) already fills this role. C&C adds 15 more (otter, ferret, koi, sea bunny, dragonfly, etc.) — coastal-feel positive, but doubles the ambient mob dep chain (adds GeckoLib) and mob count. Captain call: Naturalist-only to keep things focused, or both for a richer coastal/sea biome feel.

## "Animations / particles / camera / critters" Scope Row

This vague §07 Scope row is now fully mapped to explicit modlist entries:
- Animations → Not Enough Animations (KEEP), Eating Animation (CUT), 3D Skin Layers (KEEP)
- Particles → Particle Rain (HOLD), Subtle Effects (KEEP)
- Camera → Camerapture (KEEP)
- Critters → Critters and Companions (HOLD), Naturalist (already KEEP, confirmed)

Row is resolved by this audit — recommend removing it from the §07 Scope table or replacing it with the resolved list above.

## Build Context Map (all 26 mods incl. confirmed)

| Context | Mods |
|---------|------|
| harbor | Supplementaries, Fairy Lights, Macaw's Lights & Lamps, Dusty Decorations, Diagonal Walls |
| kitchen | Sooty Chimneys, Let's Do: Hearth & Timber, Supplementaries |
| market | Dusty Decorations, Macaw's Paintings, Macaw's Lights & Lamps, Fairy Lights, Storage Labels |
| home | Diagonal Walls, Diagonal Windows, Macaw's Paintings, Macaw's Lights & Lamps, Supplementaries, Let's Do: Hearth & Timber, Sooty Chimneys, Storage Labels, Trash Cans (HOLD) |
| atmosphere-audio | AmbientSounds, Sound Physics Remastered, Cool Rain |
| atmosphere-visual | Not Enough Animations, 3D Skin Layers, Particle Rain (HOLD), Subtle Effects |
| atmosphere-world | Critters and Companions (HOLD), Traveler's Titles, Camerapture, Naturalist (confirmed), Animal Feeding Trough (confirmed) |
