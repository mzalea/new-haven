package com.newhaven.hearthfolk.role.cartographer;

import java.util.Comparator;
import java.util.List;

/**
 * Runtime access point for the data-driven sea-chart targets (spec §5.5). {@link
 * ChartTargetLoader} republishes the list on every server datapack reload; the
 * offer builder reads the current targets through here — same pattern as {@link
 * com.newhaven.hearthfolk.role.StockTables}.
 *
 * <p>Empty until the first reload (or if the datapack ships no chart targets):
 * the Cartographer then simply offers no charts, which is a clean bare-stall, not
 * an error (Law 4).
 */
public final class ChartTargets {

    private static volatile List<ChartTarget> targets = List.of();

    private ChartTargets() {}

    /** Called by the reload listener with the freshly parsed targets. */
    static void replace(List<ChartTarget> parsed) {
        targets = parsed.stream()
                .sorted(Comparator.comparingInt(ChartTarget::order))
                .toList();
    }

    /** The current chart targets, in stable {@code order} order. Never null. */
    public static List<ChartTarget> all() {
        return targets;
    }
}
