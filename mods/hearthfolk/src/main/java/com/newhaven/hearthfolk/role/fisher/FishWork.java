package com.newhaven.hearthfolk.role.fisher;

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
 * The Fisher's economy beat (spec §4.2.2 DepositCatch): move harvested fish
 * from the villager's personal inventory into the village stores, crediting
 * the ledger. Fish have no seed reserve — all sellable catch transfers on
 * deposit (§3.3, contrast with Farmer's SEED_RESERVE).
 *
 * <p>Kept separate from the stagecraft (GoFish) so the economy effect
 * unit-tests and RCON-asserts without pathfinding timing. Mirror of
 * {@link com.newhaven.hearthfolk.role.farmer.FarmWork}.
 */
public final class FishWork {

    /** Carry this many fish before an early deposit run fires. */
    public static final int DEPOSIT_THRESHOLD = 4;

    private FishWork() {}

    /**
     * Transfer all sellable fish from personal inventory to village stores.
     * Returns the count deposited.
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

    /** Sellable fish in inventory — the deposit-ready count. */
    public static int carriedCatch(Villager villager) {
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

    private static String itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    /** The Fisher's sellable item ids, read live from the data-driven stock table. */
    /** True when the Fisher's stock table sells this item — the keepable-catch test. */
    static boolean sellable(ItemStack stack) {
        return sellableIds().contains(itemId(stack));
    }

    private static Set<String> sellableIds() {
        Set<String> ids = new HashSet<>();
        StockTables.sells(RoleInstaller.FISHER.getPath()).entries()
                .forEach(e -> ids.add(e.itemId()));
        return Set.copyOf(ids);
    }
}
