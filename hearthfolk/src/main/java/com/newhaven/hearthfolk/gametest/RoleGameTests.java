package com.newhaven.hearthfolk.gametest;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.shop.HearthfolkBlocks;
import com.newhaven.hearthfolk.shop.ShopStandBlockEntity;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * Role install, one-shot claim, and the trade-completion hook end to end
 * (§4.1.2, §9.2). The trade test fires a real {@code notifyTrade}, so it
 * exercises the exact NeoForge event path the §8.1 spike resolved.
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

        Villager librarian = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(6, 1, 4));
        librarian.setVillagerData(librarian.getVillagerData().setProfession(VillagerProfession.LIBRARIAN));
        RoleInstaller.install(level, librarian);
        helper.assertTrue(librarian.getData(HearthfolkAttachments.ROLE_STATE).role().isEmpty(),
                "a non-farmer profession was given a role");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void farmerClaimsNearbyStandOnInstall(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos standRel = new BlockPos(3, 1, 3);
        helper.setBlock(standRel, HearthfolkBlocks.SHOP_STAND.get());

        Villager farmer = farmer(helper, 3, 1, 5);
        RoleInstaller.install(level, farmer);

        if (!(helper.getBlockEntity(standRel) instanceof ShopStandBlockEntity stand)) {
            helper.fail("no stand block entity");
            return;
        }
        helper.assertTrue(stand.isOwner(farmer.getUUID()), "farmer did not claim the nearby stand");
        helper.assertTrue(farmer.getData(HearthfolkAttachments.ROLE_STATE).hasClaim(),
                "villager attachment has no claim");
        helper.assertTrue(VillageRegistry.get(level).findContaining(helper.absolutePos(standRel)).isPresent(),
                "no village registered around the claimed stand");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void completedTradeDrainsStandAndCreditsTreasury(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos standRel = new BlockPos(3, 1, 3);
        helper.setBlock(standRel, HearthfolkBlocks.SHOP_STAND.get());
        if (!(helper.getBlockEntity(standRel) instanceof ShopStandBlockEntity stand)) {
            helper.fail("no stand block entity");
            return;
        }
        stand.deposit(new ItemStack(Items.WHEAT, 20));

        Villager farmer = farmer(helper, 3, 1, 5);
        RoleInstaller.install(level, farmer);

        BlockPos standAbs = helper.absolutePos(standRel);
        Village village = VillageRegistry.get(level).findContaining(standAbs).orElseThrow();
        int treasuryBefore = village.economy().treasury();

        // Fire a real completed trade: 2 emeralds for 5 wheat.
        farmer.setTradingPlayer(helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL));
        MerchantOffer offer = new MerchantOffer(
                new ItemCost(Items.EMERALD, 2), new ItemStack(Items.WHEAT, 5), 16, 2, 0.0f);
        farmer.notifyTrade(offer);

        helper.assertValueEqual(stand.countOf(new ItemStack(Items.WHEAT)), 15,
                "stand wheat after sale");
        helper.assertValueEqual(village.economy().treasury(), treasuryBefore + 2,
                "treasury credited with the emeralds paid");
        helper.succeed();
    }
}
