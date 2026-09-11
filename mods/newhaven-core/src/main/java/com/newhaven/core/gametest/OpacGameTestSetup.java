package com.newhaven.core.gametest;

import com.newhaven.core.NewHavenCoreMod;
import java.lang.reflect.Field;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.Services;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

/** OPAC expects the profile cache that ordinary servers supply; vanilla GameTestServer uses NO_SERVICES. */
@EventBusSubscriber(modid = NewHavenCoreMod.MOD_ID)
public final class OpacGameTestSetup {
    private OpacGameTestSetup() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void provideTestProfileCache(ServerAboutToStartEvent event) {
        if (!(event.getServer() instanceof GameTestServer server) || server.getProfileCache() != null) {
            return;
        }
        try {
            // Test-world-only fixture: no launcher account cache and no auth/network service.
            Field field = MinecraftServer.class.getDeclaredField("services");
            field.setAccessible(true);
            Services original = (Services) field.get(server);
            GameProfileCache cache = new GameProfileCache(original.profileRepository(),
                    server.getWorldPath(LevelResource.ROOT).resolve("gametest-usercache.json").toFile());
            field.set(server, new Services(original.sessionService(), original.servicesKeySet(),
                    original.profileRepository(), cache));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot provide OPAC's GameTest profile cache", e);
        }
    }
}
