package com.newhaven.sleepatdusk;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Entry point. Sleep at Dusk is entirely server-side and event-driven: it registers a config and a
 * single game-bus handler ({@link SleepEvents}) that settles passive mobs at dusk and wakes them at
 * dawn. No mixins, no client code path, no world data — the trigger rides the level tick.
 */
@Mod(SleepAtDuskMod.MOD_ID)
public final class SleepAtDuskMod {

    public static final String MOD_ID = "sleepatdusk";

    public SleepAtDuskMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, SleepConfig.SPEC);
        // The dusk/dawn behavior rides the game bus, not the mod bus.
        NeoForge.EVENT_BUS.register(SleepEvents.class);
    }
}
