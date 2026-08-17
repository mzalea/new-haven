package com.newhaven.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

/**
 * Lazy wildlife repopulation for a pre-generated world. Chunky pregen skips the one-time worldgen
 * animal spawn, so land animals (the {@code CREATURE} category — sheep, cow, deer, bears) are nearly
 * absent, while bugs ({@code AMBIENT}) and water life ({@code WATER_*}) self-populate post-gen and
 * are fine. On chunk load this seeds each chunk's own biome-appropriate land animals at reduced
 * density, add-only (it never deletes anything, so player-tended herds are untouchable).
 *
 * <p>The heavy lifting is {@link NaturalSpawner#spawnMobsForChunkGeneration}: it replays the exact
 * vanilla worldgen CREATURE spawn using the biome's <em>runtime</em> spawn list — which already
 * merges every fauna mod's and vanilla's per-biome creatures — so the result is biome-authentic for
 * free, jittered into small family packs and placed only where valid.
 *
 * <p>Two serialized chunk clocks drive it (see {@link NewHavenCoreAttachments}): a
 * {@code CHUNK_REPOP_VERSION} gates the one-time first-visit seed (bump the config version to re-seed
 * the world), and a {@code CHUNK_REPOP_SEEN} dayTime, re-stamped on load + unload, measures how long
 * a chunk was abandoned so long-unloaded frontier re-wilds (tops up) on return while frequently-loaded
 * base chunks never do. A per-chunk density cap counts existing land animals (including the player's
 * herd) so settlements are never piled onto. Overworld only; server-side; config-gated.
 */
public final class WildlifeRepopulation {

    private static final int TICKS_PER_DAY = 24000;

    /** Biomes (villages / coast) with empty CREATURE lists that should still get a little livestock. */
    static final TagKey<Biome> REPOPULATE_LIVESTOCK = TagKey.create(
            Registries.BIOME, ResourceLocation.fromNamespaceAndPath(NewHavenCoreMod.MOD_ID, "repopulate_livestock"));

    /** Curated farm animals for the empty-biome supplement; one is picked per family. */
    private static final EntityType<?>[] LIVESTOCK = {
            EntityType.SHEEP, EntityType.COW, EntityType.PIG, EntityType.CHICKEN};

    private WildlifeRepopulation() {}

    /** Stamp "now" on unload so the next load's gap is exactly the unloaded span (own clock). */
    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) {
            return;
        }
        chunk.setData(NewHavenCoreAttachments.CHUNK_REPOP_SEEN, level.getDayTime());
    }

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

        long now = level.getDayTime();
        long lastSeen = chunk.getData(NewHavenCoreAttachments.CHUNK_REPOP_SEEN);
        chunk.setData(NewHavenCoreAttachments.CHUNK_REPOP_SEEN, now); // re-stamp regardless

        int storedVersion = chunk.getData(NewHavenCoreAttachments.CHUNK_REPOP_VERSION);
        boolean firstVisit = storedVersion < rulesetVersion;
        boolean abandoned = lastSeen != NewHavenCoreAttachments.UNSTAMPED
                && (now - lastSeen) > (long) NewHavenCoreConfig.REPOP_REWILD_DAYS.get() * TICKS_PER_DAY;
        if (!firstVisit && !abandoned) {
            return;
        }
        // Stamp the version now: a first-visit roll (even one that rolls "no spawn") is permanent, so
        // cozy-sparse stays sparse instead of re-rolling every reload. Re-wild is driven by the gap.
        chunk.setData(NewHavenCoreAttachments.CHUNK_REPOP_VERSION, rulesetVersion);

        // Defer: biome + entity views are reliable next tick, and spawning off the load callback is safe.
        ChunkPos cpos = chunk.getPos();
        level.getServer().execute(() -> {
            if (level.hasChunk(cpos.x, cpos.z)) {
                repopulate(level, cpos);
            }
        });
    }

    private static void repopulate(ServerLevel level, ChunkPos cpos) {
        repopulate(level, cpos, NewHavenCoreConfig.REPOP_SPAWN_CHANCE.get());
    }

    /**
     * The seed pass, with the cozy-sparse chance explicit so the {@code /repopcal seed} calibration
     * command can sweep candidate values without touching config. Returns whether the pass fired
     * (density cap and chance roll both allow it).
     */
    static boolean repopulate(ServerLevel level, ChunkPos cpos, double chance) {
        // Density guard: never pile onto a chunk that already has enough land animals (incl. a herd).
        if (countLandCreatures(level, cpos) >= NewHavenCoreConfig.REPOP_TARGET_PER_CHUNK.get()) {
            return false;
        }
        RandomSource random = level.getRandom();
        // Cozy-sparse: most chunks get nothing; the ones that fire lean on the biome's own weights.
        if (random.nextDouble() >= chance) {
            return false;
        }

        BlockPos center = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE,
                new BlockPos(cpos.getMiddleBlockX(), 0, cpos.getMiddleBlockZ()));
        Holder<Biome> biome = level.getBiome(center);

        // Base: replay the vanilla worldgen CREATURE spawn — biome-authentic across all mod + vanilla
        // land animals, jittered into small packs, placed only where valid.
        NaturalSpawner.spawnMobsForChunkGeneration(level, biome, cpos, random);

        // Supplement: villages / coast have empty creature lists, so add a small curated livestock family.
        if (biome.is(REPOPULATE_LIVESTOCK)) {
            supplementLivestock(level, center, random);
        }
        return true;
    }

    public static int countLandCreatures(ServerLevel level, ChunkPos cpos) {
        AABB box = new AABB(
                cpos.getMinBlockX(), level.getMinBuildHeight(), cpos.getMinBlockZ(),
                cpos.getMaxBlockX() + 1, level.getMaxBuildHeight(), cpos.getMaxBlockZ() + 1);
        return level.getEntitiesOfClass(Mob.class, box,
                m -> m.getType().getCategory() == MobCategory.CREATURE).size();
    }

    private static void supplementLivestock(ServerLevel level, BlockPos near, RandomSource random) {
        EntityType<?> type = LIVESTOCK[random.nextInt(LIVESTOCK.length)];
        int min = NewHavenCoreConfig.REPOP_LIVESTOCK_MIN.get();
        int max = Math.max(min, NewHavenCoreConfig.REPOP_LIVESTOCK_MAX.get());
        int count = min + random.nextInt(max - min + 1);
        for (int i = 0; i < count; i++) {
            BlockPos surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    near.offset(random.nextInt(9) - 4, 0, random.nextInt(9) - 4));
            if (isGrassSpawn(level, surface)) {
                type.spawn(level, surface, MobSpawnType.NATURAL);
            }
        }
    }

    /** A valid livestock spot: grass underfoot, two air blocks to stand in. */
    private static boolean isGrassSpawn(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK)
                && level.getBlockState(pos).isAir()
                && level.getBlockState(pos.above()).isAir();
    }
}
