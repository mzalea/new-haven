package com.newhaven.core;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Gentle night wolf-pack encounter. Rarely, at night in a forest, 2-3 wolves already angry at a nearby
 * player appear a couple dozen blocks out and press in — occasional drama for the frontier, not a siege
 * (prod census 2026-08-25: effectively zero predator encounters anywhere players actually live).
 *
 * <p>One roll per player per night, at {@code nightly_chance}. Spawn positions are 24-40 blocks out,
 * never inside an OPAC-claimed chunk ({@link OpacBridge}), on valid ground. The spawn deliberately
 * skips the registered wolf spawn rule — it requires daylight ({@code isBrightEnoughToSpawn}), which a
 * night encounter can never satisfy — and uses {@link MobSpawnType#EVENT} with position/obstruction
 * checks only.
 *
 * <p>Vanilla animals never distance-despawn, so pack wolves carry the serialized
 * {@code WOLF_ENCOUNTER} marker and are culled at first clear daylight unless a player has since made
 * one theirs (tamed/named/leashed/fed — anything {@code !isWild()}): befriending a night wolf keeps it.
 * Overworld only; server-side; config-gated.
 */
public final class NightWolfPackEvents {

    /** ~10 s between checks — the ThrasherSpawnEvents cadence; a nightly ambience beat needs no more. */
    private static final int CHECK_INTERVAL = 200;

    /** 30-50 s of anger — long enough to arrive and press the player; vanilla's 20-39 s reads as a fizzle. */
    private static final int ANGER_TICKS_BASE = 600;
    private static final int ANGER_TICKS_SPREAD = 400;

    /** Night index (dayTime/24000) each player last rolled, so a pack can appear at most once a night. */
    private static final Map<UUID, Long> ROLLED_NIGHT = new HashMap<>();

    private NightWolfPackEvents() {}

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!NewHavenCoreConfig.WOLF_ENCOUNTER_ENABLED.get()) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % CHECK_INTERVAL != 0) {
            return;
        }
        ServerLevel level = server.overworld();
        if (!level.isNight()) {
            cullAtDawn(level);
            return;
        }
        long night = level.getDayTime() / 24_000L;
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || ROLLED_NIGHT.getOrDefault(player.getUUID(), -1L) == night) {
                continue;
            }
            if (!inForest(level, player)) {
                continue; // no roll consumed — the night still owes them one if they enter a forest
            }
            ROLLED_NIGHT.put(player.getUUID(), night);
            if (level.getRandom().nextDouble() < NewHavenCoreConfig.WOLF_ENCOUNTER_NIGHTLY_CHANCE.get()) {
                spawnPack(level, player);
            }
        }
    }

    static boolean inForest(ServerLevel level, ServerPlayer player) {
        var biome = level.getBiome(player.blockPosition());
        return biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA);
    }

    /**
     * Fade unengaged packs at first clear daylight: marked wolves that are still wild are removed. A
     * wolf a player tamed, named, leashed, or fed ({@code !isWild()}) is theirs now and stays.
     */
    public static void cullAtDawn(ServerLevel level) {
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof Wolf wolf
                    && wolf.getData(NewHavenCoreAttachments.WOLF_ENCOUNTER)
                    && RepopCalibrationCommands.isWild(wolf)) {
                wolf.discard();
            }
        }
    }

    /**
     * Place one pack around {@code player}: an anchor position 24-40 blocks out (up to 8 attempts, never
     * in an OPAC-claimed chunk), then the rest clustered within a few blocks of the anchor. Every wolf
     * spawns already angry at the player. Returns how many were actually placed (0 when no valid ground
     * was found — dense canopy or claimed land; the night's roll is spent either way).
     */
    public static int spawnPack(ServerLevel level, ServerPlayer player) {
        RandomSource random = level.getRandom();
        int min = NewHavenCoreConfig.WOLF_ENCOUNTER_MIN_DISTANCE.get();
        int max = Math.max(min, NewHavenCoreConfig.WOLF_ENCOUNTER_MAX_DISTANCE.get());
        int packMin = NewHavenCoreConfig.WOLF_ENCOUNTER_PACK_MIN.get();
        int packMax = Math.max(packMin, NewHavenCoreConfig.WOLF_ENCOUNTER_PACK_MAX.get());
        int pack = packMin + random.nextInt(packMax - packMin + 1);

        Wolf anchor = null;
        for (int attempt = 0; anchor == null && attempt < 8; attempt++) {
            float angle = random.nextFloat() * Mth.TWO_PI;
            int dist = min + random.nextInt(max - min + 1);
            int x = player.getBlockX() + Math.round(Mth.cos(angle) * dist);
            int z = player.getBlockZ() + Math.round(Mth.sin(angle) * dist);
            anchor = spawnAngryWolf(level, x, z, player);
        }
        if (anchor == null) {
            return 0;
        }
        int placed = 1;
        BlockPos base = anchor.blockPosition();
        while (placed < pack) {
            Wolf member = null;
            for (int attempt = 0; member == null && attempt < 6; attempt++) {
                int x = base.getX() + random.nextInt(9) - 4;
                int z = base.getZ() + random.nextInt(9) - 4;
                member = spawnAngryWolf(level, x, z, player);
            }
            if (member == null) {
                break;
            }
            placed++;
        }
        return placed;
    }

    private static Wolf spawnAngryWolf(ServerLevel level, int x, int z, ServerPlayer player) {
        if (OpacBridge.isChunkClaimed(level, new ChunkPos(new BlockPos(x, 0, z)))) {
            return null; // never inside claimed land
        }
        BlockPos pos = groundPos(level, x, z);
        EntityType<Wolf> type = EntityType.WOLF;
        if (!SpawnPlacements.isSpawnPositionOk(type, level, pos)
                || !level.noCollision(type.getSpawnAABB(x + 0.5, pos.getY(), z + 0.5))) {
            return null;
        }
        Wolf wolf = type.create(level);
        if (wolf == null) {
            return null;
        }
        RandomSource random = level.getRandom();
        wolf.moveTo(x + 0.5, pos.getY(), z + 0.5, random.nextFloat() * 360.0F, 0.0F);
        if (!EventHooks.checkSpawnPosition(wolf, level, MobSpawnType.EVENT)) {
            return null;
        }
        EventHooks.finalizeMobSpawn(
                wolf, level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null);
        wolf.setData(NewHavenCoreAttachments.WOLF_ENCOUNTER, true);
        wolf.setPersistentAngerTarget(player.getUUID());
        wolf.setRemainingPersistentAngerTime(ANGER_TICKS_BASE + random.nextInt(ANGER_TICKS_SPREAD));
        wolf.setTarget(player);
        level.addFreshEntityWithPassengers(wolf);
        return wolf;
    }

    /** Surface position for a land spawn, mirroring the repopulation land path's heightmap flow. */
    private static BlockPos groundPos(ServerLevel level, int x, int z) {
        int y = level.getHeight(SpawnPlacements.getHeightmapType(EntityType.WOLF), x, z);
        BlockPos pos = new BlockPos(x, y, z);
        BlockPos adjusted = SpawnPlacements.getPlacementType(EntityType.WOLF)
                .adjustSpawnPosition(level, pos);
        return adjusted != null ? adjusted : pos;
    }
}
