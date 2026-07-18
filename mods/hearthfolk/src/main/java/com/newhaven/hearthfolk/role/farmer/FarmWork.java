package com.newhaven.hearthfolk.role.farmer;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.StockTables;
import com.newhaven.hearthfolk.village.DayClock;
import com.newhaven.hearthfolk.village.Village;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;

/**
 * The WORK theater's economy beat (spec §4.1.2): execute the {@link FarmPlan}
 * decision that has a conserved, checkable effect — {@code DEPOSIT_TO_STORES},
 * moving harvested surplus from the villager's personal inventory into the
 * village stores. Under the 2026-07-10 ruling this deposit <em>is</em> the
 * village's awake-day production: what the tend beat actually harvested is
 * what gets banked, and the day rollover adds no closed-form production on
 * top ({@code Ledger.resolveTheaterDay}). No crops planted → nothing
 * harvested → nothing banked.
 *
 * <p>The tend beat is the reused vanilla {@code HarvestFarmland} behavior
 * (§4.1.2) — an implementation detail we own and may replace. Verified against
 * the 21.1.235 sources: it breaks max-age {@code CropBlock}s (drops land in the
 * villager's inventory via vanilla pickup) and replants air-above-farmland from
 * any inventory item tagged {@code minecraft:villager_plantable_seeds}, one
 * plant per work stop. That replant path is how the Farmer-role spring-replant
 * responsibility (ruling §1) is discharged, including post-frost-kill bare
 * fields — provided seeds remain in inventory and {@code mobGriefing} is on.
 *
 * <p>Personal inventory keeps a seed reserve (§3.3) to protect exactly that:
 * wheat/beetroot seeds are never sellable, and self-planting crops
 * (carrot/potato) hold back {@value #SEED_RESERVE} from every deposit, so a
 * farmer never banks itself out of next season's planting. Reserve depth is
 * an §8.2 placeholder.
 */
public final class FarmWork {

    /** Carry this many sellables past the reserve before a deposit run fires. */
    public static final int DEPOSIT_THRESHOLD = 8;
    /** Replant crops kept in personal inventory (§3.3 seed reserve). */
    public static final int SEED_RESERVE = 3;

    /** Sellables that double as their own planting stock (kept in reserve). */
    private static final Set<String> REPLANT_RESERVED = Set.of("minecraft:carrot", "minecraft:potato");

    private FarmWork() {}

    /** Snapshot a live villager for the pure {@link FarmPlan} decision. */
    public static FarmSnapshot snapshot(Villager villager, ServerLevel level, Season season) {
        DayClock.Band band = DayClock.bandAt(level.getDayTime());
        return new FarmSnapshot(season, band, carriedSellables(villager), DEPOSIT_THRESHOLD, false);
    }

    /**
     * Execute the plan's economy effect. Only {@code DEPOSIT_TO_STORES} moves
     * conserved state; the movement/fireside/social actions are vanilla-driven
     * theater with no ledger effect here. Returns the count deposited (0 otherwise).
     */
    public static int run(Villager villager, Village village, FarmPlan.Action action) {
        return action == FarmPlan.Action.DEPOSIT_TO_STORES ? deposit(villager, village) : 0;
    }

    /**
     * Transfer sellables above the seed reserve from personal inventory to the
     * village stores (§3.3 deposit theater), crediting the ledger. Conserves
     * items: what leaves the inventory equals what the stores gain.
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
                continue; // seeds, tools, food-to-eat stay in personal inventory
            }
            int move = stack.getCount() - reserveFor(id);
            if (move <= 0) {
                continue;
            }
            village.depositToStores(id, move);
            stack.shrink(move);
            deposited += move;
        }
        return deposited;
    }

    /** Sellable items in inventory beyond the reserve — the deposit-ready count. */
    public static int carriedSellables(Villager villager) {
        SimpleContainer inv = villager.getInventory();
        Set<String> sellable = sellableIds();
        int total = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            String id = itemId(stack);
            if (sellable.contains(id)) {
                total += Math.max(0, stack.getCount() - reserveFor(id));
            }
        }
        return total;
    }

    private static int reserveFor(String itemId) {
        return REPLANT_RESERVED.contains(itemId) ? SEED_RESERVE : 0;
    }

    private static String itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    /** The Farmer's sellable item ids, read live from the data-driven stock table. */
    private static Set<String> sellableIds() {
        Set<String> ids = new HashSet<>();
        StockTables.sells(RoleInstaller.FARMER.getPath()).entries()
                .forEach(e -> ids.add(e.itemId()));
        return Set.copyOf(ids);
    }
}
