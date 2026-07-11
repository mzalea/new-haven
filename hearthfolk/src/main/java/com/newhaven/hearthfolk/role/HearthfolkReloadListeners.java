package com.newhaven.hearthfolk.role;

import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.role.cartographer.ChartTargetLoader;
import com.newhaven.hearthfolk.role.season.SeasonOverrideLoader;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * Registers Hearthfolk's server-data reload listeners. The stock tables
 * (ruling 2026-07-10 §3.2) and season overrides (behaviors note §5) load from
 * the datapack so pack changes never need a mod rebuild.
 */
@EventBusSubscriber(modid = HearthfolkMod.MOD_ID)
public final class HearthfolkReloadListeners {

    private HearthfolkReloadListeners() {}

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new StockLoader());
        event.addListener(new ChartTargetLoader());
        event.addListener(new SeasonOverrideLoader());
    }
}
