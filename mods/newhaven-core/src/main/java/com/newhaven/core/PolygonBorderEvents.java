package com.newhaven.core;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Keeps players inside configured polygons; portal code separately clamps its target before travel. */
public final class PolygonBorderEvents {
    private record SafePosition(ResourceKey<Level> dimension, Vec3 position) {
    }

    private static final Map<UUID, SafePosition> LAST_SAFE = new HashMap<>();

    private PolygonBorderEvents() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        PolygonBorders.reload();
        if (NewHavenCoreConfig.SPAWN_AT_PORTAL_ORIGIN.get()) {
            net.minecraft.server.level.ServerLevel overworld = event.getServer().getLevel(Level.OVERWORLD);
            if (overworld != null) {
                int x = NewHavenCoreConfig.PORTAL_ORIGIN_X.get();
                int z = NewHavenCoreConfig.PORTAL_ORIGIN_Z.get();
                int y = overworld.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                overworld.setDefaultSpawnPos(new net.minecraft.core.BlockPos(x, y, z), 0.0F);
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        LAST_SAFE.clear();
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_SAFE.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }

    private static void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, PolygonBorderPayload.forLevel(player.serverLevel()));
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!PolygonBorders.active(player.serverLevel())) return;

        if (PolygonBorders.containsBox(player.serverLevel(), player.getBoundingBox())) {
            if (SafePortalLanding.safe(player.serverLevel(), player, player.position()))
                LAST_SAFE.put(player.getUUID(), new SafePosition(player.level().dimension(), player.position()));
            return;
        }

        SafePosition safe = LAST_SAFE.get(player.getUUID());
        Vec3 destination;
        if (safe != null && safe.dimension().equals(player.level().dimension())
                && PolygonBorders.contains(player.serverLevel(), safe.position().x, safe.position().z)) {
            destination = safe.position();
        } else {
            destination = player.position(); // The landing search clamps and checks the entire body.
        }
        var landing = SafePortalLanding.find(player.serverLevel(), player, destination);
        if (landing.isEmpty()) {
            player.setDeltaMovement(Vec3.ZERO);
            return; // Never force a player into solid blocks, lava, or an unsupported drop.
        }
        destination = landing.get();
        player.stopRiding();
        player.teleportTo(destination.x, destination.y, destination.z);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        LAST_SAFE.put(player.getUUID(), new SafePosition(player.level().dimension(), destination));
    }
}
