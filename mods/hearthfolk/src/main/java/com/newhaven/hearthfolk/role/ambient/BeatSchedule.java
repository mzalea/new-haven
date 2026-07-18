package com.newhaven.hearthfolk.role.ambient;

/**
 * Pure timing math for the ambient job-site beat (behaviors note §2): from a
 * per-villager seed, derive a stable swing cadence, particle cadence, and
 * jittered sound interval, and answer "did an event boundary fall inside this
 * tick window" so a throttled driver can sample game time without missing beats.
 *
 * <p>Everything here is a deterministic function of the seed and absolute game
 * time — no stored per-villager state — so two smiths seeded differently never
 * phase-lock (the ±25% sound jitter, behaviors note §6) yet each villager's own
 * beat is perfectly steady across saves. Minecraft-free, so unit-tested directly.
 */
public final class BeatSchedule {

    /** Swing every 60–100 ticks (behaviors note §2). */
    static final int SWING_MIN = 60;
    static final int SWING_SPAN = 41; // inclusive [60, 100]
    /** A particle every 2–3 swings (behaviors note §2). */
    static final int PARTICLE_MIN = 2;
    static final int PARTICLE_SPAN = 2; // inclusive [2, 3]
    /** Sound interval jitter: ±25% of the row's base interval (behaviors note §2/§6). */
    static final int JITTER_PERCENT = 25;

    private final int swingPeriod;
    private final int swingPhase;
    private final int particleEvery;
    private final int soundInterval;
    private final int soundPhase;

    public BeatSchedule(long seed, int baseSoundInterval) {
        this.swingPeriod = SWING_MIN + mod(seed, 0, SWING_SPAN);
        this.swingPhase = mod(seed, 1, swingPeriod);
        this.particleEvery = PARTICLE_MIN + mod(seed, 2, PARTICLE_SPAN);
        this.soundInterval = jitter(seed, baseSoundInterval);
        this.soundPhase = mod(seed, 4, soundInterval);
    }

    public int swingPeriod() {
        return swingPeriod;
    }

    public int particleEvery() {
        return particleEvery;
    }

    public int soundInterval() {
        return soundInterval;
    }

    /** True if at least one swing boundary lies in {@code (fromTick, toTick]}. */
    public boolean swingDue(long fromTick, long toTick) {
        return crossed(swingPeriod, swingPhase, fromTick, toTick);
    }

    /**
     * True if the swing landing at {@code toTick} is a particle swing. Only
     * meaningful when {@link #swingDue} is true for the same window; keyed on the
     * swing index so every {@code particleEvery}-th swing emits.
     */
    public boolean particleOnSwingAt(long toTick) {
        long index = Math.floorDiv(toTick - swingPhase, swingPeriod);
        return Math.floorMod(index, particleEvery) == 0;
    }

    /** True if at least one sound boundary lies in {@code (fromTick, toTick]}. */
    public boolean soundDue(long fromTick, long toTick) {
        return crossed(soundInterval, soundPhase, fromTick, toTick);
    }

    /** Does any {@code n*period+phase} fall in the half-open-left window? */
    private static boolean crossed(int period, int phase, long fromTick, long toTick) {
        return Math.floorDiv(toTick - phase, period) > Math.floorDiv(fromTick - phase, period);
    }

    /** Base ±25%, clamped to at least 1 tick. */
    private static int jitter(long seed, int base) {
        int maxJit = Math.max(1, base * JITTER_PERCENT / 100);
        int offset = mod(seed, 3, 2 * maxJit + 1) - maxJit;
        return Math.max(1, base + offset);
    }

    /** A well-mixed non-negative value in {@code [0, span)} from (seed, salt). */
    private static int mod(long seed, int salt, int span) {
        long h = seed * 0x9E3779B97F4A7C15L + (salt * 0xD1B54A32D192ED03L);
        h ^= (h >>> 29);
        h *= 0xBF58476D1CE4E5B9L;
        h ^= (h >>> 32);
        return (int) Math.floorMod(h, span);
    }
}
