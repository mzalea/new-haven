# Hibernation tick-hook audit (2026-08-17)

Full-pack audit for the one risk in empty-server hibernation: mods that advance their
OWN counter on a NeoForge tick event (`ServerTickEvent`/`LevelTickEvent`), which fire
OUTSIDE `ServerLevel.tick()` and so bypass the hibernation mixin's cancel.

**Scope:** 107 jars binary-triaged; 28 decompiled; 6 custom mods from source; 0 UNCERTAIN.
Pre-cleared per the tick-graph investigation: Chunky, SereneSeasons, BetterDays.

## Core result: the pack's world clocks are SAFE
Time, seasons, crops, calendar all stay frozen during hibernation — every relevant
system reads frozen `getDayTime()`/`getGameTime()` or lives inside the cancelled
`ServerLevel.tick()`: SereneSeasons + BetterDays (dayTime-derived), tempo (crops, gated
on gameTime due), DynamicTrees seasons, catch-up, gooddog/hearthfolk beat timers
(all gate `players().isEmpty()` or gameTime-due), Storage Drawers / AppleSeed / elytra /
caelus / Supplementaries (PlayerTick — no players), Lootr/CarryOn/Ribbits (empty lists).

## Offenders (advance a counter during hibernation) — all peripheral + pre-existing
| Mod | Severity | Counter / effect | Note |
|-----|----------|------------------|------|
| create_power_loader | High | `savedChunksDiscardCountdown--` (LevelTickEvent.Pre) → releases forced chunks early | real game-state, but releasing forced chunks on an empty server is arguably correct |
| DustyDecorations | High | MCreator `workQueue` countdown (ServerTickEvent.Post) → queued seaglass-brush item drops fire in the empty world | only if a brush was used in the last ~50 ticks before the last player left |
| ExtraLib | Medium | `TaskTimer.countdown--` (ServerTickEvent.Post), generic scheduler | no pack mod registers tasks with it → empty in practice |
| Create | Low | `ServerSpeedProvider.serverTimer++`, `TrainMapSync.ticks++` (ServerTickEvent.Post) | purely cosmetic (TPS display, train map) |
| Open PAC | Low | `tickCounter++` (ServerTickEvent.Pre), command dedup | no effect with 0 players |
| Citadel, ServerCore | inert | `masterTickCount++`, `DynamicManager.count++` | advance but zero observable effect (frozen dayTime / no players) |

## Recommendation
None of these affect the stated goal (time/seasons/crops/calendar), and they are a
property of the EXISTING hibernation, not of Chunky Auto-Pause. Accept as-is for this
lane. If a hard "nothing advances" guarantee is later wanted, the only one with a real
game-state effect is **create_power_loader** — gate it with a targeted mixin into
`ChunkLoadManager.onServerWorldTick` that early-returns when `Hibernation.shouldSkip`.
The rest are cosmetic / inert / empty-in-practice and not worth per-mod mixins.
