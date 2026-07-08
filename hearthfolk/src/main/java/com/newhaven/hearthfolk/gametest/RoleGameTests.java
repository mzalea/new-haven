package com.newhaven.hearthfolk.gametest;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.farmer.FarmWork;
import com.newhaven.hearthfolk.shop.VillageShop;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * Role install, village discovery, offers-from-stores, and the trade-completion
 * hook end to end (§3.3/§3.4, §9.2). The trade test fires a real
 * {@code notifyTrade}, so it exercises the exact NeoForge event path the §8.1
 * spike resolved. All deterministic — no pathfinding or scheduling.
 */
@GameTestHolder(HearthfolkMod.MOD_ID)
public class RoleGameTests {

    private static Villager farmer(GameTestHelper helper, int x, int y, int z) {
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(x, y, z));
        villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.FARMER));
        return villager;
    }

    @GameTest(template = "arena")
    public void farmerRoleInstallsOnJoinButOtherProfessionsStayVanilla(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();

        Villager farmer = farmer(helper, 4, 1, 4);
        RoleInstaller.install(level, farmer);
        var farmerState = farmer.getData(HearthfolkAttachments.ROLE_STATE);
        helper.assertTrue(farmerState.role().isPresent(), "farmer got no role installed");
        helper.assertTrue(farmerState.isInstalled(RoleInstaller.FARMER, RoleInstaller.FARMER_VERSION),
                "farmer role flag/version not set");
        // Lazy village discovery (§3.1): installing the role brings a village
        // record — stores + ledger — to life around the villager.
        helper.assertTrue(VillageRegistry.get(level)
                        .findContaining(farmer.blockPosition()).isPresent(),
                "no village registered around the installed farmer");

        Villager librarian = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(6, 1, 4));
        librarian.setVillagerData(librarian.getVillagerData().setProfession(VillagerProfession.LIBRARIAN));
        RoleInstaller.install(level, librarian);
        helper.assertTrue(librarian.getData(HearthfolkAttachments.ROLE_STATE).role().isEmpty(),
                "a non-farmer profession was given a role");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void offersRebuildFromStoresWithUsesEqualToStock(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Villager farmer = farmer(helper, 3, 1, 3);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();

        // Empty stores → bare stall: zero offers, never an error (Law 4).
        VillageShop.refreshOffers(level, farmer);
        helper.assertTrue(farmer.getOffers().isEmpty(), "empty stores produced offers");

        // Stock 20 wheat: batch 4 → one offer with 5 uses (uses = stock, §3.4).
        village.depositToStores("minecraft:wheat", 20);
        VillageShop.refreshOffers(level, farmer);
        MerchantOffers offers = farmer.getOffers();
        helper.assertValueEqual(offers.size(), 1, "offer count from one stocked item");
        MerchantOffer offer = offers.get(0);
        helper.assertTrue(offer.getResult().is(Items.WHEAT), "offer sells the stocked item");
        helper.assertValueEqual(offer.getResult().getCount(), 4, "batch size per trade");
        helper.assertValueEqual(offer.getMaxUses(), 5, "remaining uses = current stock / batch");
        helper.assertTrue(offer.getCostA().is(Items.EMERALD), "offers are priced in emeralds");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void completedTradeDecrementsStoresAndCreditsTreasury(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Villager farmer = farmer(helper, 3, 1, 3);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();

        village.depositToStores("minecraft:wheat", 20);
        VillageShop.refreshOffers(level, farmer);
        MerchantOffer offer = farmer.getOffers().get(0);
        int treasuryBefore = village.economy().treasury();
        int price = offer.getCostA().getCount();

        // Fire a real completed trade through the vanilla/NeoForge path.
        farmer.setTradingPlayer(helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL));
        farmer.notifyTrade(offer);

        helper.assertValueEqual(village.stores().count("minecraft:wheat"), 16,
                "stores wheat after selling one 4-batch");
        helper.assertValueEqual(village.economy().foodStock(), 16,
                "ledger aggregate moved with the stores");
        helper.assertValueEqual(village.economy().treasury(), treasuryBefore + price,
                "treasury credited with the emeralds paid");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void buyOfferPaysTreasuryAndStocksBoughtCrops(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Villager farmer = farmer(helper, 3, 1, 3);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();

        // A seed-treasury village with no stock: no sell offers, but the buy
        // faucet is open (§3.4/§4.1.1). Find the wheat buy offer.
        VillageShop.refreshOffers(level, farmer);
        MerchantOffer wheatBuy = null;
        for (MerchantOffer o : farmer.getOffers()) {
            if (o.getResult().is(Items.EMERALD) && o.getCostA().is(Items.WHEAT)) {
                wheatBuy = o;
                break;
            }
        }
        helper.assertTrue(wheatBuy != null, "no wheat buy offer was built from the treasury budget");

        int treasuryBefore = village.economy().treasury();
        int payout = wheatBuy.getResult().getCount();
        int crops = wheatBuy.getCostA().getCount();

        farmer.setTradingPlayer(helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL));
        farmer.notifyTrade(wheatBuy);

        helper.assertValueEqual(village.stores().count("minecraft:wheat"), crops,
                "bought wheat did not land in the stores as resellable stock");
        helper.assertValueEqual(village.economy().foodStock(), crops,
                "ledger aggregate did not move with the bought stock");
        helper.assertValueEqual(village.economy().treasury(), treasuryBefore - payout,
                "treasury not debited by the emeralds paid out");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void depositMovesCarriedCropsIntoStoresKeepingSeedReserve(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Villager farmer = farmer(helper, 3, 1, 3);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();

        // Carry a harvest: wheat sells wholesale, potatoes double as seed so a
        // reserve stays back (§3.3 personal inventory).
        farmer.getInventory().addItem(new net.minecraft.world.item.ItemStack(Items.WHEAT, 20));
        farmer.getInventory().addItem(new net.minecraft.world.item.ItemStack(Items.POTATO, 5));

        int deposited = FarmWork.deposit(farmer, village);

        // All 20 wheat + (5 − 3 reserve) potato = 22 units into the stores.
        helper.assertValueEqual(deposited, 22, "deposit moved the wrong amount");
        helper.assertValueEqual(village.stores().count("minecraft:wheat"), 20, "wheat not banked");
        helper.assertValueEqual(village.stores().count("minecraft:potato"), 2, "potato reserve not kept");
        helper.assertValueEqual(village.economy().foodStock(), 22, "ledger did not move with the deposit");
        // Reserve stayed in the villager's own inventory.
        helper.assertValueEqual(FarmWork.carriedSellables(farmer), 0, "sellables left after a deposit");
        helper.succeed();
    }
}
