package com.newhaven.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class PolygonBorderTest {
    @Test
    void emptyListMeansUnrestricted() {
        assertNull(PolygonBorder.parse(List.of()));
    }

    @Test
    void blockCoordinatesRemainLiteralAndBoundaryCountsInside() {
        PolygonBorder border = PolygonBorder.parse(List.of("-1,-1", "1,-1", "1,1", "-1,1"));
        assertTrue(border.contains(0, 0));
        assertTrue(border.contains(1, 0));
        assertFalse(border.contains(1.01, 0));
        assertEquals(-1.0, border.vertices().getFirst().x());
    }

    @Test
    void concavePolygonAllowsArmsButRejectsCutout() {
        PolygonBorder border = PolygonBorder.parse(List.of(
                "-3,-1", "-1,-1", "-1,-3", "1,-3", "1,-1", "3,-1",
                "3,1", "1,1", "1,3", "-1,3", "-1,1", "-3,1"));
        assertTrue(border.contains(0, 2.5));
        assertTrue(border.contains(2.5, 0));
        assertFalse(border.contains(2.5, 2.5));
    }

    @Test
    void clampReturnsInteriorPointOnNearestEdge() {
        PolygonBorder border = PolygonBorder.parse(List.of("0,0", "10,0", "10,10", "0,10"));
        PolygonBorder.Point point = border.clamp(20, 8);
        assertTrue(border.contains(point.x(), point.z()));
        assertTrue(point.x() <= 10.0);
        assertEquals(8.0, point.z(), 0.001);
    }

    @Test
    void rejectsBrokenLoops() {
        assertThrows(IllegalArgumentException.class,
                () -> PolygonBorder.parse(List.of("0,0", "1,1")));
        assertThrows(IllegalArgumentException.class,
                () -> PolygonBorder.parse(List.of("0,0", "2,2", "0,2", "2,0")));
        assertThrows(IllegalArgumentException.class,
                () -> PolygonBorder.parse(List.of("0,0", "2,0", "2,2", "0,0")));
    }
}
