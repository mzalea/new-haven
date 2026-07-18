package com.newhaven.gooddog;

/**
 * Care-scaled health regeneration (§3.3). A cared-for dog is resilient; a
 * neglected one is frail. The heal rate is a pure function of the dog's care
 * state — its bond meter and how recently it was fed — so a recently-fed,
 * high-bond dog heals fast while a hungry, run-down dog heals slowly or not at
 * all. This is what gives the care loop teeth without ever docking stats.
 *
 * <p>The math lives here, Minecraft-free, so it can be unit-tested; {@link
 * DogRegenTicker} applies it on a real Wolf every {@code regenIntervalTicks}.
 */
public final class DogRegen {

    /** Bond weighs 60% of the care score, recent feeding 40%. */
    private static final double BOND_WEIGHT = 0.6;
    private static final double FED_WEIGHT = 0.4;
    /** Below this care score a dog is "run-down" and heals nothing. */
    static final double MIN_CARE = 0.05;

    /**
     * Care score in [0, 1]: a blend of the bond meter (fraction of {@code
     * bondMax}) and whether the dog was fed within {@code fedWindowTicks}.
     */
    public static double careScore(int bond, int bondMax, long ticksSinceFed, int fedWindowTicks) {
        double bondFrac = bondMax <= 0 ? 0.0 : clamp01(bond / (double) bondMax);
        double fedFrac = (fedWindowTicks > 0 && ticksSinceFed >= 0 && ticksSinceFed <= fedWindowTicks)
                ? 1.0 : 0.0;
        return clamp01(BOND_WEIGHT * bondFrac + FED_WEIGHT * fedFrac);
    }

    /**
     * HP to heal this interval: {@code maxHeal} scaled by the care score, or 0
     * for a run-down dog (care below {@link #MIN_CARE}).
     */
    public static double healPerInterval(int bond, int bondMax, long ticksSinceFed,
                                         int fedWindowTicks, double maxHeal) {
        double care = careScore(bond, bondMax, ticksSinceFed, fedWindowTicks);
        return care < MIN_CARE ? 0.0 : maxHeal * care;
    }

    private static double clamp01(double v) {
        return v < 0.0 ? 0.0 : Math.min(v, 1.0);
    }

    private DogRegen() {}
}
