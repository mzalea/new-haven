# Good Dog — your morning manual pass

Everything the overnight run *couldn't* verify without a human: client rendering,
input, and behavioral "feel." The server logic underneath each item is already
RCON-proven; you're confirming it looks and feels right. **~15–20 min.**

> The overnight agent appends concrete per-feature checks to the **"Added
> overnight"** section at the bottom as it builds. Start there — this top part is
> the standing setup + how to record results for me.

## 1. Start the world (pre-set-up, one command)
```
cd ~/projects/new-haven/gooddog
./dev.sh deploy        # builds the final jar + (re)starts the test server on :25800
./dev.sh logs          # (optional, separate terminal) follow the console live
```
Wait for `Done (…s)!` in the log.

## 2. Join
- **Client:** Minecraft **1.21.1** with **NeoForge 21.1.235** + the Good Dog jar
  (`gooddog/build/libs/gooddog-0.1.0.jar`) in the client `mods/` folder.
- **Connect:** Multiplayer → Direct Connect → `localhost:25800` (offline/online
  mode off, so no auth needed).
- Give yourself creative + a wolf: `/gamemode creative`, tame a wolf (bones), and
  `/gooddog give-point @e[type=wolf,limit=1,sort=nearest] 20` to have points to
  spend. `/gooddog info <dog>` prints its state anytime.

