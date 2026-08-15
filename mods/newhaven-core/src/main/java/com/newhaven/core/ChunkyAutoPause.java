package com.newhaven.core;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Chunky Auto-Pause: pregeneration runs only while the server is empty. It pauses the instant a
 * player joins and resumes once the server has been empty for {@code resume_delay_seconds} — a
 * debounce so a quick disconnect/reconnect doesn't thrash it. Only tasks THIS feature paused are
 * auto-resumed, so a manual {@code /chunky pause} is respected.
 *
 * <p>Pairs with {@link Hibernation}: while the server is empty with a live pregen task, hibernation
 * drives only the chunk generator, so pregen advances while time / seasons / crops / weather stay
 * frozen. No-op when Chunky isn't installed (see {@link ChunkyBridge}).
 */
public final class ChunkyAutoPause {

    /** Worlds we paused on player join — the exact set we may auto-resume when empty again. */
    private static final Set<String> pausedByUs = new HashSet<>();
    /** Server tick at which to resume, or -1 when no resume is pending. */
    private static long resumeAtTick = -1L;

    private ChunkyAutoPause() {}

    private static boolean active() {
        return NewHavenCoreConfig.CHUNKY_AUTOPAUSE_ENABLED.get() && ChunkyBridge.isLoaded();
    }

    @SubscribeEvent
    public static void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!active()) {
            return;
        }
        MinecraftServer server = event.getEntity().getServer();
        if (server == null) {
            return;
        }
        // A player is here: cancel any pending resume and pause every running pregen task.
        resumeAtTick = -1L;
        for (ServerLevel level : server.getAllLevels()) {
            if (ChunkyBridge.isRunning(level) && ChunkyBridge.pause(level)) {
                pausedByUs.add(level.dimension().location().toString());
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!active()) {
            return;
        }
        MinecraftServer server = event.getEntity().getServer();
        if (server == null || pausedByUs.isEmpty()) {
            return;
        }
        // Arm the debounce; the tick handler only resumes once the server is actually empty, so we
        // don't need to reason about the leaving player still being counted here.
        long delayTicks = (long) NewHavenCoreConfig.CHUNKY_AUTOPAUSE_RESUME_DELAY.get() * 20L;
        resumeAtTick = server.getTickCount() + delayTicks;
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (resumeAtTick < 0L) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (!active() || server.getPlayerCount() > 0) {
            resumeAtTick = -1L;   // players present (or feature off) — abandon the pending resume
            return;
        }
        if (server.getTickCount() < resumeAtTick) {
            return;               // still debouncing
        }
        resumeAtTick = -1L;
        for (ServerLevel level : server.getAllLevels()) {
            if (pausedByUs.contains(level.dimension().location().toString())) {
                ChunkyBridge.resume(level);
            }
        }
        pausedByUs.clear();
    }
}
