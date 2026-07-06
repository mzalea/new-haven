# Day-Length Lever — spike brief (SURVIVAL_SPEC §5.1)

**Recommendation: Better Days, `speedMethod = MINUTES`, day = 25 real min, night = 10 real min. No Serene Seasons config change needed.**

## 1. How Better Days works server-side

Better Days (Hourglass lineage) slows the server's `dayTime` advancement itself — real time, weather,
mob AI, and season clocks tick normally; only the sun moves slower. Config lives in the **server**
config (`betterdays-server.toml`): `speedMethod = "MINUTES"` with `daySpeedMinutes` / `nightSpeedMinutes`
is the direct lever (RATIO multipliers exist but MINUTES is what we actually reason about).
Clients technically survive without the mod (server time packets win), but the sky stutters between
syncs and sleep-vote/clock UI needs it — **ship it on both sides**, which a pack does anyway.
Keep `speedMethod` off `SEASON` — that mode varies day length by latitude/season, which is Serene
Seasons' job, and is exactly the override §5.1 / TABLE_SPEC §6.3 says to disable.

## 2. Starting target: 25-min day / 10-min night (vanilla ~10/10)

Justified against the §5.1 smoke questions: a fishing voyage is ~8 min sail out + ~10 min fishing +
~8 min return — that's frantic in a vanilla 10-min day and comfortable-but-not-lazy in 25.
Builders get a real outdoor session. Night stays at vanilla-ish 10 min so darkness still arrives
~every 35 real minutes and shelter/lanterns/preparation keep mattering. If playtest says nights feel
like a chore, shorten night before lengthening day further; never exceed ~35-min days or night
pressure evaporates.

## 3. Serene Seasons interaction — it counts dayTime, not real ticks

Verified in SS 1.21.1 source (`SeasonHandler.onLevelTick`): season time advances by the **world
dayTime delta**, so a "day" for `subSeasonDuration` is one full 24000-dayTime cycle regardless of how
long it takes in real minutes. (The old per-server-tick behavior that "Serene Seasons Fix" patched is
gone in 1.21+.) So TABLE_SPEC §6.1's launch value (subSeasonDuration 8 → 24-day seasons, first winter
~MC day 72) is untouched by this lever — winter arrives on the same day count, just ~42 real
daylight-hours in. That's fine for a 5–8-person server; if the first winter feels too distant in real
time, shorten `subSeasonDuration`, don't touch day length. Also set `progressSeasonWhileOffline = false`
so the calendar doesn't drift on an empty server.

## 4. Smoke test on the dedicated server

1. Set config as above, restart. `/time set 0`, note wall clock; `/time query daytime` every few min —
   dayTime 0→~13000 should take ~25 real min, 13000→24000 ~10 min.
2. `/time add 24000`, then `/season get` before/after — season day counter must advance exactly 1
   (proves the SS clock follows dayTime, no skips). Confirm `gamerule doSeasonCycle` is true.
3. Live trial: at dawn, one player sails to a fishing ground ~1500 blocks out, fishes a stack-ish,
   returns — should land before dusk without sprint-panic. One builder works outdoors and reports
   whether the session felt complete.
4. Sleep test with 2+ online: partial-sleep vote accelerates through night and SS day count still
   advances by 1 (Better Days handles the skip; SS wraps `difference < 0` correctly).
