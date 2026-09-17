# Quests and Field Guide: separate feature work

Quests and the Patchouli Field Guide are out of the current release, including
beta. They can be developed and reviewed independently before being proposed again.

## Where the work is preserved

`feature/quests-and-field-guide` points at the pre-removal snapshot:
`fac7467d6dc9cbd2680a1087e84e06e9c706f2b3`.

That snapshot retains quest definitions, server-firsts/onboarding Java integration,
the Field Guide book and recipe, build wiring, and their tests. It is a preservation
branch, not a deploy target or a claim that those features are ready. Restore only
the intended feature changes onto a fresh branch when resuming; do not merge the
whole historical snapshot as a new release.

## What the release removes

- FTB Quests, Library, Teams, and Patchouli from both server definitions and client
  pack generation.
- Quest config-copy mounts and deployment synchronization.
- Quest-firsts/onboarding handlers, payloads, mixins, build dependencies, and book
  resources from Core. Chat/help, calendar presentation, rest, and rail support
  remain independent features.
- The Field Guide recipe datapack from source and both deployment definitions.

## Existing beta data

Removing a mount does not remove content previously copied into the world. During
the next full handoff, after Minecraft is stopped, `park-reference-content.py`
moves only these retired inputs into the channel data directory's
`.newhaven-parked/reference-content/handoff-*/` archive:

- `config/ftbquests/quests/` definitions;
- `world/datapacks/newhaven_field_guide/`, including stale pre-jar book files;
- FTB Quests/Library/Teams and Patchouli jars still in `mods/`.

The migration does not edit player inventories, `world/ftbquests`, `world/ftbteams`,
or `world/data/newhaven_quest_firsts.dat`. Those saved records remain available for
future feature work. Removing a mod still means its items are unavailable in the
running pack; preserving save files is not a promise that old book items continue
to work. Prior archives are never overwritten, and an already-clean runtime is a
no-op. Migration errors fail the handoff rather than silently starting mixed state.

The archive is retained locally; it is not automatically included in the existing
world/mods/config backup selection. Include it explicitly in any later archive or
restore plan that needs these retired inputs.

This change is prepared for review. It does not itself restart beta or production.
Merging to main runs beta delivery; production still requires its separate release
decision. Quest/guide acceptance is no longer a prerequisite for this release once
their exclusion and migration have been verified.
