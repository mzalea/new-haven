package com.newhaven.tempo;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Entry point. Tempo is entirely server-side: it registers a config, one serialized attachment
 * (gestation), and the game-bus event handlers that scale vanilla timers underneath everything
 * else in the pack. Most levers are NeoForge events; bamboo/kelp/vine growth fires no event, so
 * those alone are throttled by the {@code stalk} mixins in {@code com.newhaven.tempo.mixin}.
 */
@Mod(TempoMod.MOD_ID)
public final class TempoMod {

    public static final String MOD_ID = "tempo";

    public TempoMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, TempoConfig.SPEC);
        TempoAttachments.ATTACHMENTS.register(modBus);

        // Rebuild the resolved tuning whenever our config loads or is edited+reloaded.
        modBus.addListener((ModConfigEvent.Loading event) -> reloadIfOurs(event.getConfig()));
        modBus.addListener((ModConfigEvent.Reloading event) -> reloadIfOurs(event.getConfig()));

        // The three timers ride game-bus events, not the mod bus.
        NeoForge.EVENT_BUS.register(TempoEvents.class);
    }

    private static void reloadIfOurs(ModConfig config) {
        if (config.getSpec() == TempoConfig.SPEC) {
            TempoTuning.reload();
        }
    }
}
