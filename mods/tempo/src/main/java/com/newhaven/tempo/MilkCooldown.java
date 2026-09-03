package com.newhaven.tempo;

/**
 * Pure decision logic for the milking cooldown, split out from the NeoForge event wiring so it can be
 * unit-tested without booting Minecraft (mirrors the {@link TempoRates} split). Vanilla lets a bucket
 * milk a cow, mooshroom, or goat instantly and infinitely; Tempo makes milk a resource that regenerates
 * over the in-world day the way a sheared sheep's wool regrows before it can be sheared again.
 *
 * <p>The decision is a function of the configured cooldown, the animal's last-milked stamp, and now
 * (all on the same clock — the caller uses the day/night clock so "per day" holds under the pack's longer
 * days). The consumer reads/writes the stamp on the {@code ANIMAL_LAST_MILKED} attachment.
 */
public final class MilkCooldown {

    /** Stamp value for an animal that has never been milked. */
    public static final long NEVER = Long.MIN_VALUE;

    private MilkCooldown() {}

    /** The outcome of a bucket-on-animal right-click, decided server-side before vanilla milks. */
    public static final class Decision {
        /** True when the interaction must be cancelled (no milk this time). */
        public final boolean block;
        /** True when the animal's last-milked stamp must be set to now (a successful milk). */
        public final boolean stamp;

        Decision(boolean block, boolean stamp) {
            this.block = block;
            this.stamp = stamp;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            return o instanceof Decision other && block == other.block && stamp == other.stamp;
        }

        @Override
        public int hashCode() {
            return (block ? 2 : 0) | (stamp ? 1 : 0);
        }

        @Override
        public String toString() {
            return "Decision[block=" + block + ", stamp=" + stamp + "]";
        }
    }

    /** No cooldown configured (0 = vanilla): milk freely, stamp nothing. */
    private static final Decision ALLOW_NO_STAMP = new Decision(false, false);
    /** Milk is available: allow it and stamp the animal as milked now. */
    private static final Decision ALLOW_AND_STAMP = new Decision(false, true);
    /** Still within the cooldown window: refuse, stamp nothing. */
    private static final Decision BLOCK = new Decision(true, false);

    /**
     * Decide what to do with a bucket-on-animal right-click.
     *
     * @param cooldownTicks the configured cooldown for this species; {@code <= 0} disables the gate
     * @param lastMilked    the animal's last-milked stamp, or {@link #NEVER} if it has never been milked
     * @param now           the current time on the same clock as {@code lastMilked}
     * @return the block/stamp decision
     */
    public static Decision decide(long cooldownTicks, long lastMilked, long now) {
        if (cooldownTicks <= 0) {
            return ALLOW_NO_STAMP;
        }
        // Never milked, or the clock ran backwards (e.g. /time set): treat as ready rather than locked.
        if (lastMilked == NEVER || now < lastMilked) {
            return ALLOW_AND_STAMP;
        }
        // Enough time has passed since the last milking: milk has regenerated.
        if (now - lastMilked >= cooldownTicks) {
            return ALLOW_AND_STAMP;
        }
        // Still resting.
        return BLOCK;
    }
}
