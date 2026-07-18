# New Haven

A cozy ocean-to-plate Minecraft pack: fish the seas, explore the deep, sail real ships, cook what you catch and grow — all on a seasonal clock.

- **Minecraft:** 1.21.1
- **Loader:** NeoForge
- **Java:** 21

## Status

| Area | State |
|------|-------|
| Fishing | Ready |
| Ocean exploration | Ready |
| Cooking | Ready |
| World / seasons | Ready |
| Quest framework | Ready — needs authoring |
| Underwater traversal | Blocked on Scuba Gear port |
| Packwiz assembly | Not started |

Nothing in the mod list is locked until its workstream is closed.

## Layout

The repo has a clean seam between the shippable pack and the internal workshop.

**The modpack** (the public surface):

```
README.md   ← you are here
LICENSE     ← MIT (covers the custom mods)
mods/       ← custom mod source, each with its own README (gooddog, hearthfolk,
              tempo, foodeffects, sleepatdusk, newhaven-trees)
pack/       ← data-driven pack content: datapacks/ (shipping gameplay packs),
              config/ (FTB Quests source), worldgen/ (version-locked Still Life
              + Lithosphere zips)
docs/       ← specs/ (vision, config, quests, ports, SEA / TABLE / SURVIVAL /
              STRUCTURES, HEARTHFOLK, DOG_MOD, CLIENT_SETTINGS, RECIPE_BOOK),
              modlist.md, modlists/ (generated per-side views), INSTALL.md
```

**The workshop** (internal, never ships):

```
AGENTS.md   ← agent workflow and lane guide
server/     ← main + beta compose rigs, world data (the launch test server); the
              climate overlay is regenerated into server/datapacks/ at boot
scripts/    ← build/land tooling (build-custom-mods, gen-modlists, lane-land,
              apply-final-worldgen)
ops/        ← internal boards: STATUS, LANES, MERGE-QUEUE, NEEDS-CAPTAIN,
              RELEASE-READINESS, workstreams
archive/    ← retired reference + tooling (design catalogs, the seed scanner +
              render output, the per-mod test composes, systemd mirrors, the
              demo showcase, the item census, the closed seed-hunt scripts)
```

Transient test-server data lives under the git-ignored `.run/`. Archived test
composes and seed scripts resolve their relative mounts via
`--project-directory <repo-root>` (already wired into the scripts). Older
pre-launch scratch also lives on the `archive/pre-launch-docs` branch, removed
from main.

## Principles

- Nothing is force-ordered. Quests appear as available; dependencies are soft.
- Seasons guide, they don't gate. Season cues live in quest flavor text.
- Fishing is the year-round food source, bridging to cooking when winter farming sleeps.
- The ocean has no combat pressure by design.
