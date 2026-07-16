# Lane 11 — Grave mod swap: GraveStone vs Corail Tombstone

**Date:** 2026-07-16
**Lane:** lane-11-grave-mod-swap (--docs-only)
**Resolves:** modlist.md unresolved OR "GraveStone (henkelmax) or Corail Tombstone";
SURVIVAL_SPEC §5.4 death-recovery mod choice.

## Decision

**GraveStone (henkelmax)** — Modrinth `gravestone-mod`, project ID **RYtXKJPr**.
Pin **`neoforge-1.21.1-1.0.37`**, file `gravestone-neoforge-1.21.1-1.0.37.jar`
(published 2026-05-08). Side = **Both**.

Corail Tombstone is **not viable on the Modrinth path** — see evidence below. The
choice is not close: only GraveStone has a verifiable, current NeoForge 1.21.1
functional build.

## Modrinth verification

Queried `GET /v2/project/{id}/version?loaders=["neoforge"]&game_versions=["1.21.1"]`.

Note: the project IDs in the lane brief were stale. The brief's GraveStone ID
`IuGnpdBj` and Corail ID `JM8Nrmnt` both return **HTTP 404**. Resolved the real
projects by slug/search instead.

### GraveStone (henkelmax) — RYtXKJPr

- **11** NeoForge 1.21.1 builds returned — actively maintained.
- Newest: **`neoforge-1.21.1-1.0.37`** / `gravestone-neoforge-1.21.1-1.0.37.jar` / 2026-05-08.
  Download: `https://cdn.modrinth.com/data/RYtXKJPr/versions/Y29z3Y9Y/gravestone-neoforge-1.21.1-1.0.37.jar`
- Loaders: `forge`, `neoforge`. Sides: **client required, server required → Both**.
- Owner: `henkelmax` (source: github.com/henkelmax/gravestone).
- Dependencies: one **optional** dep — Jade (`nvQzSEkH`). Optional, and Jade is
  already a pack candidate → **no new hard dep introduced**.
- License: **All-Rights-Reserved** (`LicenseRef-All-Rights-Reserved`).

### Corail Tombstone — not on Modrinth (functional)

- Brief's project ID `JM8Nrmnt` → **404**. Slugs `corail-tombstone`,
  `corailtombstone`, `tombstone` → all **404**.
- The only Modrinth hit for "corail tombstone" is **Corail Tombstone Redrawn**
  (`corail_tombstone_redrawn` / `jIcu9tfC`), and it is **not the mod**: loaders =
  `['minecraft']` (a resource/data pack, not a NeoForge mod), sides = **client
  required, server unsupported**. It is a cosmetic repaint, not the grave logic.
- The functional Corail Tombstone (by Corail31) is **CurseForge-only**. It is not
  distributed on Modrinth, so it cannot be verified or pinned through the
  Modrinth path the pack manifest and INSTALL.md §3 use, and a grave-recovery
  mechanic must run **server-side** (Redrawn is `server: unsupported`).

## Feature-bar comparison

Feature bar (brief + SURVIVAL_SPEC §5.4): grave at death point; recoverable when
drowning (float-to-surface **or equivalent**); owner-only protection; generous or
no expiry (drop-on-expiry acceptable fallback).

| Criterion | GraveStone (henkelmax) 1.0.37 | Corail Tombstone |
|-----------|-------------------------------|------------------|
| Grave at death point | **Yes.** Grave placed at death position; dies-in-block → next empty space above; void death → lowest placeable block in world | Not evaluable (no Modrinth NeoForge 1.21.1 build) |
| Recoverable when drowning | **Equivalent, not float.** No float-to-surface mechanic. Grave places at the death point underwater (water is a replaceable block) and is recoverable by diving; paired with the locked Xaero death waypoint this satisfies the "or equivalent — recoverable when drowning" clause. **Diveability is the captain live-verify already scheduled in SURVIVAL_SPEC §5.4** | — |
| Owner-only protection | **Yes, config.** "If only the owners of the grave should be able to break it" — enable in server config | — |
| Expiry policy | **No expiry** (best case, exceeds bar). Graves persist until broken; `/restore <player> <death_id> <replace\|add>` admin recovery backstop | — |
| Config surface | **Server config** (text color, skull render, obituary, replaceable blocks, owner-only, ghost spawn, sneak-break, slot-sorting) | — |
| Side | **Both** (client + server required) | Redrawn fork is client-only |
| Dep chain | **No new hard deps** (optional Jade only) | — |
| License / redistribution | **All-Rights-Reserved** — jar **cannot be bundled**; user downloads from Modrinth (fits the pack's download-list model; note for INSTALL.md §3) | — |

## Config notes for the pack (INSTALL.md §5 / config.md)

GraveStone `gravestone-server.toml` (or common config) settings to match the bar:

- **Owner-only:** enable "only owners can break the grave" (not on by default).
- **Expiry:** leave at default — graves do not expire; no drop-on-expiry needed.
- **Obituary:** keep enabled (gives coords + death list); optionally enable
  auto-removal after recovery to avoid inventory clutter.
- **Replaceable blocks:** confirm water is in the replaceable set so undersea
  deaths place a grave rather than dropping items (default behavior; verify).
- Jade is optional; grave tooltip works with or without it.

## Redistribution / packaging note

GraveStone is All-Rights-Reserved, so the jar is **not redistributable** — Lane 10
INSTALL.md §3 must list it as a **user download** (Modrinth link
`https://modrinth.com/mod/gravestone-mod`, file `gravestone-neoforge-1.21.1-1.0.37.jar`),
not a bundled jar. This matches the pack's existing download-list assembly.

## NEEDS-CAPTAIN

- **Float-to-surface is not a GraveStone feature.** Recovery-when-drowning is met
  by grave-at-death-point + diveability + Xaero waypoint (the "or equivalent"
  clause). The undersea diveability check is already the captain live-verify in
  SURVIVAL_SPEC §5.4 — no new escalation, just flagging the substitution
  explicitly so it is confirmed in the play-pass, not assumed.
- If the captain specifically wants a **literal float-to-surface** grave, that
  requires Corail Tombstone (CurseForge-only, non-Modrinth path) or another mod —
  a separate call. Standing brief guidance recommends GraveStone when viable; it is.
