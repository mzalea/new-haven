package com.newhaven.hearthfolk.gametest;

import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.economy.EnvironmentSurvey;
import com.newhaven.hearthfolk.economy.LedgerConfig;
import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.farmer.FarmlandSurvey;
import com.newhaven.hearthfolk.role.farmer.FarmerStock;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * GameTests for the §3.5 environment survey: world scan accuracy and the
 * live on-wake reconcile path. These require a real level so they live in
 * the GameTest layer rather than JUnit (per the layer split in TESTING.md).
 */
@GameTestHolder(HearthfolkMod.MOD_ID)
public class EnvSurveyGameTests {

    private static Villager farmer(GameTestHelper helper, int x, int y, int z) {
        Villager v = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(x, y, z));
        v.setVillagerData(v.getVillagerData().setProfession(VillagerProfession.FARMER));
        return v;
    }

    /** Place a fully-hydrated farmland block at the given arena position. */
    private static void setHydratedFarmland(GameTestHelper helper, int x, int y, int z) {
        helper.setBlock(new BlockPos(x, y, z),
                Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7));
    }

    @GameTest(template = "arena")
    public void surveyCountsHydratedFarmlandWithinRadius(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();

        Villager farmer = farmer(helper, 4, 1, 4);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();

        // Baseline: any hydrated farmland already present (other arenas in batch
        // may be within the village radius). Delta approach isolates our adds.
        int baseline = FarmlandSurvey.run(level, village).producerCapacity();

        // Place 5 hydrated farmland blocks inside the village radius.
        setHydratedFarmland(helper, 3, 1, 3);
        setHydratedFarmland(helper, 4, 1, 3);
        setHydratedFarmland(helper, 5, 1, 3);
        setHydratedFarmland(helper, 3, 1, 4);
        setHydratedFarmland(helper, 4, 1, 4);

        EnvironmentSurvey survey = FarmlandSurvey.run(level, village);
        helper.assertValueEqual(survey.producerCapacity() - baseline, 5,
                "survey must count the 5 newly-added hydrated farmland blocks");
        helper.assertValueEqual(survey.workers(), 1, "one installed farmer should be counted");
        helper.assertValueEqual(survey.population(), 1, "total population should be 1");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void dryFarmlandIsNotCountedByTheSurvey(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();

        Villager farmer = farmer(helper, 4, 1, 4);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();

        // Baseline before adding dry farmland.
        int baseline = FarmlandSurvey.run(level, village).producerCapacity();

        // Dry farmland (moisture 0 and 3) must not be counted.
        helper.setBlock(new BlockPos(3, 1, 3),
                Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 0));
        helper.setBlock(new BlockPos(4, 1, 3),
                Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 3));

        EnvironmentSurvey survey = FarmlandSurvey.run(level, village);
        helper.assertValueEqual(survey.producerCapacity(), baseline,
                "dry farmland (moisture < 7) must not add to capacity");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void wakeReconcileUsesRealSurveyAndAdvancesLedger(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();

        // Farmer installed → village created.
        Villager farmer = farmer(helper, 4, 1, 4);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();

        // Place 32 hydrated farmland blocks to give a meaningful capacity.
        for (int i = 0; i < 8; i++) {
            for (int j = 0; j < 4; j++) {
                setHydratedFarmland(helper, 2 + i, 1, 5 + j);
            }
        }

        // Run the real survey and reconcile 5 days forward, as the TheaterDriver
        // would do on wake. Expect: ledger advances, stores settle > 0.
        long startDay = village.economy().lastSimulatedDay();
        EnvironmentSurvey survey = FarmlandSurvey.run(level, village);
        village.updateSurvey(survey, startDay);

        helper.assertTrue(survey.producerCapacity() == 32,
                "32 hydrated blocks expected from survey");

        long targetDay = startDay + 5;
        village.reconcileTo(targetDay, survey, Season.SPRING, LedgerConfig.DEFAULT, FarmerStock.TABLE);

        helper.assertValueEqual((int) (village.economy().lastSimulatedDay() - startDay), 5,
                "live reconcile must advance the ledger by the elapsed days");
        helper.assertValueEqual(village.stores().total(), village.economy().foodStock(),
                "stores must settle to the ledger aggregate after wake reconcile");
        helper.assertTrue(village.economy().foodStock() > 0,
                "32 farmland blocks with a Farmer should produce surplus over 5 days");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void surveyIsCachedAndStaleAfterInterval(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();

        Villager farmer = farmer(helper, 4, 1, 4);
        RoleInstaller.install(level, farmer);
        Village village = VillageRegistry.get(level)
                .findContaining(farmer.blockPosition()).orElseThrow();

        long day0 = 100L;
        // Fresh village — survey is stale before the first scan.
        helper.assertTrue(village.isSurveyStale(day0), "new village must have a stale survey");

        EnvironmentSurvey survey = FarmlandSurvey.run(level, village);
        village.updateSurvey(survey, day0);

        helper.assertTrue(!village.isSurveyStale(day0), "just-updated survey must not be stale same day");
        helper.assertTrue(!village.isSurveyStale(day0 + Village.SURVEY_INTERVAL_DAYS - 1),
                "survey must stay fresh within the interval");
        helper.assertTrue(village.isSurveyStale(day0 + Village.SURVEY_INTERVAL_DAYS),
                "survey must become stale after the interval expires");
        helper.succeed();
    }
}
