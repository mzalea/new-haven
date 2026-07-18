package com.newhaven.hearthfolk.role.season;

import com.newhaven.hearthfolk.village.DayClock;
import java.util.Set;

/**
 * One season's override row for one role (behaviors note §5): which schedule
 * bands the role sits out ({@code idle_bands} — the Fisher's shorter winter
 * hours) and the production multiplier in percent ({@code work_mult_percent} —
 * the Butcher's autumn glut / winter larder pace). Integer percent so the pure
 * ledger math stays float-free, same contract as {@link
 * com.newhaven.hearthfolk.economy.Season#yieldMultPercent()}.
 *
 * <p>{@link #DEFAULT} is the no-override row: no idle bands, 100% — a season
 * absent from a role's file behaves exactly as before the machinery existed.
 */
public record SeasonOverrideRow(Set<DayClock.Band> idleBands, int workMultPercent) {

    public static final SeasonOverrideRow DEFAULT = new SeasonOverrideRow(Set.of(), 100);

    public SeasonOverrideRow {
        idleBands = Set.copyOf(idleBands);
        if (workMultPercent <= 0) {
            throw new IllegalArgumentException("work_mult_percent must be positive (the hearth never goes cold)");
        }
    }
}
