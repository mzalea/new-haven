package com.newhaven.core;

import com.mojang.logging.LogUtils;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.slf4j.Logger;

/**
 * Lazy wildlife repopulation for a pre-generated world. Chunky pregen skips the one-time worldgen
 * animal spawn, so land animals (the {@code CREATURE} category — sheep, cow, deer, bears) are nearly
 * absent, while bugs ({@code AMBIENT}) and water life ({@code WATER_*}) self-populate post-gen. On a
 * chunk's first real player visit, or after a sufficiently long unloaded gap, this may add one
 * biome-appropriate {@code CREATURE}. Existing entities are never removed or otherwise changed.
 *
 * <p>The singleton attempt uses the biome's runtime weighted creature list and creature probability,
 * but deliberately ignores each entry's min/max pack sizes. It retains normal spawn-placement,
 * entity spawn-rule, and obstruction checks. A biome with an empty creature list simply gets nothing.
 *
 * <p>A serialized {@code CHUNK_REPOP_VERSION} (see {@link NewHavenCoreAttachments}) gates the
 * one-time first-visit seed: a chunk gets one attempt when its stored version is behind the config,
 * then stamps it (bump the config version to re-arm the world). Only a real player visit counts — a
 * Chunky pregen or force-load (nobody online, or no player within view distance) never consumes the
 * visit, since pregen runs only while the world is empty. The serialized {@code CHUNK_REPOP_SEEN}
 * clock permits one add-only retry after {@code rewild_after_days} unloaded days. All existing
 * {@code CREATURE} mobs count toward the density cap, including wild and vehicle/passenger animals,
 * so transported wildlife prevents a top-up while present. Because this path is strictly add-only,
 * recently observed, owned, named, leashed, ridden, passenger, and boat-transported mobs are all
 * unconditionally safe. Overworld only; server-side; config-gated.
 */
public final class WildlifeRepopulation {

    private static final Logger LOGGER = LogUtils.getLogger();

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
            long now = level.getDayTime();
            long lastSeen = loaded.getData(NewHavenCoreAttachments.CHUNK_REPOP_SEEN);
            boolean firstVisit = loaded.getData(NewHavenCoreAttachments.CHUNK_REPOP_VERSION) < rulesetVersion;
            boolean rewildDue = !firstVisit && isRewildDue(
                    lastSeen, now, NewHavenCoreConfig.REPOP_REWILD_DAYS.get());

            // Every real return resets the absence clock. Stamp before rolling so failed placement and
            // no-spawn rolls cannot be retried by repeatedly reloading the chunk.
            loaded.setData(NewHavenCoreAttachments.CHUNK_REPOP_SEEN, now);
            if (!firstVisit && !rewildDue) {
                return;
            }
            if (firstVisit) {
                loaded.setData(NewHavenCoreAttachments.CHUNK_REPOP_VERSION, rulesetVersion);
            }
            repopulate(level, cpos);
        });
    }

    /** Stamp the beginning of the unloaded interval so recovery measures absence, not chunk age. */
    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level
                && event.getChunk() instanceof LevelChunk chunk
                && level.dimension() == Level.OVERWORLD) {
            chunk.setData(NewHavenCoreAttachments.CHUNK_REPOP_SEEN, level.getDayTime());
        }
    }

    public static boolean isRewildDue(long lastSeen, long now, int afterDays) {
        return lastSeen != NewHavenCoreAttachments.UNSTAMPED
                && now >= lastSeen
                && now - lastSeen >= afterDays * 24_000L;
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
     * The add-only singleton seed pass, with the cozy-sparse chance explicit so the
     * {@code /repopcal seed} calibration command can sweep candidate values without touching config.
     * Returns whether the pass reached the biome roll (density cap and chance roll both allow it).
     */
    public static boolean repopulate(ServerLevel level, ChunkPos cpos, double chance) {
        RandomSource random = level.getRandom();

        if (random.nextDouble() >= chance) {
            return false;
        }
        if (countLandCreatures(level, cpos) >= NewHavenCoreConfig.REPOP_TARGET_PER_CHUNK.get()) {
            return false;
        }

        BlockPos center = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE,
                new BlockPos(cpos.getMiddleBlockX(), 0, cpos.getMiddleBlockZ()));
        Holder<Biome> biome = level.getBiome(center);
        MobSpawnSettings settings = biome.value().getMobSettings();
        if (random.nextFloat() >= settings.getCreatureProbability()) {
            return true;
        }
        var selected = settings.getMobs(MobCategory.CREATURE).getRandom(random);
        if (selected.isEmpty()) {
            return true;
        }

        MobSpawnSettings.SpawnerData spawn = selected.get();
        for (int attempt = 0; attempt < 4; attempt++) {
            int x = cpos.getMinBlockX() + random.nextInt(16);
            int z = cpos.getMinBlockZ() + random.nextInt(16);
            if (trySpawnAt(level, cpos, spawn.type, x, z)) {
                break;
            }
        }
        return true;
    }

    /** Chunk-generation placement flow for one entity, exposed for the integration GameTest. */
    public static boolean trySpawnAt(ServerLevel level, ChunkPos cpos, EntityType<?> type, int x, int z) {
        RandomSource random = level.getRandom();
        BlockPos pos = getTopNonCollidingPos(level, type, x, z);
        if (!type.canSummon() || !SpawnPlacements.isSpawnPositionOk(type, level, pos)) {
            return false;
        }

        float width = type.getWidth();
        double spawnX = Mth.clamp(x, cpos.getMinBlockX() + width, cpos.getMinBlockX() + 16.0 - width);
        double spawnZ = Mth.clamp(z, cpos.getMinBlockZ() + width, cpos.getMinBlockZ() + 16.0 - width);
        BlockPos spawnPos = BlockPos.containing(spawnX, pos.getY(), spawnZ);
        if (!level.noCollision(type.getSpawnAABB(spawnX, pos.getY(), spawnZ))
                || !SpawnPlacements.checkSpawnRules(
                        type, level, MobSpawnType.CHUNK_GENERATION, spawnPos, random)) {
            return false;
        }

        Entity entity;
        try {
            entity = type.create(level);
        } catch (Exception exception) {
            LOGGER.warn("Failed to create wildlife recovery mob {}", EntityType.getKey(type), exception);
            return false;
        }
        if (!(entity instanceof Mob mob)) {
            return false;
        }

        mob.moveTo(spawnX, pos.getY(), spawnZ, random.nextFloat() * 360.0F, 0.0F);
        if (!EventHooks.checkSpawnPosition(mob, level, MobSpawnType.CHUNK_GENERATION)) {
            return false;
        }
        EventHooks.finalizeMobSpawn(
                mob, level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.CHUNK_GENERATION, null);
        level.addFreshEntityWithPassengers(mob);
        return true;
    }

    private static BlockPos getTopNonCollidingPos(ServerLevel level, EntityType<?> type, int x, int z) {
        int y = level.getHeight(SpawnPlacements.getHeightmapType(type), x, z);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
        if (level.dimensionType().hasCeiling()) {
            do {
                pos.move(Direction.DOWN);
            } while (!level.getBlockState(pos).isAir());
            do {
                pos.move(Direction.DOWN);
            } while (level.getBlockState(pos).isAir() && pos.getY() > level.getMinBuildHeight());
        }
        return SpawnPlacements.getPlacementType(type).adjustSpawnPosition(level, pos.immutable());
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

    /** Land animals a player plausibly owns, retained for op-only calibration reports. */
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
