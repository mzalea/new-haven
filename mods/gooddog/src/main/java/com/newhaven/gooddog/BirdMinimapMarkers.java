package com.newhaven.gooddog;

import java.util.LinkedHashMap;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.common.minimap.waypoints.WaypointSet;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.WaypointPurpose;

/** One owned marker per bird, bounded even if a server changes its follower cap. */
final class BirdMinimapMarkers {
    static final int MAX_MARKERS = 16;
    private record Marker(Waypoint waypoint, long expiresAt) {}
    private final LinkedHashMap<UUID, Marker> markers = new LinkedHashMap<>();
    private Object world;
    private ResourceLocation dimension;
    private WaypointSet set;

    void context(Object world, ResourceLocation dimension, WaypointSet set) {
        if (this.world != world || this.set != set || !java.util.Objects.equals(this.dimension, dimension)) {
            // Remove from the exact old set, not whatever Xaero now calls current.
            markers.values().forEach(this::remove);
            markers.clear();
            this.world = world;
            this.dimension = dimension;
            this.set = set;
        }
    }

    void detect(BirdDetectionPayload payload, long now) {
        if (set == null || !payload.dimension().equals(dimension)) return;
        clear(new BirdDetectionClearPayload(payload.birdId(), payload.dimension()));
        if (payload.count() <= 0 || payload.ttlTicks() <= 0) return;
        if (markers.size() == MAX_MARKERS) remove(markers.remove(markers.keySet().iterator().next()));
        // Pin JXvcT1hp: boolean 1 = temporary (not saved), boolean 2 = yIncluded.
        Waypoint waypoint = new Waypoint(payload.x(), payload.y(), payload.z(), "Bird!", "!",
                WaypointColor.RED, WaypointPurpose.NORMAL, true, true);
        waypoint.setThirdPartyOrigin(GoodDogMod.rl("bird"));
        set.getList().add(waypoint); // actual current list; no creation event or permanent save
        long ttl = Math.min(payload.ttlTicks(), 2400) * 50_000_000L;
        markers.put(payload.birdId(), new Marker(waypoint, now + ttl));
    }

    void clear(BirdDetectionClearPayload payload) {
        if (payload.dimension().equals(dimension)) remove(markers.remove(payload.birdId()));
    }

    void expire(long now) {
        markers.values().removeIf(marker -> {
            if (now - marker.expiresAt() < 0) return false;
            remove(marker);
            return true;
        });
    }

    private void remove(Marker marker) {
        if (marker != null && set != null) set.getList().removeIf(w -> w == marker.waypoint());
    }
}
