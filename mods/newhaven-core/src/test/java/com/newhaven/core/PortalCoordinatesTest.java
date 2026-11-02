package com.newhaven.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PortalCoordinatesTest {
    @Test
    void scalesAroundConfiguredOrigin() {
        assertEquals(1875.0, PortalCoordinates.scale(15000.0, 15000.0, 1875.0, 8.0));
        assertEquals(-6125.0, PortalCoordinates.scale(14000.0, 15000.0, 1875.0, 8.0));
        assertEquals(14000.0, PortalCoordinates.scale(-6125.0, 1875.0, 15000.0, 1.0 / 8.0));
    }

    @Test
    void originDoesNotMove() {
        assertEquals(1875.0, PortalCoordinates.scale(15000.0, 15000.0, 1875.0, 8.0));
        assertEquals(15000.0, PortalCoordinates.scale(1875.0, 1875.0, 15000.0, 1.0 / 8.0));
    }
}
