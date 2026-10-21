# Live iteration — hot-reload & the layered reload model

How to change New Haven and see it live, with the least downtime the change allows.
Use these options only in an isolated local development run.
Pick the row that matches what you edited:

| You changed… | How it goes live | Restart? |
|---|---|---|
| **Local datapack edits** (review reloadability first) | `mise run dev:reload` on the isolated LAN server | No |
| **Local wildlife tuning knobs** (spawn chance/authority/enforce/version) | in-game `/repopcal …` | No |
| **Java method body / field initializer** | hot-swap dev run (this doc) | No |
| **Mixins, method signatures, new methods/fields, new registered classes, mod config TOML, worldgen** | rebuild + restart the isolated server | Yes |

The hot-swap loop is the Java counterpart to local data reload: it redefines changed
**method bodies** in a running dev server without a restart. It does **not** apply
structural changes (add/remove a method, change a signature, register a new class),
**Mixin** edits, or config/worldgen — New Haven uses Mixins heavily, so those still
need a rebuild. If an edit "doesn't take," that's the boundary, not a bug — rebuild+deploy.

## One-time setup

```bash
scripts/hot-reload/install-runtime.sh        # installs a JBR + HotswapAgent locally
scripts/hot-reload/doctor.sh newhaven-core   # verifies the JVM + registered runs
```

`install-runtime.sh` writes the JBR path to
`~/.local/share/new-haven/hot-reload/current-jbr-home`; every command below reads it.
Override with `HOT_RELOAD_JAVA_HOME=/path/to/jbrsdk` if you manage your own.

## The loop (two terminals)

```bash
# prerequisite for newhaven-core: build gooddog once (compileOnly/runtimeOnly dep)
cd mods/gooddog && ./gradlew build && cd ../..

# terminal 1 — the dev server (or client.sh for a client run)
scripts/hot-reload/server.sh newhaven-core

# terminal 2 — recompile-on-save so HotswapAgent picks up changes
scripts/hot-reload/loop.sh newhaven-core
```

Edit a method body in `mods/newhaven-core/src/main/java/...`, save. Terminal 2
recompiles, HotswapAgent logs a redefinition, and the running server uses the new
code — no restart. The dev world lives in `mods/newhaven-core/runs/hot-server/`
(gitignored), separate from the Docker beta world.

## Supported mods

`newhaven-core`, `gooddog`, and `tempo` — run any with
`scripts/hot-reload/server.sh <mod>` (+ `loop.sh <mod>`); each hot-swaps its own
method bodies. In a `newhaven-core` run gooddog loads as a static jar (build it
first, as above); to hot-swap gooddog's own code run `scripts/hot-reload/server.sh gooddog`.
Hot-swapping several custom mods together in one process isn't wired yet — run them
in separate dev sessions, or land the change and let the fast beta deploy carry it.

## When you're done iterating

Land the change through a task PR. **Build and Beta** classifies the complete
pending change against the target runtime. Only eligible declarative data uses
the reload transaction; functions, reward-bearing advancements, new pack
registrations, mod-defined data and worldgen must not be assumed reloadable.
See [the delivery table](release-skeleton.md#planning-and-runtime-identity).

`mise run dev:reload` cannot target shared beta or production. It operates on the
isolated server described in [Local development](development.md); local success
does not publish a client or authorize shared-server delivery.
