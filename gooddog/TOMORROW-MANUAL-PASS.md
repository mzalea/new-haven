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
<!-- The overnight agent fills this in with concrete client checks for each Phase 3
     system it built (bond/party UI, keepsake-collar revive feel, craving tells,
     composure heel/poise look, etc.) + the specific log lines to watch for. -->
_(pending the overnight run — check back here in the morning)_
