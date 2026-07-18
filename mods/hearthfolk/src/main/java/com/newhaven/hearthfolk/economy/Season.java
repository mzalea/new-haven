package com.newhaven.hearthfolk.economy;

/**
 * The four seasons, with a producer yield multiplier expressed in percent so the
 * pure ledger stays integer-only (no float drift in conservation math). Maps to
 * Serene Seasons at runtime via the season bridge; without that mod everything
 * resolves to {@link #SPRING} (spec §3.7).
 *
 * <p>Multipliers here are the Farmer's (spec §4.1.3). Roles that scale
 * differently carry their own overrides; this is the default track.
 */
public enum Season {
    SPRING(100),
    SUMMER(120),
    AUTUMN(150),
    WINTER(0); // Serene Seasons pauses crops; Farmer sells stored stock only.

    private final int yieldMultPercent;

    Season(int yieldMultPercent) {
        this.yieldMultPercent = yieldMultPercent;
    }

    public int yieldMultPercent() {
        return yieldMultPercent;
    }
}
