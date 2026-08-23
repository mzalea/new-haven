package com.newhaven.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Chunk-load growth catch-up. Crops in a reloaded chunk are replayed forward by however much in-game
 * time passed while the chunk was unloaded; baby animals + breed cooldowns are aged the same gap.
 * Because crop catch-up replays the block's own {@code randomTick}, Tempo's rate and Serene Seasons'
 * season-pause apply automatically. See {@link Catchup} for the math and {@link NewHavenCoreAttachments}
 * for the clocks.
 */
public final class CatchupEvents {

    /** Crops that catch up on chunk load — populated by the newhaven-crops datapack. */
    public static final TagKey<Block> CATCHUP_CROPS = TagKey.create(
            Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(NewHavenCoreMod.MOD_ID, "catchup_crops"));

    private CatchupEvents() {}

    // --- crops (chunk attachment) ----------------------------------------------------------

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!NewHavenCoreConfig.CATCHUP_ENABLED.get()) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) {
            return;
        }
        long now = level.getDayTime();
        long stored = chunk.getData(NewHavenCoreAttachments.CHUNK_LAST_DAY);
        chunk.setData(NewHavenCoreAttachments.CHUNK_LAST_DAY, now); // re-stamp regardless
        if (stored == NewHavenCoreAttachments.UNSTAMPED) {
            return; // first load ever — no phantom catch-up
        }
        long delta = now - stored;
        if (delta <= 0) {
            return;
        }
        int rts = level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING);
        int reps = Catchup.expectedRandomTicks(delta, rts, NewHavenCoreConfig.CATCHUP_MAX_TICKS.get());
        if (reps <= 0) {
            return;
        }
        catchUpCrops(level, chunk, reps);
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) {
            return;
        }
        // Stamp "now" so the next load's gap is exactly the unloaded span.
        chunk.setData(NewHavenCoreAttachments.CHUNK_LAST_DAY, level.getDayTime());
    }

    private static void catchUpCrops(ServerLevel level, LevelChunk chunk, int reps) {
        int minSection = chunk.getMinSection();
        LevelChunkSection[] sections = chunk.getSections();
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            // Palette-level short-circuit: skip whole sections that can't contain a catch-up crop.
            if (section.hasOnlyAir() || !section.maybeHas(s -> s.is(CATCHUP_CROPS))) {
                continue;
            }
            int baseY = SectionPos.sectionToBlockCoord(minSection + i);
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        if (!section.getBlockState(x, y, z).is(CATCHUP_CROPS)) {
                            continue;
                        }
                        pos.set(baseX + x, baseY + y, baseZ + z);
                        replayGrowth(level, pos.immutable(), reps);
                    }
                }
            }
        }
    }

    /** Replay a crop's own randomTick up to {@code reps} times, stopping once it's fully grown. */
    public static void replayGrowth(ServerLevel level, BlockPos pos, int reps) {
        for (int k = 0; k < reps; k++) {
            BlockState state = level.getBlockState(pos);
            if (!state.is(CATCHUP_CROPS)) {
                return;
            }
            if (state.getBlock() instanceof BonemealableBlock b && !b.isValidBonemealTarget(level, pos, state)) {
                return; // fully grown — further replays are no-ops
            }
            if (state.isRandomlyTicking()) {
                state.randomTick(level, pos, level.random);
            } else {
                return;
            }
        }
    }

    // --- animals (per-entity attachment) ---------------------------------------------------

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof AgeableMob mob) || mob.level().isClientSide()) {
            return;
        }
        // Every tick keeps already-simulated loaded time out of the next unloaded gap. Keep stamping
        // while disabled so re-enabling catch-up cannot retroactively age animals for disabled time.
        mob.setData(NewHavenCoreAttachments.ANIMAL_LAST_GAME_TIME, mob.level().getGameTime());
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof AgeableMob mob)) {
            return;
        }
        if (NewHavenCoreConfig.CATCHUP_ENABLED.get()) {
            catchUpAnimal(mob, level.getGameTime(),
                    NewHavenCoreConfig.CATCHUP_BABY_GROWTH_MULT.get(),
                    NewHavenCoreConfig.CATCHUP_BREED_COOLDOWN_MULT.get());
        } else {
            mob.setData(NewHavenCoreAttachments.ANIMAL_LAST_GAME_TIME, level.getGameTime());
        }
    }

    /** Catch an animal up from its serialized server clock, then stamp it even if the gap is invalid. */
    public static void catchUpAnimal(AgeableMob mob, long now, double babyMultiplier, double cooldownMultiplier) {
        long stored = mob.getData(NewHavenCoreAttachments.ANIMAL_LAST_GAME_TIME);
        mob.setData(NewHavenCoreAttachments.ANIMAL_LAST_GAME_TIME, now);
        ageForGap(mob, Catchup.elapsedGameTicks(now, stored), babyMultiplier, cooldownMultiplier);
    }

    /** Age a mob toward adult / breed-ready by a {@code delta}-tick gap at the matching Tempo rate. */
    public static void ageForGap(AgeableMob mob, long delta, double babyMultiplier, double cooldownMultiplier) {
        if (delta <= 0) {
            return;
        }
        int age = mob.getAge();
        double multiplier = age < 0 ? babyMultiplier : cooldownMultiplier;
        int step = Catchup.ageStep(delta, multiplier);
        mob.setAge(Catchup.ageTowardZero(age, step));
    }
}
