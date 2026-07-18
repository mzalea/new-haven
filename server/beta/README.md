# Beta server

The launch-candidate assembly: the full shipping mod set (all 6 custom jars,
including the `newhaven-trees` DT treepack the main compose doesn't carry yet),
the locked seed **424015194276**, the version-locked worldgen zips (Still Life
0.1.1 + Lithosphere 1.7), the iter-1707 climate overlay, and the 7 gameplay
datapacks. This is where captain feel-passes and the DT treepack verification
happen against the real launch world.

## Ports

| Port  | What              |
|-------|-------------------|
| 25568 | game              |
| 25578 | RCON (host side)  |
| 8102  | BlueMap           |

Neighbors (do not collide): 25565/25575/8100 main, 25566/25576/8101
still-life bake, 25567/25577 dt-test.

## Run

```sh
./bring-up.sh            # build jars → datapacks → boot → RCON smoke
./bring-up.sh --wipe     # same, but fresh world first (refuses outside server/beta)
docker compose -f compose.beta.yml down   # stop
```

`RCON_PASSWORD` comes from `server/.env` (bring-up passes `--env-file ../.env`).

## Rules

- `data/` is gitignored and disposable until launch — wipe freely pre-launch.
- Never run compose commands for this server from `server/` — always from
  `server/beta/` with `-f compose.beta.yml`.
- The still-life bake (`new-haven-still-life-view`, :8101) must keep running;
  bring-up.sh asserts it is still healthy after every boot.
- Keep `MODRINTH_PROJECTS` byte-identical to `../compose.yml` — the modlist
  reconciliation audit (`docs/modlists/server-only.md`) diffs against that
  file, and beta must not fork the list.

## Acceptance (boot smoke)

Server reaches `Done`; `/seed` prints 424015194276; all 6 custom mods load;
all 10 datapacks enabled (2 worldgen zips + zz_ overlay + 7 gameplay);
BlueMap answers on :8102; bake on :8101 unaffected.
