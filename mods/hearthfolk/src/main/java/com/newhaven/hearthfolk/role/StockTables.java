package com.newhaven.hearthfolk.role;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runtime access point for the data-driven stock tables (ruling 2026-07-10
 * §3.2: "stock tables live in datapack/config, not hardcoded"). {@link
 * StockLoader} republishes this map on every server datapack reload; callers
 * read the current tables through here.
 *
 * <p>Fallback rule (lane brief): a role with no data file gets an empty table
 * plus a logged warning — the village still runs, its offers are just absent.
 */
public final class StockTables {

    private static final Logger LOGGER = LoggerFactory.getLogger(StockTables.class);

    private static volatile Map<String, RoleStock> roles = Map.of();

    private StockTables() {}

    /** Called by the reload listener with the freshly parsed tables. */
    static void replace(Map<String, RoleStock> parsed) {
        roles = Map.copyOf(parsed);
    }

    /** The stock a role's stores sell, keyed by role path (e.g. {@code "farmer"}). */
    public static StockTable sells(String role) {
        return lookup(role).sells();
    }

    /** The buy-back list a role offers, keyed by role path. Empty for pure producers. */
    public static StockTable buys(String role) {
        return lookup(role).buys();
    }

    private static RoleStock lookup(String role) {
        RoleStock stock = roles.get(role);
        if (stock == null) {
            LOGGER.warn("no stock table loaded for role '{}'; serving an empty table", role);
            return RoleStock.EMPTY;
        }
        return stock;
    }
}
