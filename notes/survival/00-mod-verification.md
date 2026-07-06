# Lane 11 Candidate Mod Verification (triage pass)

> 2026-07-06: Quick existence/availability check against Modrinth (API + web). Not a
> deep review; sides come from Modrinth metadata (`server`/`client` required =
> both-sided install).

| Mod | Exists | NeoForge 1.21.1 | Sides | Notes |
|-----|--------|-----------------|-------|-------|
| "Stamina" (ambiguous) | Yes — several | Yes | varies | Likely candidates: **Simple Stamina** (neoforge 1.21.1, both-sided, but ~124 downloads — brand new, June 2026), **Stamina For Tweakers** (neoforge 1.21.1, both-sided, "painfully configurable", updated Mar 2026). Note: **Paragliders** bundles a BotW-style stamina wheel — one mod could cover both stamina and glider slots. |
| Better Respawn | Yes (henkelmax) | Yes — `1.21.1-2.0.6` (Aug 2024) | Server-only | Well-maintained project (repo updated Jun 2026, ships up to 1.21.10). Server-side keeps client pack clean. |
| Natural Charcoal | Yes | Yes — `1.21.1-1.0` single Fabric/Forge/Neo jar (Feb 2025) | Server-only | Tiny single-purpose mod (burned logs drop charcoal). Low risk, low maintenance surface. |
| Natural Regrowth | Only as an addon | Yes, but | Both | The only match is **Natural Regrowth for ProtoManly's Weather** — hard dependency on ProtoManly's Weather (destructive storms/tornadoes). Actively updated (Jul 2026) but drags a whole weather-destruction system into the pack; almost certainly wrong fit next to Dynamic Trees. |
| 3D Muskets | Yes — but it's a **resource pack** | n/a (pack) | Client | 3D models for ewewukek's **Musket Mod**. Musket Mod itself has a NeoForge 1.21.1 build, both-sided, last updated Oct 2024 (stale-ish but functional). |
| Gliders | Yes (literal mod name) | Yes — `1.1.8+neoforge` for 1.21.1 | Both | Popular (~1.2M downloads), updated Dec 2025. Alternatives: **Hang Glider** (Fuzss, needs Puzzles Lib, updated Jun 2026) and **Paragliders** (updated Jun 2026, includes stamina). All three have NeoForge 1.21.1 builds. |
| Ancient Manuscripts | Yes | **No** — caps at 1.20.1 (Forge/NeoForge), last release ~2023 | Both | Appears abandoned. No 1.21.x build on Modrinth or CurseForge. |
| Sweety's Archaeology | Yes | Yes — 1.0.9b (Aug 2025) | Both | Forge/NeoForge only; updated Dec 2025. Optional Excalibur resource-pack support exists. Looks alive. |
| Epic Fight | Yes | Yes | Both | Actively maintained (May 2026). Big both-sided combat overhaul — every client must install it; conflicts with the "opt-in mode" hope unless its config truly allows vanilla-default combat. |
| Better Days | Yes (`betterdays`) | Yes — `1.21.1-3.3.6.3` (Apr 2026) | Both | Actively maintained; Fabric/Forge/NeoForge. Verify Serene Seasons interaction per spec §5.1. |

## Likely dead on arrival

- **Ancient Manuscripts** — no 1.21.x build anywhere, last touched ~1.20.1 era. Cut
  unless a fork surfaces; Easy Magic already covers the friction.
- **Natural Regrowth** — the standalone mod imagined in the spec doesn't exist; the
  real project is an addon requiring ProtoManly's Weather (destructive storms).
  Wrong dependency profile for a Dynamic Trees pack.
- **3D Muskets as a "mod"** — it's a client resource pack; the actual decision is
  about **Musket Mod** (exists for NeoForge 1.21.1 but hasn't updated since Oct 2024).

## Open questions for the real review

- Which stamina mod: Simple Stamina is tiny/unproven; Stamina For Tweakers is
  configurable; Paragliders would merge the stamina and glider decisions.
- Which glider: Gliders vs Hang Glider vs Paragliders — all viable on NeoForge 1.21.1.
- Epic Fight: confirm it can ship with vanilla-feel defaults before any test install.
