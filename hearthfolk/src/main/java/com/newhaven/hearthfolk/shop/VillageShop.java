package com.newhaven.hearthfolk.shop;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.economy.LedgerConfig;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.StockTable;
import com.newhaven.hearthfolk.role.butcher.ButcherBuy;
import com.newhaven.hearthfolk.role.butcher.ButcherStock;
import com.newhaven.hearthfolk.role.farmer.FarmerBuy;
import com.newhaven.hearthfolk.role.farmer.FarmerStock;
import com.newhaven.hearthfolk.role.fisher.FisherStock;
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
        StockTable table = tableFor(state.role().orElse(RoleInstaller.FARMER));
        List<OfferSpec> specs = new ArrayList<>(OfferBuilder.build(
                village.stores().view(), table, stockCap, village.economy().tier()));
        // Buy-offers are role-specific (buy-list doctrine, §5): the Farmer buys
        // crops (§4.1.1) and the Butcher buys raw meats and fish — the headline
        // faucet (§5.1.1). Producer roles like the Fisher sell only. Both lists
        // draw on the same treasury-funded daily budget, so the village-level
        // cap holds no matter how many buying roles it has.
        StockTable buyTable = buyTableFor(state.role().orElse(null));
        if (buyTable != null) {
            specs.addAll(OfferBuilder.buildBuys(buyTable, village.buyBudgetToday(config)));
        }

        MerchantOffers offers = villager.getOffers();
        offers.clear();
        for (OfferSpec spec : specs) {
            ResourceLocation itemId = ResourceLocation.tryParse(spec.itemId());
            Item item = itemId == null ? Items.AIR : BuiltInRegistries.ITEM.get(itemId);
            if (item == Items.AIR) {
                LOGGER.warn("stock table references unknown item '{}'; skipping offer", spec.itemId());
                continue;
            }
            MerchantOffer offer = spec.buy()
                    // Buy: player brings crops, village pays emeralds (slots swapped).
                    ? new MerchantOffer(
                            new ItemCost(item, spec.batchSize()),
                            new ItemStack(Items.EMERALD, spec.emeraldCost()),
                            spec.uses(), /* xp */ 2, /* priceMultiplier */ 0.0f)
                    // Sell: player pays emeralds, village gives crops.
                    : new MerchantOffer(
                            new ItemCost(Items.EMERALD, spec.emeraldCost()),
                            new ItemStack(item, spec.batchSize()),
                            spec.uses(), /* xp */ 2, /* priceMultiplier */ 0.0f);
            offers.add(offer);
        }
        return specs;
    }

    private static StockTable tableFor(net.minecraft.resources.ResourceLocation role) {
        if (RoleInstaller.FARMER.equals(role)) return FarmerStock.TABLE;
        if (RoleInstaller.FISHER.equals(role)) return FisherStock.TABLE;
        if (RoleInstaller.BUTCHER.equals(role)) return ButcherStock.TABLE;
        return FarmerStock.TABLE;
    }

    /** The role's buy list, or null for producer/service roles that buy nothing. */
    @javax.annotation.Nullable
    private static StockTable buyTableFor(@javax.annotation.Nullable net.minecraft.resources.ResourceLocation role) {
        if (RoleInstaller.FARMER.equals(role)) return FarmerBuy.TABLE;
        if (RoleInstaller.BUTCHER.equals(role)) return ButcherBuy.TABLE;
        return null;
    }
}
