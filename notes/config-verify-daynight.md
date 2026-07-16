# Day/Night + Season Config Verify — Lane 10 Server Packaging

**Question this answers:** with the tuned time config applied, does the pack boot
clean and behave — 25-min day / 5-min night, unskippable night, Serene Seasons
still counting one day per stretched cycle?

- **Toolchain:** MC 1.21.1 / NeoForge 21.1.235 (matches `compose.pack-boot.yml`).
- **Set:** the 111-jar confirmed-core pack (`notes/pack-boot-smoke.md`), reassembled
  into `server/pack/` (gitignored, throwaway).
- **Config pre-seeded** into `server/pack/data/config/` before first boot (copied
  from the known-good generated configs, then edited) so one boot runs with the
  target values already live.
- **Compose:** `server/compose.pack-boot.yml`, ports host game **26100** / RCON **26110**.
- **Date:** 2026-07-12.

> Decision note: this lane sets **night = 5 min** (down from the earlier 25/10). A
> short night is more pleasant now that it is *unskippable*. Day stays 25. The
> `SEASON`-mode ban and the 25-min day are not re-litigated.

---

## 1. Config applied (the shipped values)

### `config/betterdays-common.toml` `[time]`
| Key | Shipped | Default | Why |
|-----|---------|---------|-----|
| `speedMethod` | `"MINUTES"` | `"RATIO"` | use the real-minute levers; **never** `"SEASON"` (Serene Seasons conflict) |
| `daySpeedMinutes` | `25.0` | `10.0` | 25-min day |
| `nightSpeedMinutes` | `5.0` | `10.0` | 5-min night |
| `enableSleepFeature` | `false` | `true` | hand sleep to No Night Skip; with `true`, `sleepSpeedMax = 110` fast-forwards a lone sleeping player through the night — the exact skip we're preventing |

### `config/sereneseasons/seasons.toml`
| Key | Shipped | Why |
|-----|---------|-----|
| `progress_season_while_offline` | `false` | brief / config.md — no offline drift |
| `day_duration` | `24000` (unchanged) | one MC day = 24000 dayTime ticks; the season clock counts dayTime deltas, so a re-timed 25/5 cycle (still 24000 ticks) is exactly one season-day |
| `sub_season_duration` | `8` (unchanged) | 3 × 8 = 24-day seasons (TABLE_SPEC) |

**Unskippable night is owned by No Night Skip** (zero-config). Do not ALSO ship a
hardcoded gamerule — the mod already sets it (see §2.3).

---

## 2. RCON verification (single clean boot, config already live)

Server reached `Done (22.140s)!`, RCON answered, container `healthy`. Runtime
config re-read from the container confirmed the four Better Days keys and the two
Serene Seasons keys above are the live values (itzg did not regenerate over them).

### 2.1 `time set` behaves
`time set 6000` → `Set the time to 6000`; `time query daytime` tracks and advances.
Standard vanilla time control is intact under Better Days.

### 2.2 Day/night runs at 25/5 — measured, not assumed
`doDaylightCycle true`, then sampled `time query daytime` over a 40 s wall-clock
window in each phase:

| Phase | dayTime delta / 40.0 s | Measured rate | Vanilla | Implied phase length |
|-------|------------------------|---------------|---------|----------------------|
| **Day** (set 4000) | 4017 → 4337 | **7.99 ticks/s** | 20 t/s | 12000 ticks ÷ 8.0 = **25.0 min** |
| **Night** (set 15000) | 15082 → 16684 | **39.99 ticks/s** | 20 t/s | 12000 ticks ÷ 40 = **5.0 min** |

Both land on the model to within measurement noise: Better Days stretches the
bright half (0–12000) to 25 real min and compresses the dark half (12000–24000) to
5 real min. **Full cycle = 30.0 real min.** Vanilla would be 20 t/s in both = 10/10.
→ **PASS.** MINUTES mode + 25/5 confirmed live.

