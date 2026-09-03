package com.newhaven.core.wildlife;

import com.newhaven.core.NewHavenCoreMod;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * Registers newhaven-core's server-data reload listeners so the wildlife ruleset loads from the
 * datapack and re-applies on every {@code /reload} — no mod rebuild, no restart. Mirrors Hearthfolk's
 * {@code HearthfolkReloadListeners}.
 */
@EventBusSubscriber(modid = NewHavenCoreMod.MOD_ID)
public final class WildlifeReloadListeners {

    private WildlifeReloadListeners() {}

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new WildlifeRulesetLoader());
    }
}
