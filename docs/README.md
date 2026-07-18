# docs/

Reference documentation, split out of the repo root so `ls` at root shows only
active operational boards.

- `specs/` — the design specs: `SEA_SPEC.md`, `TABLE_SPEC.md`,
  `SURVIVAL_SPEC.md`, `STRUCTURES_SPEC.md`, `HEARTHFOLK_SPEC.md` (formerly
  VILLAGE_MOD_IDEA.md), `DOG_MOD_SPEC.md`, `CLIENT_SETTINGS.md`,
  `RECIPE_BOOK.md`, plus `config.md` (tuning directives), `vision.md` (north
  star), `quests.md`, `ports.md`.
- `modlists/` — generated shared/server-only/client-only views of
  `/modlist.md` (see `modlists/README.md`; regen via
  `scripts/gen-modlists.py`).

Active ops boards stay at root: README, AGENTS, INSTALL, STATUS, MERGE-QUEUE,
LANES, NEEDS-CAPTAIN, RELEASE-READINESS, workstreams, modlist.

Retired docs live on the `archive/pre-launch-docs` branch, removed from main.