### 2.3 Night is unskippable — and which lever owns it
On the fresh world, `gamerule playersSleepingPercentage` reads **`101`** (vanilla
default is 100; 101 = more than 100 % of players must sleep = impossible to skip).
No datapack or manual command set it. **No Night Skip owns it:** its classes
reference `GameRules$IntegerValue` / `GameRules$Key`, i.e. it enforces
`playersSleepingPercentage = 101` at runtime. So the "No Night Skip vs the vanilla
`gamerule playersSleepingPercentage 101` lever" question resolves to: **they are the
same lever.** No Night Skip is authoritative and *is* that gamerule.
- **Do NOT also ship a hardcoded `playersSleepingPercentage 101`** in a datapack —
  redundant with the mod, and a hardcoded value would be what fights the mod if the
  mod's value ever changes. The gamerule is the fallback *only if No Night Skip is
  removed* (then `101` replicates it exactly).
- Better Days' own sleep path is off (`enableSleepFeature = false`) and its
  `ratioPlayersForSleep = 0.0`, so it does not contribute a competing skip.
→ **PASS** at the config/gamerule level. The player-facing "sleep heals + sets spawn
+ clears phantoms but time does not jump" is vanilla sleep behavior with the skip
suppressed; a live player is needed to *see* it — see the feel checklist (§4).

### 2.4 Serene Seasons advances by day
`gamerule doSeasonCycle` reads **`true`** — the season clock is engine-driven off
the world day clock. Combined with `day_duration = 24000` and the measured full
cycle = 24000 dayTime ticks, **one stretched 25/5 cycle = exactly one season-day**;
the 25-min day does not distort the 24-day season length. → **PASS (structural).**
- Caveat: Serene Seasons' `/sereneseasons` season get/set command did not resolve
  over RCON in this build (the root literal returned "unknown", though
  `SeasonCommands` / `CommandGetSeason` classes are present). Live season *readout*
  and the biome color/temperature check fold into the captain feel pass (§4), which
  needs a client session regardless.

---

## 3. Boot health

Clean boot, no `ModLoadingException` / missing-dep / crash — same profile as
`notes/pack-boot-smoke.md` (the benign 303-line Create-addon loot-table noise is
unchanged and unrelated to this config). The time/season config changed no load
behavior. Hearthfolk day-reconcile contract (brief §Cross-system): the daylight
cycle stays ON (re-rated, not frozen), so day-count still advances once per 30-min
cycle — the economy-freeze failure mode (doDaylightCycle off) does not apply here.

**Reproduce:**
```
cd server
# (reassemble server/pack/mods = data/mods 109 jars + gooddog + hearthfolk, and
#  pre-seed server/pack/data/config/{betterdays-common.toml,sereneseasons/seasons.toml}
#  with the §1 values)
docker compose -f compose.pack-boot.yml up -d
docker exec new-haven-pack-boot rcon-cli --port 25575 --password packboot "time set 4000"
# sample: time query daytime over 40s in day (~8 t/s) and night (set 15000, ~40 t/s)
docker exec new-haven-pack-boot rcon-cli --port 25575 --password packboot "gamerule playersSleepingPercentage"  # -> 101
docker exec new-haven-pack-boot rcon-cli --port 25575 --password packboot "gamerule doSeasonCycle"              # -> true
docker compose -f compose.pack-boot.yml down
```

---

## 4. Captain feel checklist (hands-on — a headless server cannot judge these)

Load the pack on a client against the tuned server and check:

1. **Does a 5-min night feel right?** Short enough to not drag, long enough that
   torches/shelter/lanterns still matter? (Tune `nightSpeedMinutes` first if not —
   SURVIVAL_SPEC §5.1 "tune night length first".)
2. **Is the unskippable night pleasant, not a punishment?** Sleep in a bed at night:
   confirm you **heal to full**, your **spawn point sets**, **phantoms clear**, and
   **time does NOT jump to morning** — you wake (or stay) and the 5 min plays out.
3. **Does a 25-min day give a satisfying work session?** Sail out / fish / return
   loop fits before dark without feeling frantic; a build session feels generous.
4. **Serene Seasons reads correctly:** over a few in-game days the season advances
   about one per full cycle; foliage/grass/temperature colors match the season on
   the Still Life biomes. If biome temp/color reads wrong, that is the **Still Life
   season-mapping pass** (config.md §Biomes & seasons / "§41" dependency), *not* the
   time config.
5. **Client-side day length:** modless-ish clients get the correct sky pace (Better
   Days ships client-side too); confirm no stutter/desync on a real client.
6. **Hearthfolk villages** still reconcile once per day at 25/5 (don't assume —
   watch a village tick a day over ~30 real min).
