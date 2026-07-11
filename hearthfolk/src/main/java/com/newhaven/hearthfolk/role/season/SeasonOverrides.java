package com.newhaven.hearthfolk.role.season;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.DayClock;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runtime access point for the data-driven season overrides (behaviors note §5:
 * "all via {@code SeasonOverride} config rows, not new code"). {@link
 * SeasonOverrideLoader} republishes this map on every server datapack reload;
 * role logic reads its current rows through here.
 *
 * <p>Fallback rule (same as {@code StockTables}): a role with no data file gets
 * the no-override defaults plus one logged warning — the role still runs, its
 * seasons are just flat. Minecraft-free so the pure decision functions that
 * consult it ({@code FishPlan}, {@code ButcherCook}) stay unit-testable; tests
 * seed via {@link #replace}.
 */
public final class SeasonOverrides {

    private static final Logger LOGGER = LoggerFactory.getLogger(SeasonOverrides.class);

    private static volatile Map<String, RoleSeasonOverrides> roles = Map.of();
    private static final Set<String> warnedRoles = ConcurrentHashMap.newKeySet();

    private SeasonOverrides() {}

    /** Called by the reload listener with freshly parsed files; tests seed here too. */
    public static void replace(Map<String, RoleSeasonOverrides> parsed) {
        roles = Map.copyOf(parsed);
        warnedRoles.clear();
    }

    /** True if {@code role} sits out {@code band} in {@code season} (e.g. the Fisher's winter dawn). */
    public static boolean idles(String role, Season season, DayClock.Band band) {
        return row(role, season).idleBands().contains(band);
    }

    /** {@code role}'s production multiplier in percent for {@code season} (100 = no override). */
    public static int workMultPercent(String role, Season season) {
        return row(role, season).workMultPercent();
    }

    private static SeasonOverrideRow row(String role, Season season) {
        RoleSeasonOverrides overrides = roles.get(role);
        if (overrides == null) {
            if (warnedRoles.add(role)) {
                LOGGER.warn("no season overrides loaded for role '{}'; serving flat defaults", role);
            }
            return SeasonOverrideRow.DEFAULT;
        }
        return overrides.row(season);
    }
}
