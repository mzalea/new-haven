# New Haven

> Edit changelog: Agents making substantive edits should add a timestamped note here.
> 2026-07-05: Added root cleanup notes and moved long side-track references under `notes/`.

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

```
README.md   ← you are here
AGENTS.md   ← agent workflow and lane-chat guide
mods/       ← custom mod source (gooddog, hearthfolk, tempo, foodeffects,
              sleepatdusk, newhaven-trees)
server/     ← main + beta compose rigs, world data, worldgen datapacks
pack/       ← data-driven pack content: datapacks/ (shipping gameplay packs)
              + config/ (FTB Quests source)
docs/       ← ops boards (STATUS, LANES, MERGE-QUEUE, NEEDS-CAPTAIN,
              RELEASE-READINESS, workstreams, INSTALL, modlist), specs/
              (vision, config, quests, ports, SEA / TABLE / SURVIVAL /
              STRUCTURES, HEARTHFOLK, DOG_MOD, CLIENT_SETTINGS, RECIPE_BOOK),
              and modlists/ (generated per-side views)
scripts/    ← build, land, seed-review, and RCON-harness tooling
archive/    ← reference + retired tooling, out of the working root: design
              catalogs, the seed scanner + render output, the per-mod test
              composes, the systemd unit mirrors, the demo showcase, and the
              pack item census
```

Transient test-server data lives under the git-ignored `.run/`.

The `archive/` folder holds retired reference material and dev harnesses — still
browsable, just off the root. Test composes and seed scripts there resolve their
relative mounts via `--project-directory <repo-root>` (already wired into the
scripts). Older pre-launch scratch (old chats) also lives on the
`archive/pre-launch-docs` branch, removed from main.

## Principles

- Nothing is force-ordered. Quests appear as available; dependencies are soft.
- Seasons guide, they don't gate. Season cues live in quest flavor text.
- Fishing is the year-round food source, bridging to cooking when winter farming sleeps.
- The ocean has no combat pressure by design.
