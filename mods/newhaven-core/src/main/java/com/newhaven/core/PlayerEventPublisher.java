package com.newhaven.core;

import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.UUID;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.slf4j.Logger;

/**
 * Emits a {@code player_join} event to the pack event outbox when a player logs in.
 *
 * <p>The Discord sidecar listens for this type and flushes any pending delivery-queue messages
 * for the joining player (status updates queued while they were offline). The event carries
 * no data beyond what the envelope already provides (UUID + name), which is all the sidecar
 * needs for the delivery lookup.
 *
 * <p>Writing to the outbox is best-effort: a failed write is logged but does not prevent login.
 * The player will receive queued messages on their next login instead.
 */
@EventBusSubscriber(modid = NewHavenCoreMod.MOD_ID)
public final class PlayerEventPublisher {

    private static final Logger LOGGER = LogUtils.getLogger();

    private PlayerEventPublisher() {}

    @SubscribeEvent
    public static void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!NewHavenCoreConfig.EVENTS_ENABLED.get()) return;
        var player = event.getEntity();
        String line = PackEvents.envelope(
                UUID.randomUUID().toString(),
                System.currentTimeMillis(),
                "player_join",
                player.getUUID().toString(),
                player.getGameProfile().getName(),
                new JsonObject());
        try {
            PackEvents.append(FMLPaths.GAMEDIR.get().resolve(PackEvents.OUTBOX_FILE), line);
        } catch (IOException e) {
            LOGGER.warn("Failed to write player_join event for {} — delivery queue will flush on next login",
                    player.getGameProfile().getName(), e);
        }
    }
}