## 3. What to record for me
For each check below (and each item in "Added overnight"), note:
- **✅ / ⚠️ / ❌** + one line ("heel looks right" / "screen opens but points don't
  refresh" / "crash on X").
- **A screenshot** for anything visual that's off.
- **The console log** around any error: grab it with
  `docker logs --tail 200 new-haven-gooddog-test > ~/gooddog-pass-$(date +%H%M).log`
  and tell me the filename (or paste the relevant lines). If a full crash,
  `docker logs new-haven-gooddog-test > ~/gooddog-crash.log`.
- If a client-side crash: the client log is `~/.minecraft/logs/latest.log` (or your
  instance's `logs/latest.log`) — save that too.

Jot it all in one message back to me; I'll turn it into fixes.

## 4. Baseline checks (from Phase 2, still valid)
- Sneak + right-click your own tamed dog, empty hand → training screen opens;
  plain right-click still sits/stands it (no flicker).
- Screen shows three columns; only affordable/prereq-met/unowned nodes clickable;
  clicking spends a point and the screen refreshes (owned node ✔, points drop).
- A second player can't open/spend on someone else's dog.
- Craft cookie + bone + gold ingot → Retraining Biscuit; feed it to your dog →
  skills clear, points refund.

## 5. Added overnight

Phase 3 landed all five systems server-first; every mechanic below is already
RCON-green (see `TESTING.md`). What's left is client rendering, item feel, and —
the important one — deciding whether the composure *behaviours* are worth
writing. Set-up for the checks: `/gamemode creative`, tame a wolf, then drive the
same validated commands the GUI will (`/gooddog …`). `/gooddog info <dog>` prints
level, roster, bond/streak/craving, and XP buckets anytime.

### A. Pack roster (System 1)
- `/gooddog bond <dog>` → it joins your party (up to 3). Bond a 4th → it should
  say "party full — staying home". `/gooddog call <dog> swap <otherdog>` swaps.
- ⏳ **Needs eyes:** there is **no party/home UI yet** — the training screen still
  shows only the skill tree (the §7 Composure strip + party toggle are Phase 4
  GUI work). For now confirm the *commands* read right in chat. Watch for: no
  double-follow or two dogs fighting over your side (home dogs shouldn't follow).

### B. Keepsake collar (System 2)  ← most visual
- Bond + level a dog, then let it die (or `/kill` it). Confirm: a **Keepsake
  Collar** item drops (currently rendered with the vanilla **lead** texture —
  fine as a placeholder, flag if you want art), plus a whimper + smoke puff.
- Hover the collar: tooltip should read "<name>, a level N dog — use to bring
  them home." Right-click it in the air → the dog comes back (name/level/skills
  intact, XP bar + bond reset). Confirm the item is consumed.
- ⏳ **Needs eyes:** the collar model/texture (placeholder) and the "lay at
  home / by a bed" flavour — right now *use anywhere* revives; there's no
  home-only gate on the item path yet (the command has none either). Decide if
  revival should require being near the dog's home/a bed.
- Log to watch: nothing should error on death/revive. A crash here would show a
  `KeepsakeData` / component-codec stack trace.

### C. Care loop (System 4)
- Feed a party dog cooked meat → it earns meal XP (on a cooldown) and `info`'s
  `bond=` rises. Fight a mob next to it → activity XP. Just adventuring with it →
  a slow time trickle (only while you're online and it's a party dog).
- `info` shows a rotating `craving=meal|work|walk`. ⏳ **Needs eyes:** there are
  **no in-world craving "tells" yet** (no particle/sound when a dog wants a
  meal/walk) and **no bucket/craving UI** — it's all in `/gooddog info`. This is
  the Nintendogs-y read-and-satisfy beat; decide what the tell should look like.
- Sanity: you should NOT be able to feed-spam a dog to max — leveling gates on
  the neglected bucket. Confirm a fed-but-unplayed dog visibly stalls.

### D. Composure (System 5)  ← decision needed
- `/gooddog composure <dog>` prints the band + attached goals; they step at
  levels 1/4/7/10/13 and survive relog. **But `canUse()==false`, so a dog's
  actual behaviour does NOT change yet** — a level-15 dog still crowds you, spins
  to beg, drowns, etc., exactly like level 1.
- ⏳ **The real task:** watch a fresh vanilla tamed wolf for a minute (crowding,
  doorway-blocking, beg-spin, ledge/lava pathing, teleport-scramble follow) and
  decide which of these are worth taming per band. Each `ComposureBand` case in
  `SkillGoalManager` is the drop-in point. When you add a real goal, **watch the
  console for goal-priority churn / sit-flicker** — that's why the framework
  ships inert. Suggested first target: Manners follow-distance (least likely to
  fight vanilla).

### E. Phase 4 careers slate (added 2026-07-09)

All server logic is RCON-green (237 assertions). The items below need eyes.

**E1. Career lock & retraining ceremony**
- Bond and level a dog, spend a 2pt skill → career should auto-declare. `/gooddog info` shows `career=patrol|working|trail`.
- Feed the Retraining Biscuit (bone + cookie + gold ingot), wait one in-game night at home (not in party) → career skills clear, points refund. Confirm a **Keepsake Collar** drops at the dog's feet (carrying the dog's data with the old career still visible in the tooltip) and the dog is alive + untrained.
- ⏳ **Needs eyes:** collar item is the same generic keepsake-collar texture right now. The "career collar tag" visual differentiation (tint/icon per line) is a feel-pass art item. Decide whether the drop-on-retrain collar should use a distinct item/texture from the death collar.

**E2. First-job broadcast**
- Train a G-career dog with Take Hold, bring a hostile mob nearby, `/gooddog hold <dog> <mob>`. A server-wide chat message should appear: "★ <name> finished their first take hold — a trained patrol dog!" — only the first time ever per dog per server session.
- Verify it does NOT fire again on a second hold.

**E3. Pack Howl (★Pack)**
- Bond two dogs, give both TAKE_HOLD (or MUSTER / LEAD_HOME), call both to party, put a zombie nearby, `/gooddog howl <dog1>`. Both dogs should emit a low-pitched howl sound (vanilla wolf ambient at 0.5 pitch × 4). The zombie should be knocked back. A cooldown message should block a second howl within 30 s.
- ⏳ **Needs eyes:** the sound is vanilla wolf ambient at very low pitch — does it read as a howl or just a deep bark? Custom audio is a feel-pass swap inside `DogSignal.HOWL` (no code change needed, just a new sound event).
- ⏳ **Needs eyes:** no client particle/visual flourish yet. Decide what the audiovisual should be (howl particles? screen shake? wolf silhouette animation?).

**E4. Scout/Courier/★Lead Home feel**
- Scout: `/gooddog scout <dog> on`, then `/gooddog scout <dog> heading 1 0` — watch it leapfrog east and report back. CANNOT_PATH whine should fire if it tries to enter an unloaded chunk.
- Courier: bind a point (`/gooddog courier <dog> bind 0 100 0`), add something to the saddlebag, `/gooddog courier <dog> send` — dog vanishes, reappears ~70b out after the ETA, barks and runs in.
- ★Lead Home: set a death point with `/death` (or actually die), then `/gooddog leadhome <dog> death` — dog leads you back to the death spot. Does the guiding feel readable?

**E5. Composure (decision still needed)**
- Same note as Phase 3: composure bands attach correctly but are inert. Watch a fresh dog for a minute and decide what Manners (L1) should actually do.

### Console lines to capture if anything looks wrong
- Death/revive path: any `com.newhaven.gooddog.KeepsakeData` /
  `DataComponent` / codec error.
- On relog / chunk reload: `SkillGoalManager.sync` should re-attach silently; a
  flood of goal add/remove logging would signal churn.
- General: grab `docker logs --tail 200 new-haven-gooddog-test` around any hitch
  and note the filename per §3 above.
