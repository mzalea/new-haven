package com.newhaven.core;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

/**
 * Lazy wildlife repopulation for a pre-generated world. Chunky pregen skips the one-time worldgen
 * animal spawn, so land animals (the {@code CREATURE} category — sheep, cow, deer, bears) are nearly
 * absent, while bugs ({@code AMBIENT}) and water life ({@code WATER_*}) self-populate post-gen. On a
 * chunk's first real player visit this clears its WILD land animals and replays the biome's worldgen
 * CREATURE spawn once — a clean-and-replace, so each visited chunk ends with exactly one authentic,
 * biome-appropriate population instead of Chunky-era gaps. Anything a player owns
 * (tamed/named/leashed/saddled/ridden) is spared, so herds and farms are untouchable.
 *
 * <p>The mirror problem is the self-populating categories: water life ({@code WATER_CREATURE} /
 * {@code WATER_AMBIENT}) and {@code AMBIENT} bugs/bats spawn continuously and freeze into every chunk
 * a player passes, so a pre-generated world accumulates otter rafts and fish shoals far past a natural
 * density. The same first visit therefore also <em>thins</em> each of those categories' WILD members
 * down to a configurable per-chunk cap ({@link #thinWildToCap}) — removing excess, never adding — so
 * the frozen glut is trimmed the moment the chunk is revisited. This thinning is deterministic (it
 * ignores the cozy-sparse land {@code spawn_chance}); continuous spawning refills to the cap over time.
 *
 * <p>The whole pass is {@link NaturalSpawner#spawnMobsForChunkGeneration}: it replays the exact
 * vanilla worldgen CREATURE spawn using the biome's <em>runtime</em> spawn list — which already
 * merges every fauna mod's and vanilla's per-biome creatures — so the result is biome-authentic for
 * free, jittered into small family packs and placed only where valid. A biome that ships an empty
 * creature-spawn list (e.g. some village / coast biomes) simply gets nothing here — repop is a
 * faithful replay of worldgen, never a livestock backfill.
 *
 * <p>A serialized {@code CHUNK_REPOP_VERSION} (see {@link NewHavenCoreAttachments}) gates the
 * one-time first-visit seed: a chunk seeds once when its stored version is behind the config, then
 * stamps it (bump the config version to re-seed the world). Only a real player visit counts — a
 * Chunky pregen or force-load (nobody online, or no player within view distance) never consumes the
 * visit, since pregen runs only while the world is empty (Lane 1 auto-pauses Chunky the moment anyone
 * joins). A density cap on <em>owned</em> animals leaves an already-settled herd/farm chunk entirely
 * alone. Re-wild-on-abandonment — topping up long-unloaded frontier on return — is deferred to a
 * future ruleset version; the {@code CHUNK_REPOP_SEEN} gap clock it needs is registered but dormant.
 * Overworld only; server-side; config-gated.
 */
public final class WildlifeRepopulation {

