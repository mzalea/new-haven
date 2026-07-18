package com.newhaven.hearthfolk.role.fisher;

import java.util.OptionalInt;

/**
 * Pure spot-qualification + preference logic for {@link LocateFishingSpot}
 * (spec §4.2.2), split into its own Minecraft-free class so it unit-tests on
 * the fast pure-logic gate — the same layer split as {@link FishPlan}. The
 * world scan that samples real blocks and feeds this lives in
 * {@link LocateFishingSpot} and is GameTested.
 */
public final class FishSpotScore {

    /** A qualifying spot needs water at least this many blocks deep beside it. */
    public static final int MIN_WATER_DEPTH = 2;

    /** Preference weight for a plank/fence dock — outranks plain shoreline. */
    public static final int DOCK_SCORE = 100;
    /** Preference weight for a plain shoreline block adjacent to deep water. */
    public static final int SHORE_SCORE = 10;

    private FishSpotScore() {}

    /**
     * Qualification + preference score for a candidate stand block. Returns
     * empty when the block can't be a fishing spot (nothing to stand on, or the
     * adjacent water is too shallow); otherwise a score where a dock (plank or
     * fence) outranks plain shoreline. Docks are a preference, never a
     * requirement (environment contract, behaviors note §1b).
     *
     * @param standable          the block is solid-topped with a passable space above
     * @param dockMaterial       the stand block is a plank or fence (an emergent dock)
     * @param adjacentWaterDepth deepest adjacent water column, in blocks
     */
    public static OptionalInt score(boolean standable, boolean dockMaterial, int adjacentWaterDepth) {
        if (!standable || adjacentWaterDepth < MIN_WATER_DEPTH) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(dockMaterial ? DOCK_SCORE : SHORE_SCORE);
    }
}
