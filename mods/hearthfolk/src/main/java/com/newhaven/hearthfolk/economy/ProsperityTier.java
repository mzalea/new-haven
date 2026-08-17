package com.newhaven.hearthfolk.economy;

/**
 * Prosperity is treasury milestones spent visibly (spec §3.5): crossing a
 * threshold deepens stand stock and relaxes prices. Thresholds are placeholders
 * (open question §8.2) tuned once the Farmer loop is playable.
 *
 * <p>Stack caps are the Farmer's stand depth (§4.1.4): Hamlet 3 → Haven 9.
 */
public enum ProsperityTier {
    HAMLET(0, 3),
    VILLAGE(100, 5),
    TOWN(300, 7),
    HAVEN(600, 9);

    private final int treasuryThreshold;
    private final int standStacks;

    ProsperityTier(int treasuryThreshold, int standStacks) {
        this.treasuryThreshold = treasuryThreshold;
        this.standStacks = standStacks;
    }

    public int treasuryThreshold() {
        return treasuryThreshold;
    }

    /** Max stacks a single stand holds at this tier. */
    public int standStacks() {
        return standStacks;
    }

    /** Highest tier whose threshold the treasury has reached. Never null. */
    public static ProsperityTier forTreasury(int treasury) {
        ProsperityTier result = HAMLET;
        for (ProsperityTier tier : values()) {
            if (treasury >= tier.treasuryThreshold) {
                result = tier;
            }
        }
        return result;
    }
}
