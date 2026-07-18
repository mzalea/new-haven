package com.newhaven.hearthfolk.role.season;

import com.newhaven.hearthfolk.economy.Season;
import java.util.Map;

/**
 * One role's parsed season-override file: a row per season that deviates from
 * the default. Seasons with no row resolve to {@link SeasonOverrideRow#DEFAULT},
 * so a file only states its exceptions — the Fisher's file carries winter and
 * nothing else.
 */
public record RoleSeasonOverrides(Map<Season, SeasonOverrideRow> rows) {

    public static final RoleSeasonOverrides EMPTY = new RoleSeasonOverrides(Map.of());

    public RoleSeasonOverrides {
        rows = Map.copyOf(rows);
    }

    /** This role's row for {@code season}, or the no-override default. */
    public SeasonOverrideRow row(Season season) {
        return rows.getOrDefault(season, SeasonOverrideRow.DEFAULT);
    }
}
