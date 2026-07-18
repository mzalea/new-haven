package com.newhaven.hearthfolk.gametest;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.lumberjack.DynamicTrees;
import com.newhaven.hearthfolk.role.lumberjack.GroveTrip;
import com.newhaven.hearthfolk.role.lumberjack.LocateGrove;
import com.newhaven.hearthfolk.role.lumberjack.LumberWork;
import com.newhaven.hearthfolk.role.lumberjack.PlantSaplingRounds;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * §4.3 Lumberjack acceptance gate — everything verifiable without Dynamic Trees
 * on the headless test runtime (the moddev GameTest server ships no modded
 * content). Role install, the deposit economy beat, the environment-contract
 * survey with no trees, the DT-disabled fallback (fell is a clean no-op on a
 * vanilla log — spec §4.3.2 "role still functions as planter"), and the trip's
 * held-item narration + clean release. The real DT plant/fell round-trip is
 * verified on the live :25900 server that runs the actual DT 1.7.2 jar
 * (STATUS.md) — see the lane brief §4 DT-integration stance.
 */
@GameTestHolder(HearthfolkMod.MOD_ID)
public class LumberjackGameTests {

    private static Villager lumberjack(GameTestHelper helper, int x, int y, int z) {
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(x, y, z));
        villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.FLETCHER));
        return villager;
    }

    @GameTest(template = "arena")
    public void roleInstallsOnFletcherAndOthersStayVanilla(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();

        Villager l = lumberjack(helper, 4, 1, 4);
        RoleInstaller.install(level, l);

        var state = l.getData(HearthfolkAttachments.ROLE_STATE);
        helper.assertTrue(state.isInstalled(RoleInstaller.LUMBERJACK, RoleInstaller.LUMBERJACK_VERSION),
                "lumberjack role flag/version not set on a fletcher");
        helper.assertTrue(VillageRegistry.get(level).findContaining(l.blockPosition()).isPresent(),
                "no village registered around the installed lumberjack");

        Villager librarian = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(6, 1, 4));
        librarian.setVillagerData(librarian.getVillagerData().setProfession(VillagerProfession.LIBRARIAN));
        RoleInstaller.install(level, librarian);
        helper.assertTrue(librarian.getData(HearthfolkAttachments.ROLE_STATE).role().isEmpty(),
                "librarian was given a role");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void depositMovesAllWoodToStoresAndLedger(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();

        Villager l = lumberjack(helper, 3, 1, 3);
        RoleInstaller.install(level, l);
        Village village = VillageRegistry.get(level).findContaining(l.blockPosition()).orElseThrow();

        // Felled logs carry no reserve — every sellable log banks (§3.3).
        l.getInventory().addItem(new ItemStack(Items.OAK_LOG, 5));
        l.getInventory().addItem(new ItemStack(Items.BIRCH_LOG, 3));
        int carried = LumberWork.carriedWood(l);
        helper.assertValueEqual(carried, 8, "carried wood miscounted from the stock table");

        int deposited = LumberWork.deposit(l, village);
        helper.assertValueEqual(deposited, 8, "deposit moved the wrong count");
        helper.assertValueEqual(village.stores().count("minecraft:oak_log"), 5, "oak logs not banked");
        helper.assertValueEqual(village.stores().count("minecraft:birch_log"), 3, "birch logs not banked");
        helper.assertValueEqual(village.economy().foodStock(), 8, "ledger did not move with deposit");
        helper.assertValueEqual(LumberWork.carriedWood(l), 0, "wood left after deposit");
        helper.succeed();
    }

    /**
     * Environment contract (§1b): a bare village with no DT trees and no DT
     * saplings surveys as un-fellable and un-plantable — the plan floors to the
     * job-site beat, wood honestly zero. The survey must never throw on a
     * DT-less world.
     */
    @GameTest(template = "arena")
    public void barrenVillageSurveysAsUnfellableUnplantable(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();

        Villager l = lumberjack(helper, 4, 1, 4);
        RoleInstaller.install(level, l);
        Village village = VillageRegistry.get(level).findContaining(l.blockPosition()).orElseThrow();

        LocateGrove.GroveSurvey survey = LocateGrove.find(level, village);
        helper.assertTrue(survey.fellTarget().isEmpty(), "no DT tree, yet a fell target was found");
        helper.assertValueEqual(survey.matureTrees(), 0, "no DT tree, yet mature trees counted");
        helper.assertTrue(!survey.canPlant(), "no DT sapling registered, yet reported plantable");
        helper.succeed();
    }

    /**
     * DT-disabled fallback (§4.3.2): felling a plain vanilla log is a clean no-op
     * — it is not a DT branch, so nothing is removed and no wood is credited. The
     * Lumberjack degrades to a planter, log sales just absent.
     */
    @GameTest(template = "arena")
    public void fellingAVanillaLogIsACleanNoOp(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos log = new BlockPos(4, 2, 4);
        helper.setBlock(log, Blocks.OAK_LOG);
        BlockPos abs = helper.absolutePos(log);

        DynamicTrees.Felled felled = DynamicTrees.fell(level, abs);
        helper.assertTrue(felled.isEmpty(), "a vanilla log must not fell as a DT tree");
        helper.assertTrue(level.getBlockState(abs).is(Blocks.OAK_LOG), "the vanilla log must be left standing");
        helper.succeed();
    }

    /**
     * Held-item narration + clean release (lane brief §2, §4.3.2): on the outbound
     * leg the Lumberjack carries an iron axe; {@link GroveTrip#release} always
     * restores an empty hand. (The axe→log swap at the fell midpoint needs a real
     * DT tree — live-verified on :25900.)
     */
    @GameTest(template = "arena")
    public void tripCarriesAxeOutAndReleasesEmpty(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Villager l = lumberjack(helper, 3, 1, 3);
        BlockPos tree = helper.absolutePos(new BlockPos(6, 1, 6));
        BlockPos home = helper.absolutePos(new BlockPos(2, 1, 2));

        GroveTrip trip = new GroveTrip();
        helper.assertTrue(trip.isIdle(), "a fresh trip is idle");
        trip.begin(tree, home);
        helper.assertTrue(!trip.isIdle(), "a begun trip is no longer idle");

        trip.tick(level, l); // outbound leg (far from the target) → axe in hand
        helper.assertTrue(l.getMainHandItem().is(Items.IRON_AXE), "the outbound leg carries the iron axe");

        trip.release(l);
        helper.assertTrue(l.getMainHandItem().isEmpty(), "release must restore an empty hand");
        helper.succeed();
    }

    /**
     * With DT absent, a planting round has no species to plant and no spots — it
     * completes immediately, plants nothing, and never throws (the round degrades
     * exactly like the barren survey). Real sapling placement is live-verified.
     */
    @GameTest(template = "arena")
    public void plantRoundWithoutDtIsAHarmlessNoOp(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Villager l = lumberjack(helper, 4, 1, 4);

        List<BlockPos> spots = LocateGrove.plantSpots(level,
                VillageRegistry.get(level).getOrCreateAround(l.blockPosition(),
                        com.newhaven.hearthfolk.economy.LedgerConfig.DEFAULT, 0L), 3);
        PlantSaplingRounds round = new PlantSaplingRounds();
        round.begin(spots, DynamicTrees.primarySpecies());
        round.tick(level, l);
        helper.assertValueEqual(round.planted(), 0, "no DT sapling registered, yet something was planted");
        round.release(l);
        helper.assertTrue(l.getMainHandItem().isEmpty(), "release must restore an empty hand");
        helper.succeed();
    }
}
