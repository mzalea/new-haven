package com.newhaven.gooddog;

import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the marker-identification logic used by {@link BirdMinimapHandler}.
 *
 * <p>{@link BirdDetectionPayload} and {@link BirdDetectionClearPayload} implement
 * {@code CustomPacketPayload} (a Minecraft interface) and cannot be constructed in a Minecraft-free
 * unit test; codec round-trips and detection/clear dispatch are verified by the GameTest (see
 * {@code mods/newhaven-core/src/main/java/com/newhaven/core/gametest/}) and the field integration
 * test described in the PR.
 */
class BirdDetectionPayloadTest {

    // --- Marker identification constants ---

    @Test
    void markerNameNonNull() {
        assertNotNull(BirdMinimapHandler.MARKER_NAME);
    }

    @Test
    void markerNameNonEmpty() {
        assertFalse(BirdMinimapHandler.MARKER_NAME.isEmpty());
    }

    // --- Marker removal filter (simulates BirdMinimapHandler.onDetection / onClear logic) ---

    @Test
    void filterRemovesBirdMarkerOnly() {
        // One bird detection marker (temporary) among user waypoints — only it is removed.
        ArrayList<MockWaypoint> list = new ArrayList<>();
        list.add(new MockWaypoint("My home", false));
        list.add(new MockWaypoint(BirdMinimapHandler.MARKER_NAME, true));
        list.add(new MockWaypoint("Shop", false));

        list.removeIf(w -> BirdMinimapHandler.MARKER_NAME.equals(w.name) && w.temporary);

        assertEquals(2, list.size());
        assertTrue(list.stream().noneMatch(w -> w.temporary));
    }

    @Test
    void filterLeavesUserWaypointWithSameName() {
        // A user who manually named a waypoint with the same string should not lose it.
        ArrayList<MockWaypoint> list = new ArrayList<>();
        list.add(new MockWaypoint(BirdMinimapHandler.MARKER_NAME, false)); // not temporary
        list.add(new MockWaypoint(BirdMinimapHandler.MARKER_NAME, true));  // bird detection

        list.removeIf(w -> BirdMinimapHandler.MARKER_NAME.equals(w.name) && w.temporary);

        assertEquals(1, list.size());
        assertFalse(list.get(0).temporary);
    }

    @Test
    void filterOnEmptyListIsNoop() {
        ArrayList<MockWaypoint> list = new ArrayList<>();
        assertDoesNotThrow(() ->
                list.removeIf(w -> BirdMinimapHandler.MARKER_NAME.equals(w.name) && w.temporary));
        assertTrue(list.isEmpty());
    }

    @Test
    void filterRemovesAllTemporaryBirdMarkers() {
        // Multiple scan-cycles could have added several markers — all are cleared.
        ArrayList<MockWaypoint> list = new ArrayList<>();
        list.add(new MockWaypoint(BirdMinimapHandler.MARKER_NAME, true));
        list.add(new MockWaypoint(BirdMinimapHandler.MARKER_NAME, true));
        list.add(new MockWaypoint("Chest", false));

        list.removeIf(w -> BirdMinimapHandler.MARKER_NAME.equals(w.name) && w.temporary);

        assertEquals(1, list.size());
        assertEquals("Chest", list.get(0).name);
    }

    /** Minimal stand-in for a Xaero {@code Waypoint} — tests the filter logic without real Xaero classes. */
    private record MockWaypoint(String name, boolean temporary) {}
}
