package com.newhaven.core;

import com.mojang.logging.LogUtils;
import net.appleseed.appleseed.common.capability.DietData;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

/**
 * The only class that touches the Diet: AppleSeed API for the status-icon feedback, so it is
 * class-loaded solely when AppleSeed is present — {@link NewHavenCoreMod} calls {@link #register()} from
 * common setup behind a {@code ModList.isLoaded("appleseed")} guard, keeping the AppleSeed-free GameTest
 * server (and any pack without the mod) free of {@code NoClassDefFoundError}.
 *
 * <p>Once a second it reconciles each online player's five {@link DietStatusEffects} markers to their
 * synced nutrition: a group at or above the 60% reward floor shows its icon, below it clears. A poll
 * rather than AppleSeed's change hook so the icons self-heal across login, respawn, a milk bucket, or
 * any missed edge — reading five floats per player per second is negligible.
 */
public final class DietStatusSync {

    private static final Logger LOG = LogUtils.getLogger();

    /** Reconcile cadence. Nutrition drifts slowly, so once a second is invisible latency and cheap. */
    private static final int RECONCILE_INTERVAL_TICKS = 20;

    private DietStatusSync() {}

    /** Wire the reconcile to the server tick bus. Call once, only when AppleSeed is loaded. */
    static void register() {
        NeoForge.EVENT_BUS.register(DietStatusSync.class);
        LOG.info("Diet perk feedback wired to AppleSeed (per-group well-fed status icons active)");
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!NewHavenCoreConfig.DIET_FEEDBACK_ENABLED.get()) {
            return;
        }
        var server = event.getServer();
        if (server.getTickCount() % RECONCILE_INTERVAL_TICKS != 0) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            for (String group : DietPerks.GROUPS) {
                if (DietPerks.nourished(DietData.getValue(player, group))) {
                    DietStatusEffects.apply(player, group);
                } else {
                    DietStatusEffects.clear(player, group);
                }
            }
        }
    }
}
