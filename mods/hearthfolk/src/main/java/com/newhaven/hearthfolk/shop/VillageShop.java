package com.newhaven.hearthfolk.shop;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.economy.LedgerConfig;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.StockTable;
import com.newhaven.hearthfolk.role.StockTables;
import com.newhaven.hearthfolk.role.cartographer.SeaChartOffers;
import java.util.ArrayList;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The trading screen is the shopfront (spec §3.3/§3.4): when a player interacts
 * with a role-bearing villager, its {@code MerchantOffers} are rebuilt from the
 * village's actual stores before vanilla opens the screen. Remaining uses =
 * current stock, so items visibly sell out and restock as villagers work.
 * Cheap and lazy — rebuild on interact, zero tick cost (Law 7).
 *
 * <p>Villagers without an installed role keep their pure vanilla trades (§3.2).
 * The vanilla gossip discount applies on top for free in {@code startTrading}.
 */
@EventBusSubscriber(modid = HearthfolkMod.MOD_ID)
public final class VillageShop {

    private static final Logger LOGGER = LoggerFactory.getLogger(VillageShop.class);

    private VillageShop() {}

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getTarget() instanceof Villager villager
                && event.getLevel() instanceof ServerLevel level) {
            refreshOffers(level, villager);
        }
    }

    /**
     * Rebuild this villager's offers from its village's stores. Returns the
     * specs used (for the debug command's readout); an empty list means either
     * a role-less villager (left untouched) or an empty store (offers cleared —
     * "bare stall today", Law 4, never an error).
     */
    public static List<OfferSpec> refreshOffers(ServerLevel level, Villager villager) {
        var state = villager.getData(HearthfolkAttachments.ROLE_STATE);
        if (state.role().isEmpty()) {
            return List.of(); // vanilla villager, vanilla trades
        }
        Village village = VillageRegistry.get(level)
                .findContaining(villager.blockPosition()).orElse(null);
        if (village == null) {
            return List.of(); // no village yet — installer creates one on next join
        }
        LedgerConfig config = LedgerConfig.DEFAULT;
        int stockCap = config.stockCap(village.economy().tier());
        String rolePath = state.role().orElse(RoleInstaller.FARMER).getPath();

        // The Cartographer is a service, not a stores producer (spec §5.5): it
        // sells no stored items, so it skips the stock-table path entirely (which
        // would only warn on an empty table) and offers sea charts built live from
        // structure locates instead. Buys nothing.
        if (RoleInstaller.CARTOGRAPHER.getPath().equals(rolePath)) {
            MerchantOffers cartOffers = villager.getOffers();
            cartOffers.clear();
            cartOffers.addAll(SeaChartOffers.build(level, villager, village));
            return List.of();
        }

        StockTable table = StockTables.sells(rolePath);
        List<OfferSpec> specs = new ArrayList<>(OfferBuilder.build(
                village.stores().view(), table, stockCap, village.economy().tier()));
        // Buy-offers are role-specific and data-driven: a role's file supplies a
        // treasury-funded emerald faucet (§4.1.1) only if it has a buy list. The
        // Farmer buys crops and the Butcher buys raw meats and fish — the
        // headline faucet (§5.1.1); producer roles like the Fisher sell only
        // (empty buys). All buy lists draw on the same treasury-funded daily
        // budget, so the village-level cap holds however many roles buy.
        StockTable buys = StockTables.buys(rolePath);
        if (!buys.entries().isEmpty()) {
            specs.addAll(OfferBuilder.buildBuys(buys, village.buyBudgetToday(config)));
        }

        MerchantOffers offers = villager.getOffers();
        offers.clear();
        for (OfferSpec spec : specs) {
            if (spec.buy()) {
                // Buy: player brings crops, village pays emeralds (slots swapped).
                // Buy lists are plain items (no potion variants), so a bare
                // registry lookup is enough for the cost slot.
                ResourceLocation itemId = ResourceLocation.tryParse(spec.itemId());
                Item item = itemId == null ? Items.AIR : BuiltInRegistries.ITEM.get(itemId);
                if (item == Items.AIR) {
                    LOGGER.warn("buy table references unknown item '{}'; skipping offer", spec.itemId());
                    continue;
                }
                offers.add(new MerchantOffer(
                        new ItemCost(item, spec.batchSize()),
                        new ItemStack(Items.EMERALD, spec.emeraldCost()),
                        spec.uses(), /* xp */ 2, /* priceMultiplier */ 0.0f));
            } else {
                // Sell: player pays emeralds, village gives the item — resolved
                // through StoreItems so potion variants (§5.3) carry their brew.
                ItemStack result = StoreItems.toStack(spec.itemId(), spec.batchSize());
                if (result.isEmpty()) {
                    LOGGER.warn("stock table references unknown item '{}'; skipping offer", spec.itemId());
                    continue;
                }
                offers.add(new MerchantOffer(
                        new ItemCost(Items.EMERALD, spec.emeraldCost()),
                        result,
                        spec.uses(), /* xp */ 2, /* priceMultiplier */ 0.0f));
            }
        }
        return specs;
    }
}
