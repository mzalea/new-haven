package com.newhaven.tempo;

/**
 * The pure tempo math — no Minecraft on the classpath, so it unit-tests exhaustively.
 *
 * <p>Every knob is a rate multiplier {@code M}: {@code M == 1.0} is exactly vanilla,
 * {@code M < 1} slows the timer's progress, {@code M > 1} speeds it. The handlers feed
 * these decisions into the NeoForge events; this class owns the probability model so the
 * event code stays a thin adapter.
 */
public final class TempoRates {

    /** What to tell {@code CropGrowEvent.Pre} on a single random-tick growth attempt. */
    public enum Grow {
        /** Force this attempt to advance the crop, regardless of vanilla's own roll. */
        FORCE,
        /** Defer to vanilla's own growth roll (the 1.0 = vanilla path). */
        DEFAULT,
        /** Suppress this attempt; the crop does not advance this tick. */
        SUPPRESS
    }

    private TempoRates() {}

    /**
     * Decide a crop's fate on one {@code CropGrowEvent.Pre}. The event fires every random
     * tick the crop is asked whether to grow, but does not expose vanilla's internal roll,
     * so the only levers are FORCE / DEFAULT / SUPPRESS.
     *
     * <ul>
     *   <li>{@code M == 1.0} → DEFAULT (vanilla untouched).</li>
     *   <li>{@code M < 1} → SUPPRESS with probability {@code (1 - M)}, else DEFAULT. Because
     *       DEFAULT lets vanilla's roll through unchanged, the effective growth rate scales
     *       to exactly {@code M} × vanilla. {@code M <= 0} never grows.</li>
     *   <li>{@code M > 1} → FORCE with probability {@code (1 - 1/M)}, else DEFAULT. Growth
     *       rate rises monotonically with {@code M} toward "grows every eligible tick"; it is
     *       an approximate speed-up (we cannot read vanilla's per-tick chance to make it
     *       exact), documented as such.</li>
     * </ul>
     *
     * @param multiplier the resolved crop multiplier for this block
     * @param roll       a uniform value in {@code [0, 1)}
     */
    public static Grow decideCrop(double multiplier, double roll) {
        if (multiplier >= 1.0) {
            if (multiplier == 1.0) {
                return Grow.DEFAULT;
            }
            double forceChance = 1.0 - (1.0 / multiplier);
            return roll < forceChance ? Grow.FORCE : Grow.DEFAULT;
        }
        if (multiplier <= 0.0) {
            return Grow.SUPPRESS;
        }
        double suppressChance = 1.0 - multiplier;
        return roll < suppressChance ? Grow.SUPPRESS : Grow.DEFAULT;
    }

    /**
     * The extra age delta to apply <em>on top of</em> vanilla's own {@code ±1} age step this
     * tick, so the net progress rate scales to {@code M} × vanilla.
     *
     * <p>Vanilla moves {@code age} one step toward zero each tick ({@code +1} for a baby with
     * {@code age < 0}, {@code -1} for an adult cooling down with {@code age > 0}). {@code dir}
     * is that step's sign. We add an extra push in the same direction whose expected size is
     * {@code (M - 1) * dir}:
     *
     * <ul>
     *   <li>{@code M == 1.0} → 0 (vanilla untouched).</li>
     *   <li>{@code M > 1} → integer part {@code floor(M-1)} always, plus one more with the
     *       fractional probability — average extra {@code (M-1)}, so net {@code M} per tick.</li>
     *   <li>{@code M < 1} → with probability {@code (1 - M)} cancel vanilla's step
     *       ({@code -dir}); net average {@code M} per tick. {@code M <= 0} fully cancels
     *       (freezes progress).</li>
     * </ul>
     *
     * The caller clamps so the extra push never carries age past 0 (a baby must not overshoot
     * into adulthood, nor an adult into babyhood).
     *
     * @param dir        vanilla's step sign this tick: {@code +1} baby, {@code -1} adult, {@code 0} at boundary
     * @param multiplier the resolved multiplier for this timer
     * @param roll       a uniform value in {@code [0, 1)}
     * @return the extra age delta (may be negative to slow, positive to speed, 0 for vanilla)
     */
    public static int extraAgeDelta(int dir, double multiplier, double roll) {
        if (dir == 0 || multiplier == 1.0) {
            return 0;
        }
        if (multiplier > 1.0) {
            double extra = multiplier - 1.0;
            int whole = (int) Math.floor(extra);
            double frac = extra - whole;
            int steps = whole + (roll < frac ? 1 : 0);
            return dir * steps;
        }
        // multiplier < 1.0 : slow down by occasionally undoing vanilla's step.
        double cancelChance = multiplier <= 0.0 ? 1.0 : (1.0 - multiplier);
        return roll < cancelChance ? -dir : 0;
    }
}
