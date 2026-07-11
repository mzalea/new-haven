package com.newhaven.hearthfolk.role;

import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.role.cartographer.ChartTargetLoader;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * Registers Hearthfolk's server-data reload listeners. The stock tables load
 * from the datapack (ruling 2026-07-10 §3.2) so pack changes never need a mod
 * rebuild.
 */
@EventBusSubscriber(modid = HearthfolkMod.MOD_ID)
public final class HearthfolkReloadListeners {

    private HearthfolkReloadListeners() {}

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new StockLoader());
        event.addListener(new ChartTargetLoader());
    }
}
