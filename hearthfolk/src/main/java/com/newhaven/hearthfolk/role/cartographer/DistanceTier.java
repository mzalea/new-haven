package com.newhaven.hearthfolk.role.cartographer;

import java.util.Optional;

/**
 * The three sea-chart distance bands (spec §5.5, behaviors §3.8): near wrecks,
 * mid-range coastal ruins, far ocean monuments. The tier sets the default
 * {@code /locate} search radius (in chunks) — a chart datapack row may override
 * it, but the tier keeps the launch targets honest about how far each lead
 * reaches against the pack's widened structure spacing (spec §5.5.2).
 *
 * <p>Pure and Minecraft-free so it unit-tests with the codec.
 */
public enum DistanceTier {
    NEAR(50),
    MID(100),
    FAR(150);

    private final int defaultSearchChunks;

    DistanceTier(int defaultSearchChunks) {
        this.defaultSearchChunks = defaultSearchChunks;
    }

    /** Default {@code findNearestMapStructure} radius in chunks for this tier. */
    public int defaultSearchChunks() {
        return defaultSearchChunks;
    }

    /** Parse a lowercase tier name, or empty if it names no tier. */
    public static Optional<DistanceTier> byName(String name) {
        for (DistanceTier tier : values()) {
            if (tier.name().equalsIgnoreCase(name)) {
                return Optional.of(tier);
            }
        }
        return Optional.empty();
    }
}
