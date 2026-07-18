package com.newhaven.hearthfolk.role;

import java.util.Map;

/**
 * A role's parsed stock data: what its village stores sell, what it buys back,
 * and optional per-season multipliers. Both sides reuse {@link StockTable} (the
 * runtime representation, ruling 2026-07-10 §3.2) — data files construct these,
 * they are not defined in code.
 *
 * <p>{@code seasonMult} is parsed and validated but not yet applied to the
 * economy — the schema carries it so future roles can express seasonal skew
 * without a mod rebuild, while this lane deliberately changes only the loading
 * mechanism, not any price/stock number. Empty when the file omits it.
 */
public record RoleStock(StockTable sells, StockTable buys, Map<String, Double> seasonMult) {

    public RoleStock {
        seasonMult = Map.copyOf(seasonMult);
    }

    public static final RoleStock EMPTY =
            new RoleStock(new StockTable(java.util.List.of()),
                    new StockTable(java.util.List.of()), Map.of());
}
