package com.newhaven.foodeffects;

import java.util.List;

/**
 * SEA_SPEC §11.3: nudge the effective ClimateBand one step based on season.
 * Winter → colder (clamp at frozen), Spring → warmer (clamp at tropical).
 * Summer/Autumn → unchanged. Unknown bands pass through unchanged.
 */
public final class ClimateBandShift {

    private static final List<String> BANDS =
            List.of("frozen", "cold", "temperate", "warm", "tropical");

    private ClimateBandShift() {}

    /**
     * Returns the shifted band string for the given season, or {@code band} unchanged if the
     * season is neutral or the band is not in the known sequence.
     */
    public static String shift(String band, Season season) {
        int idx = BANDS.indexOf(band);
        if (idx < 0) {
            return band;
        }
        int shifted = switch (season) {
            case WINTER -> Math.max(0, idx - 1);
            case SPRING -> Math.min(BANDS.size() - 1, idx + 1);
            default     -> idx;
        };
        return BANDS.get(shifted);
    }
}
