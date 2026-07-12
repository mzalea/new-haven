package com.newhaven.sleepatdusk;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * The whole mod in one game-bus handler: each server-level tick, decide whether it is dusk and, on
 * the first settle tick per day per chunk, settle the covered passive mobs in that chunk; at dawn,
 * wake them all. Server-driven — a {@link LevelTickEvent.Post} only fires for a {@link ServerLevel},
 * and goals only run server-side, so nothing here needs a client code path.
 *
 * <p>Cheap by construction: the entity sweep runs at most once per {@link #SWEEP_INTERVAL} ticks and
 * only while inside the settle window with at least one kind enabled; a vanilla-neutral config
 * ({@link SleepSettings#anyEnabled()} false) skips the sweep entirely.
 */
public final class SleepEvents {

    /** How often (in ticks) to re-sweep for newly-loaded chunks during the night. */
    private static final int SWEEP_INTERVAL = 20;

    /**
     * Per-dimension night state. {@code settledChunks} holds the chunk keys already settled this
     * night; it is cleared at dawn and whenever the day index advances, so it is effectively the
     * "chunk+day" set the brief describes without packing two longs into one.
     */
    private static final Map<ResourceKey<Level>, LevelSleepState> STATE = new HashMap<>();

    private SleepEvents() {}

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        SleepSettings settings = SleepConfig.snapshot();
        LevelSleepState state = STATE.computeIfAbsent(level.dimension(), k -> new LevelSleepState());

        long dayTime = level.getDayTime();
        boolean settleNow = settings.anyEnabled() && settings.isSettleTime(dayTime);

        if (settleNow) {
            long day = SleepWindow.dayIndex(dayTime);
            if (day != state.day) {
                state.settledChunks.clear();
                state.day = day;
            }
            boolean justEntered = !state.settling;
            state.settling = true;
            if (justEntered || level.getGameTime() % SWEEP_INTERVAL == 0) {
                sweepSettle(level, settings, state);
            }
        } else if (state.settling) {
            // Dawn (or config turned off / kinds cleared) — wake everything we settled.
            wakeAll(level);
            state.settledChunks.clear();
            state.settling = false;
        }
    }

    /** Settle every covered mob in a chunk not yet settled this night, then mark those chunks. */
    static void sweepSettle(ServerLevel level, SleepSettings settings, LevelSleepState state) {
        List<? extends Mob> mobs = level.getEntities(
                EntityTypeTest.forClass(Mob.class),
                m -> m.isAlive() && m instanceof PathfinderMob && SleepMobs.isCovered(m, settings));
        Set<Long> newlySettled = null;
        for (Mob mob : mobs) {
            long chunkKey = mob.chunkPosition().toLong();
            if (state.settledChunks.contains(chunkKey)) {
                continue;
            }
            SleepMobs.settle((PathfinderMob) mob);
            if (newlySettled == null) {
                newlySettled = new HashSet<>();
            }
            newlySettled.add(chunkKey);
        }
        if (newlySettled != null) {
            state.settledChunks.addAll(newlySettled);
        }
    }

    /** Remove the settle goal from every mob currently running it. */
    static void wakeAll(ServerLevel level) {
        List<? extends Mob> settled = level.getEntities(
                EntityTypeTest.forClass(Mob.class), SleepMobs::isSettled);
        for (Mob mob : settled) {
            SleepMobs.wake(mob);
        }
    }

    /** Test seam: forget all per-level night state (parallel GameTests never rely on this). */
    static void resetState() {
        STATE.clear();
    }

    /** Mutable per-dimension night bookkeeping. */
    static final class LevelSleepState {
        boolean settling;
        long day = Long.MIN_VALUE;
        final Set<Long> settledChunks = new HashSet<>();
    }
}
