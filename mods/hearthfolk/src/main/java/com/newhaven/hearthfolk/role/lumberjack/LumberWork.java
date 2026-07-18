package com.newhaven.hearthfolk.role.lumberjack;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.StockTables;
import com.newhaven.hearthfolk.village.Village;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;

/**
 * The Lumberjack's economy beat (spec §4.3, §3.3): move felled wood from the
 * villager's personal inventory into the village stores (awake production), and
 * resolve a hibernation gap's felling closed-form (asleep production). Both
 * fidelities feed the same stores through {@link Village#depositToStores}, so the
 * ledger never drifts — mirror of {@code FarmWork}/{@code FishWork}/{@code
 * ButcherWork}.
 *
 * <p>Honest awake/asleep split (farming ruling 2026-07-10 §1, lane brief §3):
 * <b>awake</b> banks exactly the logs the real fell trip put in inventory —
 * "real trees felled while watched." <b>Asleep</b> gates on the surveyed real
 * tree count ({@link LocateGrove.GroveSurvey#matureTrees}) — "formula while
 * asleep," and only what standing trees could actually yield, the same
 * survey-what-exists shape as the Farmer's planted-crop predicate. A village
 * with no surveyed trees produces no wood asleep, exactly as it produces none
 * awake.
 */
public final class LumberWork {

    /** Carry this many logs before an early deposit run fires (§8.2 placeholder). */
    public static final int DEPOSIT_THRESHOLD = 6;

    /** Mature trees the crew works through in a single unwatched day (one-tree restraint, §4.3.2). */
    static final int ASLEEP_TREES_PER_DAY = 1;
    /** Logs a felled tree yields in the closed-form model (mid of {@link DynamicTrees#logYield}). */
    static final int ASLEEP_LOGS_PER_TREE = 4;

    private LumberWork() {}

    /**
     * Transfer all sellable wood from personal inventory to village stores. Wood
     * carries no reserve — every sellable log/sapling banks (contrast the
     * Farmer's seed reserve). Returns the count deposited.
     */
    public static int deposit(Villager villager, Village village) {
        SimpleContainer inv = villager.getInventory();
        Set<String> sellable = sellableIds();
        int deposited = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            String id = itemId(stack);
            if (!sellable.contains(id)) {
                continue;
            }
            int count = stack.getCount();
            village.depositToStores(id, count);
            stack.shrink(count);
            deposited += count;
        }
        return deposited;
    }

    /** Sellable wood in inventory — the deposit-ready count. */
    public static int carriedWood(Villager villager) {
        SimpleContainer inv = villager.getInventory();
        Set<String> sellable = sellableIds();
        int total = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && sellable.contains(itemId(stack))) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /**
     * Resolve a hibernation gap's felling closed-form (lane brief §3): each asleep
     * day fells {@code min(matureTrees, ASLEEP_TREES_PER_DAY)} trees for {@code
     * ASLEEP_LOGS_PER_TREE} logs each, scaled by the season (autumn heavy, winter
     * light, spring light — planting-heavy). No surveyed trees → no wood, honestly.
     * The species is the primary local species; §8.2-placeholder tuning. Returns
     * the total logs banked over the gap.
     */
    public static int resolveAsleepDays(Village village, int matureTrees, Season season,
                                        long days, int lumberjacks) {
        if (days <= 0 || matureTrees <= 0 || lumberjacks <= 0) {
            return 0;
        }
        String species = DynamicTrees.primarySpecies();
        if (species.isEmpty()) {
            return 0; // DT absent → no logs to bank
        }
        String logId = BuiltInRegistries.ITEM.getKey(DynamicTrees.logItem(species)).toString();
        int perDay = perDayLogs(matureTrees, season, lumberjacks);
        if (perDay <= 0) {
            return 0;
        }
        int total = 0;
        for (long d = 0; d < days; d++) {
            village.depositToStores(logId, perDay);
            total += perDay;
        }
        return total;
    }

    /** Logs produced in one unwatched day given the surveyed trees, season, and crew size. */
    static int perDayLogs(int matureTrees, Season season, int lumberjacks) {
        int trees = Math.min(matureTrees, ASLEEP_TREES_PER_DAY * Math.max(1, lumberjacks));
        int base = trees * ASLEEP_LOGS_PER_TREE;
        return switch (season) {
            case SPRING -> base / 2;      // planting-heavy: fewer fells (§4.3.3)
            case SUMMER -> base;
            case AUTUMN -> base + base / 2; // felling-heavy: firewood before winter
            case WINTER -> Math.max(1, base / 4); // rare short trips only
        };
    }

    private static String itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    /** The Lumberjack's sellable item ids, read live from the data-driven stock table. */
    private static Set<String> sellableIds() {
        Set<String> ids = new HashSet<>();
        StockTables.sells(RoleInstaller.LUMBERJACK.getPath()).entries()
                .forEach(e -> ids.add(e.itemId()));
        return Set.copyOf(ids);
    }
}
