package com.newhaven.hearthfolk.role.shepherd;

import com.newhaven.hearthfolk.role.StockTable;
import java.util.List;

/**
 * The Shepherd's stock table (spec §5.2, behaviors §3.4): husbandry surplus sold
 * through the village stores. Wool is the headline (sheared live by the flock
 * beat, {@link ShepherdWork}); leather comes with the absorbed Leatherworker
 * (roster ruling 2026-07-10 — {@code minecraft:leatherworker} installs this same
 * role); modest mutton feeds the Butcher's conversion later. Numbers are §8.2
 * placeholders — tune once the flock loop is playable on a live village.
 *
 * <p>Dyed wool from mixed-colour flocks is deposited by the shear beat under its
 * own registry id and sells through the same distribution machinery without a
 * table row — {@code VillageStores} carries whatever the shepherd actually
 * banked. The rows here are what the ledger distributes abstract surplus into.
 */
public final class ShepherdStock {

    public static final StockTable TABLE = new StockTable(List.of(
            new StockTable.Entry("minecraft:white_wool", 3, 3, 1),
            new StockTable.Entry("minecraft:leather",    2, 2, 1),
            new StockTable.Entry("minecraft:mutton",     1, 3, 1)));

    private ShepherdStock() {}
}
