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
README.md      ← you are here
AGENTS.md      ← agent workflow and lane-chat guide
LANES.md       ← lane/container map for overlapping agent work
modlist.md     ← mod index (docs/modlists/ = generated per-side views)
workstreams.md ← launch lanes for resolving keep / cut / defer decisions
docs/specs/    ← design specs (vision, config, quests, ports, SEA / TABLE /
                 SURVIVAL / STRUCTURES, HEARTHFOLK, DOG_MOD, CLIENT_SETTINGS,
                 RECIPE_BOOK)
scanner/README.md ← public seed scanner / cycler overview
notes/          ← detailed references and archived side-track plans
```

Retired pre-launch docs (old chats, scratch) live on the
`archive/pre-launch-docs` branch, removed from main.

## Principles

- Nothing is force-ordered. Quests appear as available; dependencies are soft.
- Seasons guide, they don't gate. Season cues live in quest flavor text.
- Fishing is the year-round food source, bridging to cooking when winter farming sleeps.
- The ocean has no combat pressure by design.
