# New Haven Agent Guide

Project-specific instructions for agents working in this repo. These override the
ship globals (`~/.ship/agents.md`) where they conflict.

New Haven is a cozy ocean-to-plate Minecraft pack: fish the seas, explore the
deep, sail real ships, cook what you catch and grow, all on a seasonal clock.
Preserve that shape.

- **Minecraft:** 1.21.1 · **Loader:** NeoForge 21.1.235 · **Java:** 21 — all locked.

## Layout

The repo is the shippable pack, split into two doors plus the source it's built from:

- `mods/` — custom mod source (gooddog, hearthfolk, tempo, sleepatdusk,
  newhaven-trees). Each is MIT, has its own README, builds with `./gradlew jar`.
- `pack/` — data-driven pack: `datapacks/` (shipping gameplay), `config/`
  (FTB Quests source), `worldgen/` (version-locked Still Life + Lithosphere zips).
- `server/` — the run rig (`compose.yml`).
- `client/` — the install manifest (mod lists + client settings).
- `wiki/` — player/pack docs, placeholder for now.

The internal workshop — planning boards, design specs (SEA/TABLE/SURVIVAL/
STRUCTURES/HEARTHFOLK/DOG_MOD/CLIENT_SETTINGS/RECIPE_BOOK), the modlist index,
build/land tooling, and retired experiments — lives **outside this repo** in
`~/projects/new-haven-archive/` and in git history. Read it there when you need
design rationale; do not recreate it in-repo.

## Working principles

- Cull before you cram. This is not a kitchen-sink pack.
- Seasons guide, they do not hard-gate.
- The sea is the heart. Fishing should remain useful year-round.
- The ocean's combat pressure is minimal by design — rare apex predators (sharks) aside, no ambient hostile pressure.
- Create is cozy settlement infrastructure, not a tech-grind destination.
- Prefer keep / cut / defer decisions over vague commentary.
- Launch-safe over perfect: if a change threatens the launch window, prefer
  **Deferred** unless it is core to the ocean-to-plate loop.

## Change discipline

- Land through the project's gated path — never commit to `main` by hand.
- Do not edit `.env` files. Flag needed changes for the human.
- Do not commit runtime data, secrets, server worlds, caches, logs, or generated
  BlueMap/render output. The `.gitignore` covers the known cases.
- When a decision is recorded, propagate it: grep the repo for the old wording,
  fix every hit, re-grep to verify zero. Name exact settings, never paraphrases.
- Keep changes small and easy to review; prefer editing existing files over
  adding new structure.
