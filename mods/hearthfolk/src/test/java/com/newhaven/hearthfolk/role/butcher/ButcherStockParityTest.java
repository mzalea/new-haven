package com.newhaven.hearthfolk.role.butcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonParser;
import com.newhaven.hearthfolk.role.RoleStock;
import com.newhaven.hearthfolk.role.StockCodec;
import com.newhaven.hearthfolk.role.StockTable;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The stock-unify bar (lane brief, after the stock-data landing): the shipped
 * {@code data/hearthfolk/stock_tables/butcher.json} must construct {@link
 * StockTable} entries identical to the deleted {@code ButcherStock}/{@code
 * ButcherBuy} constants — same items, same order, same numbers. The expected
 * rows below ARE those constants; a drifted file is an economy change and
 * fails here.
 *
 * <p>Updated by lane-03-demand-engine-stock (2026-07-13): expanded sells to
 * include signature dishes and buys to include rare-fish tiers + wines (§5.1).
 * {@code sweet_berry_cheesecake_slice} was removed from sells — no buy input
 * in this table can produce it, so it belongs in the Herbalist's shop.
 */
class ButcherStockParityTest {

    private static final List<StockTable.Entry> EXPECTED_SELLS = List.of(
            new StockTable.Entry("farmersdelight:grilled_salmon",              2, 1,  3),
            new StockTable.Entry("farmersdelight:barbecue_stick",              1, 1,  3),
            new StockTable.Entry("farmersdelight:bacon_and_eggs",              1, 1,  4),
            new StockTable.Entry("farmersdelight:mutton_wrap",                 1, 1,  4),
            new StockTable.Entry("oceansdelight:kelp_encrusted_cod",           1, 1, 10),
            new StockTable.Entry("oceansdelight:fugu_roll",                    1, 1, 10),
            new StockTable.Entry("farmersdelight:mushroom_rice",               1, 1, 10),
            new StockTable.Entry("farmersdelight:fish_stew",                   1, 1,  8),
            new StockTable.Entry("farmersdelight:baked_cod_stew",              1, 1,  6),
            new StockTable.Entry("oceansdelight:cabbage_wrapped_elder_guardian", 1, 1, 32),
            new StockTable.Entry("vinery:red_wine",                            1, 1, 13));

    private static final List<StockTable.Entry> EXPECTED_BUYS = List.of(
            new StockTable.Entry("minecraft:cod",      2, 4, 1),
            new StockTable.Entry("minecraft:salmon",   2, 4, 1),
            new StockTable.Entry("minecraft:beef",     2, 4, 1),
            new StockTable.Entry("minecraft:porkchop", 2, 4, 1),
            new StockTable.Entry("minecraft:mutton",   2, 4, 1),
            new StockTable.Entry("minecraft:chicken",  2, 4, 1),
            new StockTable.Entry("aquaculture:atlantic_cod",     1, 4, 1),
            new StockTable.Entry("aquaculture:atlantic_herring", 1, 4, 1),
            new StockTable.Entry("aquaculture:rainbow_trout",    1, 4, 1),
            new StockTable.Entry("aquaculture:carp",             1, 4, 1),
            new StockTable.Entry("aquaculture:perch",            1, 4, 1),
            new StockTable.Entry("aquaculture:catfish",          1, 4, 1),
            new StockTable.Entry("aquaculture:atlantic_halibut", 1, 1, 4),
            new StockTable.Entry("aquaculture:pacific_halibut",  1, 1, 4),
            new StockTable.Entry("aquaculture:tuna",             1, 1, 4),
            new StockTable.Entry("aquaculture:red_grouper",      1, 1, 4),
            new StockTable.Entry("upgrade_aquatic:lionfish",     1, 1, 4),
            new StockTable.Entry("aquaculture:brown_shrooma",    1, 1, 5),
            new StockTable.Entry("aquaculture:red_shrooma",      1, 1, 5),
            new StockTable.Entry("aquaculture:arapaima",         1, 1, 4),
            new StockTable.Entry("aquaculture:tambaqui",         1, 1, 4),
            new StockTable.Entry("aquaculture:muskellunge",      1, 1, 14),
            new StockTable.Entry("vinery:cherry_wine",           1, 1, 5),
            new StockTable.Entry("vinery:apple_wine",            1, 1, 5));

    /** Parse the shipped data file exactly as {@code StockLoader} would. */
    static RoleStock loadButcherJson() {
        String path = "/data/hearthfolk/stock_tables/butcher.json";
        try (InputStream in = ButcherStockParityTest.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("resource not on test classpath: " + path);
            }
            return StockCodec.parse(
                    JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                            .getAsJsonObject(),
                    "hearthfolk:butcher");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void sellsReproduceTheDeletedButcherStockConstants() {
        assertEquals(EXPECTED_SELLS, loadButcherJson().sells().entries());
    }

    @Test
    void buysReproduceTheDeletedButcherBuyConstants() {
        assertEquals(EXPECTED_BUYS, loadButcherJson().buys().entries());
    }
}
