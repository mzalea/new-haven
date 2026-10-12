package com.newhaven.core;

import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Empty-server hibernation gate. Called from {@code ServerLevelHibernationMixin} at the head of
 * every {@code ServerLevel.tick}: when no players are online anywhere on the server, the whole
 * per-level simulation is skipped, which freezes dayTime, entities and random ticks together. The
 * {@link MinecraftServer} loop keeps running (networking / keepalive), so a joining player resumes
 * the world on the next tick.
 */
public final class Hibernation {

    /** True when this level's tick should be skipped this server tick. */
    public static boolean shouldSkip(ServerLevel level) {
        if (!NewHavenCoreConfig.HIBERNATION_ENABLED.get()) {
            return false;
        }
        MinecraftServer server = level.getServer();
        // The GameTest server never has players; frozen game time would stall every delayed test
        // and its timeout, so the run spins forever. Tests always tick.
        if (server instanceof GameTestServer) {
            return false;
        }
        // getPlayerCount() is server-wide (all dimensions), so we only hibernate when the entire
        // server is empty — a player in the Nether still keeps the Overworld ticking.
        return server.getPlayerCount() == 0;
    }

    /**
     * While hibernating, true when we should still drive chunk generation for a live Chunky pregen
     * task on this level. The mixin then runs only {@code getChunkSource().tick(hasTimeLeft, false)}
     * — chunks generate while dayTime, seasons, crops, weather and spawning stay frozen (they live
     * in the cancelled remainder of {@code ServerLevel.tick}). Off when Chunky isn't running here.
     */
    public static boolean drivePregen(ServerLevel level) {
        return NewHavenCoreConfig.CHUNKY_AUTOPAUSE_ENABLED.get()
                && ChunkyBridge.isLoaded()
                && ChunkyBridge.isRunning(level);
    }

    private Hibernation() {}
}
