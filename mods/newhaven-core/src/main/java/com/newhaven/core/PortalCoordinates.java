package com.newhaven.core;

/** Affine portal-coordinate scaling between corresponding pivots in two dimensions. */
public final class PortalCoordinates {
    private PortalCoordinates() {
    }

    public static double scale(double coordinate, double sourceOrigin, double destinationOrigin, double scale) {
        return destinationOrigin + (coordinate - sourceOrigin) * scale;
    }
}
