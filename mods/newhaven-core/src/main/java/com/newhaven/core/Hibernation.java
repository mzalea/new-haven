package com.newhaven.core;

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
        // getPlayerCount() is server-wide (all dimensions), so we only hibernate when the entire
        // server is empty — a player in the Nether still keeps the Overworld ticking.
        return server.getPlayerCount() == 0;
    }

    private Hibernation() {}
}
