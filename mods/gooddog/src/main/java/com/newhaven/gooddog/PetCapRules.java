package com.newhaven.gooddog;

/**
 * Pure active-follower cap decisions — MC-free for unit testing.
 *
 * <p>The cap governs how many companions actively follow (not sitting) at once, across
 * wolves ({@link ModAttachments#DOG_ROSTER}, HOME+active) and non-wolf companions
 * ({@link ModAttachments#PET_ROSTER}, active). Parked (sitting) companions free their
 * slot without being dismissed. There is no cap on how many companions a player may own.
 */
public final class PetCapRules {

    /** One more companion can become active while the combined active count is below the cap. */
    public static boolean canActivate(int activeDogs, int activePets, int cap) {
        return (activeDogs + activePets) < cap;
    }

    public static boolean atActiveCap(int activeDogs, int activePets, int cap) {
        return (activeDogs + activePets) >= cap;
    }

    public static int activeCount(int activeDogs, int activePets) {
        return activeDogs + activePets;
    }

    private PetCapRules() {}
}
