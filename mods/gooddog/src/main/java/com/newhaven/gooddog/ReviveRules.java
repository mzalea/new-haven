package com.newhaven.gooddog;

/**
 * Pure decision helpers for the revive flow, split out so they can be
 * unit-tested Minecraft-free (see {@code ReviveRulesTest}).
 */
public final class ReviveRules {

    /**
     * True if a point at squared distance {@code distSqr} from a dog's home is
     * within {@code radius} blocks of it. A radius of 0 (or less) means "revive
     * anywhere" and always passes.
     */
    public static boolean withinHome(double distSqr, int radius) {
        return radius <= 0 || distSqr <= (double) radius * radius;
    }

    /**
     * The frail HP a dog revives at: the configured value, floored at one HP so
     * it never spawns dead, and capped at the dog's max health.
     */
    public static float clampReviveHealth(double configured, double maxHealth) {
        double capped = Math.min(configured, maxHealth);
        return (float) Math.max(1.0, capped);
    }

    private ReviveRules() {}
}
