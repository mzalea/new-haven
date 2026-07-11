package com.newhaven.hearthfolk.role.butcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.RoleStock;
import com.newhaven.hearthfolk.role.season.ShippedSeasonOverrides;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The §5.1 conversion invariants, executable: dishes are only ever cooked from
 * raw units really in the stores ({@code dishYield = min(rawAvailable, cap)}),
 * plans are deterministic, and — the conservation property — applying a plan
 * moves composition, never totals.
 */
class ButcherCookTest {

    @BeforeAll
    static void seedShippedSeasonData() {
        // The autumn/winter mult rides data now (behaviors note §5); load the
        // shipped file so seasonRowsMatchTheSpec asserts the rows the mod ships.
        ShippedSeasonOverrides.seed("butcher");
    }

    private static final Set<String> DISH_IDS = dishIds();
    private static final List<String> ALL_RAW = allRawInputs();

    /** The shipped butcher.json — the tables the recipes must stay coupled to. */
    private static final RoleStock TABLES = ButcherStockParityTest.loadButcherJson();

    @Test
    void emptyStoresCookNothing() {
        assertTrue(ButcherCook.planDay(Map.of(), ButcherCook.COOK_CAP).isEmpty(),
                "no raw input must mean no dishes");
        // Dish stock is not raw input — a larder of stew cooks no further stew.
        assertTrue(ButcherCook.planDay(Map.of("farmersdelight:fish_stew", 40), 8).isEmpty());
        // Non-input stock (crops, wool) is invisible to the hearth.
        assertTrue(ButcherCook.planDay(Map.of("minecraft:wheat", 40), 8).isEmpty());
    }

    @Test
    void dishYieldIsCappedByCapAndByRawAvailable() {
        // Plenty of raw, small cap: exactly cap dishes.
        assertEquals(4, ButcherCook.planDay(Map.of("minecraft:cod", 64), 4).size());
        // Small raw, big cap: exactly rawAvailable dishes.
        assertEquals(3, ButcherCook.planDay(Map.of("minecraft:cod", 3), 64).size());
        // Zero or negative cap cooks nothing.
        assertTrue(ButcherCook.planDay(Map.of("minecraft:cod", 64), 0).isEmpty());
        assertTrue(ButcherCook.planDay(Map.of("minecraft:cod", 64), -1).isEmpty());
    }

    @Test
    void everyBuyListItemHasAConsumingDish() {
        for (var entry : TABLES.buys().entries()) {
            List<ButcherCook.Conversion> plan =
                    ButcherCook.planDay(Map.of(entry.itemId(), 8), 8);
            assertTrue(!plan.isEmpty(),
                    "bought raw item sits inert in stores: " + entry.itemId());
            for (ButcherCook.Conversion c : plan) {
                assertEquals(entry.itemId(), c.rawId());
            }
        }
    }

    @Test
    void everyRecipeDishIsOnTheSellTableAndInputsAreNeverDishes() {
        for (ButcherCook.Recipe recipe : ButcherCook.RECIPES) {
            assertTrue(TABLES.sells().entryFor(recipe.dishId()).isPresent(),
                    "recipe cooks a dish the Butcher does not sell: " + recipe.dishId());
            for (String raw : recipe.rawInputs()) {
                assertTrue(!DISH_IDS.contains(raw),
                        "a dish appears as raw input: " + raw);
            }
        }
        // And the sell table only lists dishes the hearth can actually produce.
        for (var entry : TABLES.sells().entries()) {
            assertTrue(ButcherCook.RECIPES.stream()
                            .anyMatch(r -> r.dishId().equals(entry.itemId())),
                    "sell table lists a dish no recipe produces: " + entry.itemId());
        }
    }

    @Test
    void planIsDeterministicFromTheSameStores() {
        Map<String, Integer> stock = Map.of(
                "minecraft:cod", 5, "minecraft:beef", 3, "minecraft:mutton", 2);
        List<ButcherCook.Conversion> a = ButcherCook.planDay(stock, 8);
        List<ButcherCook.Conversion> b = ButcherCook.planDay(stock, 8);
        assertEquals(a, b, "same stores must plan the same day (§3.6 honesty)");
    }

