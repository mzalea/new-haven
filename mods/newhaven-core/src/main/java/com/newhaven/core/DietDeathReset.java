package com.newhaven.core;

import net.appleseed.appleseed.common.capability.DietData;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Zeroes a player's Diet: AppleSeed nutrition when they respawn after dying, so death costs the
 * well-fed bonuses and the diet has to be rebuilt from scratch. AppleSeed's own {@code keepNutritions}
 * gamerule only falls back to its 50% default, so this sets each of the five groups to a hard 0 instead.
 * Fires on {@link PlayerEvent.PlayerRespawnEvent} (after the new player is fully set up, so it wins over
 * any attachment copy) and skips a return-from-the-End, which is a respawn but not a death.
 *
 * <p>References the AppleSeed API directly, so {@link NewHavenCoreMod} registers it only when AppleSeed
 * is loaded — the AppleSeed-free GameTest and any pack without the mod never class-load it.
 */
public final class DietDeathReset {

    /** The five AppleSeed nutrient groups the pack uses. */
    private static final String[] GROUPS = {"grains", "fruits", "vegetables", "proteins", "sugars"};

    private DietDeathReset() {}

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.isEndConquered() || !NewHavenCoreConfig.DIET_RESET_ON_DEATH_ENABLED.get()) {
            return; // returning from the End is not a death; feature can be disabled
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        for (String group : GROUPS) {
            DietData.setValue(player, group, 0.0f);
        }
    }
}
