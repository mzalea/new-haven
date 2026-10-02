package com.newhaven.followers;

/**
 * Pure decision helper for the homecoming flow, split out so it can be
 * unit-tested Minecraft-free (see {@code ReviveRulesTest}).
 */
public final class ReviveRules {

    /**
     * The frail HP a follower comes home at: the configured value, floored at one
     * HP so it never arrives dead, and capped at the animal's max health.
     */
    public static float clampReviveHealth(double configured, double maxHealth) {
        double capped = Math.min(configured, maxHealth);
        return (float) Math.max(1.0, capped);
    }

    private ReviveRules() {}
}
