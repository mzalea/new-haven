package com.newhaven.hearthfolk.village;

/**
 * Maps schedule bands (dawn/morning/midday/afternoon/dusk/night) to vanilla
 * tick-of-day, in one place (spec §3.7). Better Days' day-length override is
 * disabled in this pack so schedules run on vanilla ticks; routing every
 * schedule constant through here is cheap insurance if that ever changes and
 * keeps the bands from scattering across behaviors.
 *
 * <p>A vanilla day is {@value #TICKS_PER_DAY} ticks: 0 = dawn, 6000 = noon,
 * 12000 = dusk, 18000 = midnight. This class is pure — a function of
 * {@code dayTime % 24000} — so it unit-tests without Minecraft.
 */
public final class DayClock {

    public static final int TICKS_PER_DAY = 24000;

    /** Schedule bands, each covering a half-open tick range of the vanilla day. */
    public enum Band {
        DAWN(0, 2000),
        MORNING(2000, 6000),
        MIDDAY(6000, 9000),
        AFTERNOON(9000, 11000),
        DUSK(11000, 13000),
        NIGHT(13000, TICKS_PER_DAY);

        private final int startTick;
        private final int endTick; // exclusive

        Band(int startTick, int endTick) {
            this.startTick = startTick;
            this.endTick = endTick;
        }

        public int startTick() {
            return startTick;
        }

        public int endTick() {
            return endTick;
        }

        public boolean contains(int tickOfDay) {
            return tickOfDay >= startTick && tickOfDay < endTick;
        }
    }

    private DayClock() {}

    /** Normalize any (possibly huge or negative) day time to [0, 24000). */
    public static int tickOfDay(long dayTime) {
        int t = (int) (dayTime % TICKS_PER_DAY);
        return t < 0 ? t + TICKS_PER_DAY : t;
    }

    /** The band a given absolute day time falls in. */
    public static Band bandAt(long dayTime) {
        int t = tickOfDay(dayTime);
        for (Band band : Band.values()) {
            if (band.contains(t)) {
                return band;
            }
        }
        throw new IllegalStateException("no band for tickOfDay " + t); // unreachable
    }
}