    private WildlifeRepopulation() {}

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!NewHavenCoreConfig.REPOP_ENABLED.get()) {
            return;
        }
        int rulesetVersion = NewHavenCoreConfig.REPOP_VERSION.get();
        if (rulesetVersion <= 0) {
            return; // inert
        }
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) {
            return;
        }
        if (level.dimension() != Level.OVERWORLD) {
            return; // surface biomes + their creature lists are what we seed
        }

        // First visit only: seed a chunk once, when its stored ruleset version is behind the config.
        // Re-wild-on-abandonment is deferred to a future ruleset version (see CHUNK_REPOP_SEEN).
        if (chunk.getData(NewHavenCoreAttachments.CHUNK_REPOP_VERSION) >= rulesetVersion) {
            return;
        }
        // A Chunky pregen (or any force-load) must NOT consume the first visit. Pregen runs only while
        // the world is empty — Lane 1 auto-pauses Chunky the instant anyone joins — so "nobody online"
        // means this load is not a visit. Cheap early-out before we schedule anything during heavy pregen.
        if (level.players().isEmpty()) {
            return;
        }

        // Defer: biome + entity views are reliable next tick, and spawning off the load callback is safe.
        ChunkPos cpos = chunk.getPos();
        level.getServer().execute(() -> {
            if (!level.hasChunk(cpos.x, cpos.z)) {
                return;
            }
            // Confirm a real visit: only a chunk within a player's view distance was loaded because a
            // player is there. A distant force-loaded chunk (players online but none near) is not a
            // visit, so leave it unstamped and eligible for a later real visit.
            if (!playerWithinView(level, cpos)) {
                return;
            }
            LevelChunk loaded = level.getChunk(cpos.x, cpos.z);
            if (loaded.getData(NewHavenCoreAttachments.CHUNK_REPOP_VERSION) >= rulesetVersion) {
                return; // raced another load
            }
            // Stamp now that the visit is confirmed: a first-visit roll (even one that rolls "no spawn")
            // is permanent, so cozy-sparse stays sparse instead of re-rolling every reload.
            loaded.setData(NewHavenCoreAttachments.CHUNK_REPOP_VERSION, rulesetVersion);
            repopulate(level, cpos);
        });
    }

    /** A player within view distance of the chunk — i.e. this chunk loaded because they are there. */
    private static boolean playerWithinView(ServerLevel level, ChunkPos cpos) {
        int range = level.getServer().getPlayerList().getViewDistance() + 1;
        for (ServerPlayer player : level.players()) {
            ChunkPos pc = player.chunkPosition();
            if (Math.abs(pc.x - cpos.x) <= range && Math.abs(pc.z - cpos.z) <= range) {
                return true;
            }
        }
        return false;
    }

    private static void repopulate(ServerLevel level, ChunkPos cpos) {
        repopulate(level, cpos, NewHavenCoreConfig.REPOP_SPAWN_CHANCE.get());
    }

    /**
     * The clean-and-replace seed pass, with the cozy-sparse chance explicit so the
     * {@code /repopcal seed} calibration command can sweep candidate values without touching config.
     * Returns whether the pass fired (owned-density cap and chance roll both allow it).
     */
    public static boolean repopulate(ServerLevel level, ChunkPos cpos, double chance) {
        RandomSource random = level.getRandom();

        // Passive over-population thinning FIRST, and unconditionally: the water + ambient categories
        // self-populate continuously and freeze into every visited chunk, so a pre-gen-era world piles
        // up otter rafts and fish shoals. Trim each such category's WILD members to its per-chunk cap
        // (owned/named/leashed spared by isWild). This removes excess — never adds — so it runs on every
        // first visit regardless of the cozy-sparse land roll below, reaching already-frozen gluts.
        if (NewHavenCoreConfig.REPOP_THIN_PASSIVE_ENABLED.get()) {
            thinWildToCap(level, cpos, MobCategory.WATER_CREATURE, NewHavenCoreConfig.REPOP_CAP_WATER_CREATURE.get());
            thinWildToCap(level, cpos, MobCategory.WATER_AMBIENT, NewHavenCoreConfig.REPOP_CAP_WATER_AMBIENT.get());
            thinWildToCap(level, cpos, MobCategory.AMBIENT, NewHavenCoreConfig.REPOP_CAP_AMBIENT.get());
        }

        // Cozy-sparse: most chunks get nothing. Roll FIRST, so a no-spawn chunk is left exactly as it
        // was — the wipe below only runs on a chunk we are about to reseed, never leaving a barren hole.
        if (random.nextDouble() >= chance) {
            return false;
        }
        // Never disturb a chunk a player has settled: if it already holds a herd/farm of owned animals
        // (tamed/named/leashed/…), leave it entirely — no wipe, no reseed.
        if (countOwnedCreatures(level, cpos) >= NewHavenCoreConfig.REPOP_TARGET_PER_CHUNK.get()) {
            return false;
        }

        // Clean-and-replace: clear this chunk's WILD land animals (owned ones spared by isWild), then
        // replay the biome's worldgen CREATURE spawn — so a first visit yields exactly one authentic,
        // biome-appropriate population instead of Chunky-era gaps or stray strays. Reuses the
        // calibration kit's proven, GameTested wild/owned predicate (same package).
        RepopCalibrationCommands.clearWild(level, cpos, 0);

        BlockPos center = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE,
                new BlockPos(cpos.getMiddleBlockX(), 0, cpos.getMiddleBlockZ()));
        Holder<Biome> biome = level.getBiome(center);

        // Replay the vanilla worldgen CREATURE spawn — biome-authentic across all mod + vanilla land
        // animals, jittered into small packs, placed only where valid. A biome with an empty creature
        // list gets nothing; repop never backfills livestock into empty-spawner biomes.
        NaturalSpawner.spawnMobsForChunkGeneration(level, biome, cpos, random);
        return true;
    }

    /**
     * Discard the chunk's WILD members of a self-populating category beyond {@code cap}; owned animals
     * (tamed/named/leashed/…) are spared by {@link RepopCalibrationCommands#isWild}. A cap of 0 clears
     * the category outright. Idempotent — a chunk already at or under the cap is untouched. Returns the
     * number removed. {@code discard()} removes with no death/drops, matching natural despawn.
     */
    public static int thinWildToCap(ServerLevel level, ChunkPos cpos, MobCategory category, int cap) {
        List<Mob> wild = level.getEntitiesOfClass(Mob.class, chunkBox(level, cpos),
                m -> m.getType().getCategory() == category && RepopCalibrationCommands.isWild(m));
        if (wild.size() <= cap) {
            return 0;
        }
        int removed = 0;
        for (int i = cap; i < wild.size(); i++) {
            wild.get(i).discard();
            removed++;
        }
        return removed;
    }

    /** All land animals (CREATURE) in the chunk, regardless of owner — the census/report count. */
    public static int countLandCreatures(ServerLevel level, ChunkPos cpos) {
        return level.getEntitiesOfClass(Mob.class, chunkBox(level, cpos),
                m -> m.getType().getCategory() == MobCategory.CREATURE).size();
    }

    /** Land animals a player plausibly owns (tamed/named/leashed/…) — what the density cap protects. */
    public static int countOwnedCreatures(ServerLevel level, ChunkPos cpos) {
        return level.getEntitiesOfClass(Mob.class, chunkBox(level, cpos),
                m -> m.getType().getCategory() == MobCategory.CREATURE && !RepopCalibrationCommands.isWild(m)).size();
    }

    private static AABB chunkBox(ServerLevel level, ChunkPos cpos) {
        return new AABB(
                cpos.getMinBlockX(), level.getMinBuildHeight(), cpos.getMinBlockZ(),
                cpos.getMaxBlockX() + 1, level.getMaxBuildHeight(), cpos.getMaxBlockZ() + 1);
    }
}
