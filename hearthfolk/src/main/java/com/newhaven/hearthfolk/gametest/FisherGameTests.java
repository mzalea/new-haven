package com.newhaven.hearthfolk.gametest;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.fisher.FishWork;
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
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * §4.2 Fisher acceptance gate: role install, deposit-all-catch (no reserve),
 * offers from stores, and producer-only sell screen (no buy faucet). All
 * deterministic — no pathfinding or scheduling, consistent with §9.2 design.
 */
@GameTestHolder(HearthfolkMod.MOD_ID)
public class FisherGameTests {

    private static Villager fisher(GameTestHelper helper, int x, int y, int z) {
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(x, y, z));
        villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.FISHERMAN));
        return villager;
    }

    @GameTest(template = "arena")
    public void fisherRoleInstallsOnJoinAndOtherProfessionsStayVanilla(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();

        Villager f = fisher(helper, 4, 1, 4);
        RoleInstaller.install(level, f);

        var state = f.getData(HearthfolkAttachments.ROLE_STATE);
        helper.assertTrue(state.role().isPresent(), "fisher got no role installed");
        helper.assertTrue(state.isInstalled(RoleInstaller.FISHER, RoleInstaller.FISHER_VERSION),
                "fisher role flag/version not set");
        helper.assertTrue(VillageRegistry.get(level)
                        .findContaining(f.blockPosition()).isPresent(),
                "no village registered around the installed fisher");

        Villager librarian = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(6, 1, 4));
        librarian.setVillagerData(librarian.getVillagerData().setProfession(VillagerProfession.LIBRARIAN));
        RoleInstaller.install(level, librarian);
        helper.assertTrue(librarian.getData(HearthfolkAttachments.ROLE_STATE).role().isEmpty(),
                "librarian was given a role");

        helper.succeed();
    }

    @GameTest(template = "arena")
    public void depositMovesAllCatchWithNoReserve(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();

        Villager f = fisher(helper, 3, 1, 3);
        RoleInstaller.install(level, f);
        Village village = VillageRegistry.get(level)
                .findContaining(f.blockPosition()).orElseThrow();

        // Fish carry no seed reserve — every unit in inventory goes to stores (§3.3).
        f.getInventory().addItem(new net.minecraft.world.item.ItemStack(Items.COD, 6));
        f.getInventory().addItem(new net.minecraft.world.item.ItemStack(Items.SALMON, 3));

        int deposited = FishWork.deposit(f, village);

        helper.assertValueEqual(deposited, 9, "deposit moved the wrong count");
        helper.assertValueEqual(village.stores().count("minecraft:cod"), 6, "cod not banked");
        helper.assertValueEqual(village.stores().count("minecraft:salmon"), 3, "salmon not banked");
        helper.assertValueEqual(village.economy().foodStock(), 9, "ledger did not move with deposit");
        helper.assertValueEqual(FishWork.carriedCatch(f), 0, "catch left after deposit");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void fisherOffersRebuildFromStoresAndHasNoBuyFaucet(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();

        Villager f = fisher(helper, 3, 1, 3);
        RoleInstaller.install(level, f);
        Village village = VillageRegistry.get(level)
                .findContaining(f.blockPosition()).orElseThrow();

        // Fisher is a producer — no buy offers even with a treasury balance.
        VillageShop.refreshOffers(level, f);
        boolean hasBuyOffer = f.getOffers().stream()
                .anyMatch(o -> o.getResult().is(Items.EMERALD));
        helper.assertTrue(!hasBuyOffer, "fisher showed buy offers but it is a producer role");

        // Stock 6 cod: batch 3 → one sell offer with 2 uses.
        village.depositToStores("minecraft:cod", 6);
        VillageShop.refreshOffers(level, f);
        MerchantOffer codSell = null;
        for (MerchantOffer o : f.getOffers()) {
            if (o.getResult().is(Items.COD)) {
                codSell = o;
                break;
            }
        }
        helper.assertTrue(codSell != null, "no cod sell offer after stocking cod");
        helper.assertValueEqual(codSell.getResult().getCount(), 3, "cod batch size per trade");
        helper.assertValueEqual(codSell.getMaxUses(), 2, "remaining uses = 6 stock / 3 batch");
        helper.assertTrue(codSell.getCostA().is(Items.EMERALD), "sell offers are priced in emeralds");
        helper.succeed();
    }
}
