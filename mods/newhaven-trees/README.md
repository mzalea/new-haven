# New Haven Trees

A Dynamic Trees resource treepack adding 5 Still Life species with real DT growth:
cypress, pine, larch, cedar, and olive.

Minecraft 1.21.1 · NeoForge · Java 21 · mod id `newhaven_trees` · version 1.0.0 · MIT · requires Dynamic Trees

## What it does

- Adds 5 Dynamic Trees species — cypress, pine, larch, cedar, olive — each with a
  JoCode-driven worldgen growth path.
- Defines families that match Still Life's blocks exactly: cypress/pine and olive use
  custom families; larch maps to `dynamictrees:dark_oak` and cedar to `dynamictrees:oak`.
- Maps species onto biomes (taiga → pine, forest → cedar, mediterranean → cypress/cedar/olive,
  and so on) and cancels Still Life's static tree features where DT places its own.
- Resource-only: ships data and assets under `trees/newhaven/`, loaded via `lowcodefml`.
  No Java, no Gradle.

## Build

This treepack has no `gradlew`; the jar is produced by zipping `src/` with the `jar` tool:

```
cd src && jar cf ../build/libs/newhaven-trees-1.0.0.jar .
```

After building, `verify.py` runs a
structural gate: every JSON parses, each species resolves a family plus leaves, each JoCode
decodes cleanly, and each custom family names a valid primitive-log block. It also checks what
a player meets: every species, sapling, seed and custom-family trunk has an English name (Jade
shows the raw key otherwise), every custom family has a loot table for its trunk and for its
stripped trunk (a trunk with no table drops no logs), and the committed jar holds exactly `src/`.

```
python3 verify.py
```
