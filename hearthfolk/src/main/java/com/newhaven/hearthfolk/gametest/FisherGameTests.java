package com.newhaven.hearthfolk.gametest;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.fisher.FisherGoFish;
import com.newhaven.hearthfolk.role.fisher.FishTuning;
import com.newhaven.hearthfolk.role.fisher.FishWork;
import com.newhaven.hearthfolk.role.fisher.FishingSpot;
import com.newhaven.hearthfolk.role.fisher.LocateFishingSpot;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import com.newhaven.hearthfolk.shop.VillageShop;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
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

    // --- §4.2.2 stagecraft: locate, catch chain, degrade, clean interruption ---

    /**
     * Build a 2-deep water column with a plank dock on one edge and plain dirt
     * shoreline on the other; {@link LocateFishingSpot} must pick the dock (the
     * plank preference — structure-mod docks qualify for free, §4.2.2).
     */
    @GameTest(template = "arena")
    public void locatePrefersDockOverShoreline(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();

        Villager f = fisher(helper, 5, 1, 3);
        RoleInstaller.install(level, f);
        Village village = VillageRegistry.get(level)
                .findContaining(f.blockPosition()).orElseThrow();

        // 2-deep water column at (5,{1,2},5); dock plank at (5,2,4), shore dirt at (5,2,6).
        helper.setBlock(new BlockPos(5, 2, 5), Blocks.WATER);
        helper.setBlock(new BlockPos(5, 1, 5), Blocks.WATER);
        helper.setBlock(new BlockPos(5, 2, 4), Blocks.OAK_PLANKS);
        helper.setBlock(new BlockPos(5, 2, 6), Blocks.DIRT);

        Optional<FishingSpot> spot = LocateFishingSpot.find(level, village);
        helper.assertTrue(spot.isPresent(), "a 2-deep pool with an adjacent stand block must yield a spot");
        helper.assertTrue(spot.get().dock(), "the plank dock must be preferred over the dirt shoreline");
        helper.succeed();
    }

    /**
     * No qualifying water anywhere → the Fisher degrades cleanly: no spot, the
     * stagecraft tick is a harmless no-op, nothing errors or stalls (§4.2.2
     * no-water village; environment contract, behaviors note §1b).
     */
    @GameTest(template = "arena")
    public void noWaterDegradesWithoutError(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Villager f = fisher(helper, 4, 1, 4);

        FisherGoFish state = new FisherGoFish();
        state.rememberSpot(Optional.empty(), 0L);
        helper.assertTrue(!state.hasSpot(0L), "no water means no known spot for the day");
        // Ticking a spot-less Fisher must not throw or equip a rod.
        boolean banked = state.tick(level, f, false, FisherDriverInterval());
        helper.assertTrue(!banked, "a spot-less Fisher banks nothing");
        helper.assertTrue(f.getMainHandItem().isEmpty(), "no spot → no rod equipped");
        helper.succeed();
    }

    /**
     * Drive the catch chain: at the spot, the Fisher equips a rod, casts, and on
     * a catch moment rolls a fish, holds it for the reveal, then banks it — and
     * {@link FishWork#deposit} moves it into village stores (§4.2.2 catch reveal
     * + DepositCatch).
     */
    @GameTest(template = "arena")
    public void catchRevealBanksFishThenDeposits(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();

        Villager f = fisher(helper, 5, 1, 3);
        RoleInstaller.install(level, f);
        Village village = VillageRegistry.get(level)
                .findContaining(f.blockPosition()).orElseThrow();

        helper.setBlock(new BlockPos(5, 2, 5), Blocks.WATER);
        helper.setBlock(new BlockPos(5, 1, 5), Blocks.WATER);
        helper.setBlock(new BlockPos(5, 2, 4), Blocks.OAK_PLANKS);
        FishingSpot spot = LocateFishingSpot.find(level, village).orElseThrow();

        // Stand the Fisher on the located block so the "at spot" gate passes.
        Vec3 stand = Vec3.atBottomCenterOf(spot.stand().above());
        f.setPos(stand.x, stand.y, stand.z);

        FisherGoFish state = new FisherGoFish();
        state.rememberSpot(Optional.of(spot), 0L);

        state.tick(level, f, false, 4); // approach → cast: rod in hand
        helper.assertTrue(f.getMainHandItem().is(Items.FISHING_ROD), "rod equipped once casting");

        state.forceCatchNow();
        state.tick(level, f, false, 4);            // catch moment: fish in hand (reveal)
        helper.assertTrue(!f.getMainHandItem().is(Items.FISHING_ROD),
                "the rolled fish is held during the catch reveal, not the rod");

        boolean banked = state.tick(level, f, false, FishTuning.CATCH_REVEAL_TICKS); // reveal ends → bank
        helper.assertTrue(banked, "the reveal must end by banking the catch to inventory");
        int carried = FishWork.carriedCatch(f);
        helper.assertTrue(carried > 0, "a fish must land in the Fisher's inventory after the catch");

        int deposited = FishWork.deposit(f, village);
        helper.assertValueEqual(deposited, carried, "all caught fish deposit to stores");
        helper.assertTrue(village.stores().total() >= carried, "the catch reached village stores");
        helper.succeed();
    }

    /**
     * Clean interruption (§4.2.2): once fishing, {@link FisherGoFish#release}
     * restores the held rod to an empty hand — no orphaned equipment on abort,
     * MEET, deposit, chunk-unload, or death.
     */
    @GameTest(template = "arena")
    public void releaseRestoresEmptyHand(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();

        Villager f = fisher(helper, 5, 1, 3);
        RoleInstaller.install(level, f);
        Village village = VillageRegistry.get(level)
                .findContaining(f.blockPosition()).orElseThrow();

        helper.setBlock(new BlockPos(5, 2, 5), Blocks.WATER);
        helper.setBlock(new BlockPos(5, 1, 5), Blocks.WATER);
        helper.setBlock(new BlockPos(5, 2, 4), Blocks.OAK_PLANKS);
        FishingSpot spot = LocateFishingSpot.find(level, village).orElseThrow();
        Vec3 stand = Vec3.atBottomCenterOf(spot.stand().above());
        f.setPos(stand.x, stand.y, stand.z);

        FisherGoFish state = new FisherGoFish();
        state.rememberSpot(Optional.of(spot), 0L);
        state.tick(level, f, false, 4);
        helper.assertTrue(f.getMainHandItem().is(Items.FISHING_ROD), "rod equipped while fishing");

        state.release(f);
        helper.assertTrue(f.getMainHandItem().isEmpty(), "release must restore an empty hand");
        helper.succeed();
    }

    /** The stagecraft cadence, mirrored so the no-water tick uses a real elapsed value. */
    private static int FisherDriverInterval() {
        return 4;
    }
}
