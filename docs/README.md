# Docs

The single home for New Haven documentation that is not a per-mod or per-app
README.

- [CI and deploy performance](deploy-performance.md) — verified promotion CI reuse,
  persistent Gradle caches, and beta/prod deployment timing.

- [Client-join smoke](client-join-smoke.md) — credential-free headless launch,
  exact-pack verification, and promotion identity checks.

- [Parked quests and Field Guide](parked-reference-features.md) — preserved feature
  work, release exclusion, and migration behavior for existing beta data.

- [`modlist.md`](modlist.md) — the annotated mod table (Side column = install
  side). Source for the generated views in [`client/mods-shared.md`](../client/mods-shared.md),
  [`client/mods-client.md`](../client/mods-client.md), and [`modlists/`](modlists/) —
  regenerate with `python3 scripts/gen-modlists.py` (CI runs `--check`).
- [`pack-visual-quirks.md`](pack-visual-quirks.md) — living lookup for "what is
  this?" screenshots: known visual quirks, causes, and where to look.
- [`specs/`](specs/) — design-era specs (dog mod, hearthfolk, sea, survival,
  structures, quests, vision). These are the references the mods were built
  from, not current-state documentation; where a spec and the code disagree,
  the code wins.

The mod build/deploy inventory lives in [`mods/manifest.toml`](../mods/manifest.toml),
not here.
