package com.newhaven.villagers;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Swallows right-clicks on villagers so the vanilla merchant screen never opens.
 *
 * <p>{@link PlayerInteractEvent.EntityInteract} fires (on both sides) before
 * {@code Villager#mobInteract}; cancelling it there is what actually keeps the
 * server from opening the trade menu. We do it unconditionally for any villager
 * — professioned or not — because the point is that villagers are scenery until
 * real village content ships. They still wander, breed, and render with tools;
 * they simply cannot be traded with.
 */
@EventBusSubscriber(modid = NewhavenVillagersMod.MOD_ID)
public final class VillagerTradeBlock {
    private VillagerTradeBlock() {}

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getTarget() instanceof Villager) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }
}
