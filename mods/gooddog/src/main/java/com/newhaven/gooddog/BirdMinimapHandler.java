package com.newhaven.gooddog;

import java.util.ArrayList;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import xaero.common.XaeroMinimapSession;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.common.minimap.waypoints.WaypointSet;
import xaero.common.minimap.waypoints.WaypointWorld;
import xaero.common.minimap.waypoints.WaypointsManager;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.WaypointPurpose;

/**
 * Client-side handlers for bird-detection minimap markers. One temporary {@code "nh:bird"} waypoint
 * marks the nearest detected threat; it is replaced on the next detection scan and removed entirely
 * when the bird is parked, recalled, or the scan finds nothing. Temporary waypoints are in-memory
 * only — they do not persist to disk and do not appear in the player's saved waypoint list.
 *
 * <p>This class references Xaero's Minimap API directly; it is only loaded (via the
 * {@link GoodDogMod#registerPayloads} registrar guard) when Xaero is present at runtime.
 */
public final class BirdMinimapHandler {

    static final String MARKER_NAME = "Bird!";

    private BirdMinimapHandler() {}

    public static void onDetection(BirdDetectionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            WaypointSet set = currentSet();
            if (set == null) return;
            ArrayList<Waypoint> list = set.getList();
            // Replace any existing bird marker so each scan yields at most one.
            list.removeIf(w -> MARKER_NAME.equals(w.getName()) && w.isTemporary());
            // yIncluded=true keeps the Y coord for accurate map-click navigation.
            Waypoint wp = new Waypoint(payload.x(), payload.y(), payload.z(),
                    MARKER_NAME, "!", WaypointColor.RED, WaypointPurpose.NORMAL, true, true);
            list.add(wp);
            GoodDogMod.LOGGER.debug("[bird] detection marker at ({}, {}, {}) count={}",
                    payload.x(), payload.y(), payload.z(), payload.count());
        });
    }

    public static void onClear(BirdDetectionClearPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            WaypointSet set = currentSet();
            if (set == null) return;
            set.getList().removeIf(w -> MARKER_NAME.equals(w.getName()) && w.isTemporary());
            GoodDogMod.LOGGER.debug("[bird] detection markers cleared");
        });
    }

    private static WaypointSet currentSet() {
        XaeroMinimapSession session = XaeroMinimapSession.getCurrentSession();
        if (session == null) return null;
        WaypointsManager wm = session.getWaypointsManager();
        if (wm == null) return null;
        WaypointWorld world = wm.getCurrentWorld();
        if (world == null) return null;
        return world.getCurrentSet();
    }
}