    @Test
    void seasonRowsMatchTheSpec() {
        // §5.1.3: autumn glut, winter reduced-but-never-zero, else normal.
        assertEquals(100, ButcherCook.seasonMultPercent(Season.SPRING));
        assertEquals(100, ButcherCook.seasonMultPercent(Season.SUMMER));
        assertEquals(120, ButcherCook.seasonMultPercent(Season.AUTUMN));
        assertEquals(80, ButcherCook.seasonMultPercent(Season.WINTER));
        for (Season s : Season.values()) {
            assertTrue(ButcherCook.dailyCap(ButcherCook.COOK_CAP, s) > 0,
                    "the hearth never goes cold: " + s);
        }
    }

    /**
     * The conservation property (spec §5.1.4): over random stores and random
     * caps, applying a plan consumes exactly one real raw unit per dish
     * produced — total item count is invariant, no raw pile goes negative, and
     * the yield never exceeds min(rawAvailable, cap).
     */
    @Test
    void conversionConservesItemsOverRandomStores() {
        Random random = new Random(20260710);
        for (int trial = 0; trial < 500; trial++) {
            Map<String, Integer> stock = randomStores(random);
            int cap = random.nextInt(0, 40);
            int rawAvailable = ALL_RAW.stream().mapToInt(r -> stock.getOrDefault(r, 0)).sum();
            int totalBefore = stock.values().stream().mapToInt(Integer::intValue).sum();

            List<ButcherCook.Conversion> plan = ButcherCook.planDay(stock, cap);
            assertTrue(plan.size() <= Math.min(rawAvailable, Math.max(0, cap)),
                    "dishYield exceeded min(rawAvailable, cap)");

            // Apply the plan the way Village.convertInStores does: -1 raw, +1 dish.
            Map<String, Integer> after = new HashMap<>(stock);
            for (ButcherCook.Conversion c : plan) {
                assertTrue(DISH_IDS.contains(c.dishId()), "cooked an unknown dish");
                int raw = after.getOrDefault(c.rawId(), 0);
                assertTrue(raw > 0, "plan consumed raw stock that was not there: " + c.rawId());
                after.put(c.rawId(), raw - 1);
                after.merge(c.dishId(), 1, Integer::sum);
            }
            int totalAfter = after.values().stream().mapToInt(Integer::intValue).sum();
            assertEquals(totalBefore, totalAfter, "conversion created or destroyed items");
        }
    }

    /** Multi-day: repeated planning against evolving stores drains raw exactly once. */
    @Test
    void multiDayCookingDrainsRawExactlyOnceAndThenStops()  {
        Map<String, Integer> stock = new HashMap<>(Map.of(
                "minecraft:cod", 7, "minecraft:porkchop", 4, "minecraft:wheat", 10));
        int totalBefore = 21;
        int cookedTotal = 0;
        for (int day = 0; day < 10; day++) {
            List<ButcherCook.Conversion> plan = ButcherCook.planDay(stock, 3);
            assertTrue(plan.size() <= 3);
            for (ButcherCook.Conversion c : plan) {
                stock.merge(c.rawId(), -1, Integer::sum);
                stock.merge(c.dishId(), 1, Integer::sum);
                cookedTotal++;
            }
        }
        assertEquals(11, cookedTotal, "cooked more or less than the raw that existed");
        assertEquals(0, stock.get("minecraft:cod"));
        assertEquals(0, stock.get("minecraft:porkchop"));
        assertEquals(10, stock.get("minecraft:wheat"), "non-input stock was touched");
        assertEquals(totalBefore, stock.values().stream().mapToInt(Integer::intValue).sum());
        // A further day plans nothing: raw is spent, the hearth honestly idles.
        assertTrue(ButcherCook.planDay(stock, 3).isEmpty());
    }

    // --- helpers -------------------------------------------------------------

    private static Map<String, Integer> randomStores(Random random) {
        Map<String, Integer> stock = new HashMap<>();
        for (String raw : ALL_RAW) {
            if (random.nextBoolean()) {
                stock.put(raw, random.nextInt(0, 12));
            }
        }
        // Mixed-in non-input and dish stock must be ignored by the planner.
        if (random.nextBoolean()) {
            stock.put("minecraft:wheat", random.nextInt(1, 20));
        }
        if (random.nextBoolean()) {
            stock.put("farmersdelight:fish_stew", random.nextInt(1, 10));
        }
        return stock;
    }

    private static Set<String> dishIds() {
        Set<String> ids = new HashSet<>();
        ButcherCook.RECIPES.forEach(r -> ids.add(r.dishId()));
        return Set.copyOf(ids);
    }

    private static List<String> allRawInputs() {
        Set<String> ids = new HashSet<>();
        ButcherCook.RECIPES.forEach(r -> ids.addAll(r.rawInputs()));
        return List.copyOf(ids);
    }
}
