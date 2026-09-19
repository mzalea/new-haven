# Docs

The home for New Haven documentation that is not a per-mod or per-app README.
Grouped by how current each doc is, so you can tell live from frozen at a glance.

## Operate — live, kept current

- [`delivery.md`](delivery.md) — **start here.** How we ship: stages, handoff, what
  "done" proves.
- [`delivery-operations.md`](delivery-operations.md) — commands, diagnostics, and
  recovery for the live pipeline.
- [`STATUS.md`](STATUS.md) — the current in-flight board (what's being worked right now).
- [`delivery-investigation-plan.md`](delivery-investigation-plan.md) — live register of
  open engineering questions.
- [`client-join-smoke.md`](client-join-smoke.md) — credential-free headless launch,
  exact-pack verification, and promotion identity checks.
- [`hot-reload.md`](hot-reload.md) — dev-only live method-body hot-swap.
- [`deploy-performance.md`](deploy-performance.md) — measured deploy-time notes, verified
  promotion CI reuse, and persistent Gradle caches.

## Reference — pack & mods

- [`modlist.md`](modlist.md) — the annotated mod table (Side column = install side).
  Source for the generated views in [`client/mods-shared.md`](../client/mods-shared.md),
  [`client/mods-client.md`](../client/mods-client.md), and [`modlists/`](modlists/) —
  regenerate with `python3 scripts/gen-modlists.py` (CI runs `--check`).
- [`pack-visual-quirks.md`](pack-visual-quirks.md) — living "what is this?" lookup:
  known visual quirks, causes, and where to look.
- [`parked-reference-features.md`](parked-reference-features.md) — preserved feature work
  (quests, Field Guide), release exclusion, and migration behavior for existing beta data.

## Design references — frozen

- [`specs/`](specs/) — design-era specs (dog mod, hearthfolk, sea, survival, structures,
  quests, vision, client settings). These are the references the mods were built from,
  **not** current-state documentation; where a spec and the code disagree, the code wins.
  (Player-facing client settings live in [`client/settings.md`](../client/settings.md).)

## History — dated snapshots

- [`history/`](history/) — dated, point-in-time records kept for provenance. **Not** live
  status; query the running system before acting on them.

---

The mod build/deploy inventory lives in [`mods/manifest.toml`](../mods/manifest.toml),
not here.
