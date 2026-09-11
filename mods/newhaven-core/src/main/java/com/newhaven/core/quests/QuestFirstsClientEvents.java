package com.newhaven.core.quests;

import com.newhaven.core.NewHavenCoreMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** Clears server-owned quest data when the client leaves a connection. */
@EventBusSubscriber(modid = NewHavenCoreMod.MOD_ID, value = Dist.CLIENT)
public final class QuestFirstsClientEvents {

    private QuestFirstsClientEvents() {}

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        QuestFirstsClientCache.clear();
    }
}
