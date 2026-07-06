# Food Value & Stamina — Design Brief (Lane 03 x Lane 11)

## 1. What "Stamina" actually is — and the recommendation
The plausible SURVIVAL_SPEC §3 candidate on NeoForge 1.21.1 is **Simple Stamina**
(Modrinth): a bar that drains on sprint/jump/attack/mine/swim plus long-term fatigue
from skipped sleep. It works, but it is exactly the "constant maintenance drag" the
spec flags — a second meter taxing every casual action, which is anti-cozy.

**Recommendation: do not adopt a stamina mod.** Vanilla saturation *is* a stamina
system: it silently pays for sprinting, mining, and regen, and Farmer's Delight
already ladders it. Make saturation visible (AppleSkin) and let FD **Nourishment**
(hunger freeze) and **Comfort** (regen protection) be the "stamina buffs." Revisit
Simple Stamina only if playtests show meals still feel pointless — trial it with
drain on sprint/swim only (never mining/building), and cut on the first "I stopped
to catch my breath while fishing" report.

## 2. Interface with Lane 03: what a top-tier meal buys
A Hearty/Signature dish should buy **time and resilience, not capability**:
- **Duration:** 5–10 min of Nourishment/Comfort per plate; a Feast Spread ~15 min
  shared. Long enough for a full cave run or sail leg, short enough to want dinner.
- **Recovery:** full hunger + max saturation in one item (vs. 2–3 plain fish).
- **Work capacity:** an afternoon of sprint/mine/build without re-eating.
Plain cooked fish stays fully adequate: it feeds you and nothing is gated behind
buffs (pack rule). The meal is the *comfortable* way, never the *required* way.

## 3. Server/client split
Saturation, hunger, and FD effects are server-authoritative — tuning lives in server
configs/datapacks and needs nothing client-side. **AppleSkin goes on server AND
clients** (server sync makes saturation/exhaustion values accurate); it is the whole
UI of this system. If Simple Stamina is ever trialed, it must be both-sides and is
one more reason to prefer the fallback.

## 4. Smoke test (§6, concrete)
Fresh player, day 1, no guidance: craft rod → fish ~15 min from a dock → campfire-cook
→ eat only cooked fish → sprint home, build a small hut, sleep. **Pass:** never forced
to stop moving/working by an energy meter; hunger asks for food at most ~2x; no debuff
from skipping a "proper meal." Then eat one FD meal and confirm the difference is
*felt* (no hunger drain during a long sail) but was never *missed* before.
