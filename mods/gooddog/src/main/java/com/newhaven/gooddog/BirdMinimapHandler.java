package com.newhaven.gooddog;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import xaero.common.XaeroMinimapSession;
import xaero.common.minimap.waypoints.WaypointSet;

/** Loaded only on the physical client, with Xaero present. All mutations run on the client thread. */
public final class BirdMinimapHandler {
    private static final BirdMinimapMarkers MARKERS = new BirdMinimapMarkers();

    public static void register(PayloadRegistrar registrar) {
        registrar.playToClient(BirdDetectionPayload.TYPE, BirdDetectionPayload.STREAM_CODEC, (p, c) ->
                c.enqueueWork(() -> {
                    // An old connection's queued work must not populate a new world's map.
                    if (c.listener() != Minecraft.getInstance().getConnection()) return;
                    updateContext();
                    MARKERS.detect(p, System.nanoTime());
                }));
        registrar.playToClient(BirdDetectionClearPayload.TYPE, BirdDetectionClearPayload.STREAM_CODEC, (p, c) ->
                c.enqueueWork(() -> {
                    if (c.listener() != Minecraft.getInstance().getConnection()) return;
                    updateContext();
                    MARKERS.clear(p);
                }));
        NeoForge.EVENT_BUS.addListener(BirdMinimapHandler::tick);
        NeoForge.EVENT_BUS.addListener(BirdMinimapHandler::logout);
    }

    private static void tick(ClientTickEvent.Post event) {
        updateContext();
        MARKERS.expire(System.nanoTime());
    }

    private static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        MARKERS.context(null, null, null);
    }

    private static void updateContext() {
        var level = Minecraft.getInstance().level;
        MARKERS.context(level, level == null ? null : level.dimension().location(),
                level == null ? null : currentSet());
    }

    private static WaypointSet currentSet() {
        var session = XaeroMinimapSession.getCurrentSession();
        if (session == null || session.getWaypointsManager() == null) return null;
        var world = session.getWaypointsManager().getCurrentWorld();
        var level = Minecraft.getInstance().level;
        return world == null || level == null || !level.dimension().equals(world.getDimId())
                ? null : world.getCurrentSet();
    }

    private BirdMinimapHandler() {}
}
