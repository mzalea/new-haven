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

    private static Villager fisher(GameTestHelper helper, int x, int y, int z) {
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(x, y, z));
        villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.FISHERMAN));
        return villager;
    }

    /**
     * The data-driven cutover (ruling 2026-07-10 §3.2): a role's served offers
     * come from its {@code data/hearthfolk/stock_tables/<role>.json} file, loaded
     * on datapack reload — not from a compiled table. Proven cross-role with the
     * Fisher, whose numbers now live only in {@code fisher.json}: stocking cod
     * yields a cod offer at that file's batch size, and an item absent from the
     * file (wheat) never becomes a Fisher offer.
     */
    @GameTest(template = "arena")
    public void offersComeFromDataDrivenStockTable(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager fisher = fisher(helper, 3, 1, 3);
        RoleInstaller.install(level, fisher);
        Village village = VillageRegistry.get(level)
                .findContaining(fisher.blockPosition()).orElseThrow();

        // cod is in fisher.json at batch_size 3; wheat is not in the Fisher file.
        village.depositToStores("minecraft:cod", 12);
        village.depositToStores("minecraft:wheat", 20);
        VillageShop.refreshOffers(level, fisher);

        MerchantOffer codSell = null;
        boolean wheatOffered = false;
        for (MerchantOffer o : fisher.getOffers()) {
            if (o.getResult().is(Items.COD)) {
                codSell = o;
            }
            if (o.getResult().is(Items.WHEAT)) {
                wheatOffered = true;
            }
        }
        helper.assertTrue(codSell != null, "Fisher served no cod offer from fisher.json");
        helper.assertValueEqual(codSell.getResult().getCount(), 3,
                "cod batch size must match fisher.json (batch_size 3)");
        helper.assertValueEqual(codSell.getMaxUses(), 4, "remaining uses = stock 12 / batch 3");
        helper.assertTrue(!wheatOffered,
                "wheat is absent from the Fisher's data table and must not be offered");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void farmerRoleInstallsOnJoinButOtherProfessionsStayVanilla(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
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
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager farmer = farmer(helper, 3, 1, 3);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();

        // Empty stores → no sell offers (Law 4: bare stall). Buy faucet may still
        // run from treasury even with empty stores (§4.1.1), so check sell side only.
        VillageShop.refreshOffers(level, farmer);
        boolean hasSellOffer = farmer.getOffers().stream()
                .anyMatch(o -> !o.getResult().is(Items.EMERALD));
        helper.assertTrue(!hasSellOffer, "empty stores produced sell offers");

        // Stock 20 wheat: batch 4 → one wheat sell offer with 5 uses (§3.4).
        village.depositToStores("minecraft:wheat", 20);
        VillageShop.refreshOffers(level, farmer);
        MerchantOffer wheatSell = null;
        for (MerchantOffer o : farmer.getOffers()) {
            if (o.getResult().is(Items.WHEAT)) {
                wheatSell = o;
                break;
            }
        }
        helper.assertTrue(wheatSell != null, "no wheat sell offer after stocking wheat");
        helper.assertValueEqual(wheatSell.getResult().getCount(), 4, "batch size per trade");
        helper.assertValueEqual(wheatSell.getMaxUses(), 5, "remaining uses = current stock / batch");
        helper.assertTrue(wheatSell.getCostA().is(Items.EMERALD), "sell offers are priced in emeralds");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void completedTradeDecrementsStoresAndCreditsTreasury(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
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
        VillageRegistry.get(helper.getLevel()).reset();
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
        VillageRegistry.get(helper.getLevel()).reset();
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

    @GameTest(template = "arena")
    public void farmerDeathLeavesStoresIntactAndAReplacementPicksUp(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager farmer = farmer(helper, 3, 1, 3);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();
        village.depositToStores("minecraft:wheat", 20);

        int treasuryBefore = village.economy().treasury();
        int foodBefore = village.economy().foodStock();
        int villageCount = VillageRegistry.get(level).count();

        // The farmer dies. Its surplus is already banked in the stores (nothing
        // to rob, nothing orphaned, §3.3) — the village record is untouched.
        farmer.discard();
        helper.assertValueEqual(village.stores().count("minecraft:wheat"), 20,
                "stores lost stock when the farmer died");
        helper.assertValueEqual(village.economy().treasury(), treasuryBefore, "treasury moved on death");
        helper.assertValueEqual(village.economy().foodStock(), foodBefore, "ledger moved on death");

        // A replacement farmer joins the *same* village and takes over the work
        // — no orphaned state, no duplicate village (§4.1.5).
        Villager replacement = farmer(helper, 5, 1, 5);
        RoleInstaller.install(level, replacement);
        helper.assertTrue(replacement.getData(HearthfolkAttachments.ROLE_STATE).role().isPresent(),
                "replacement farmer got no role");
        helper.assertValueEqual(VillageRegistry.get(level).count(), villageCount,
                "a replacement farmer spawned a duplicate village");
        helper.assertTrue(VillageRegistry.get(level)
                        .findContaining(replacement.blockPosition()).orElseThrow().id().equals(village.id()),
                "replacement joined a different village than the dead farmer's");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void curedFarmerReinstallsRoleIntoTheSameVillage(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager farmer = farmer(helper, 3, 1, 3);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();
        int villageCount = VillageRegistry.get(level).count();

        // Zombification drops the per-entity attachment; on cure the villager
        // rejoins the world with default state. Model that, then run the join
        // hook (RoleInstaller.install) — the role must reinstall cleanly into the
        // existing village, not spawn a fresh one (§4.1.5 zombify round-trip).
        farmer.setData(HearthfolkAttachments.ROLE_STATE,
                com.newhaven.hearthfolk.VillagerRoleState.DEFAULT);
        helper.assertTrue(farmer.getData(HearthfolkAttachments.ROLE_STATE).role().isEmpty(),
                "cleared role state did not take");

        RoleInstaller.install(level, farmer);
        helper.assertTrue(farmer.getData(HearthfolkAttachments.ROLE_STATE)
                        .isInstalled(RoleInstaller.FARMER, RoleInstaller.FARMER_VERSION),
                "role did not reinstall on the cured farmer");
        helper.assertValueEqual(VillageRegistry.get(level).count(), villageCount,
                "cure created a duplicate village");
        helper.assertTrue(VillageRegistry.get(level)
                        .findContaining(farmer.blockPosition()).orElseThrow().id().equals(village.id()),
                "cured farmer bound to a different village");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void wakeReconciliationFastForwardsAndSettlesStores(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager farmer = farmer(helper, 3, 1, 3);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();

        // A village left unvisited resolves its days in closed form on wake
        // (§3.6). Fast-forward five days against the debug survey and assert the
        // per-item stores settle to exactly the ledger's aggregate — the
        // conservation invariant the whole reconciliation rests on.
        long start = village.economy().lastSimulatedDay();
        village.reconcileTo(start + 5,
                new com.newhaven.hearthfolk.economy.EnvironmentSurvey(64, 1, 1),
                com.newhaven.hearthfolk.economy.Season.SPRING,
                com.newhaven.hearthfolk.economy.LedgerConfig.DEFAULT,
                com.newhaven.hearthfolk.role.StockTables.sells(RoleInstaller.FARMER.getPath()));

        helper.assertValueEqual((int) (village.economy().lastSimulatedDay() - start), 5,
                "wake did not advance the ledger by the elapsed days");
        helper.assertValueEqual(village.stores().total(), village.economy().foodStock(),
                "stores did not settle to the ledger aggregate on wake");
        helper.assertTrue(village.economy().foodStock() > 0, "five fed days produced no surplus");
        helper.succeed();
    }
}
