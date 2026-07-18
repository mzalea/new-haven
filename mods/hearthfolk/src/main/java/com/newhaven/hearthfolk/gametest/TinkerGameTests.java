package com.newhaven.hearthfolk.gametest;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.economy.LedgerConfig;
import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.StockTable;
import com.newhaven.hearthfolk.role.StockTables;
import com.newhaven.hearthfolk.role.tinker.TinkerForge;
import com.newhaven.hearthfolk.role.tinker.TinkerTheater;
import com.newhaven.hearthfolk.shop.OfferSpec;
import com.newhaven.hearthfolk.shop.VillageShop;
import com.newhaven.hearthfolk.village.DayClock;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * §5.4 Tinker acceptance gate: the absorbed smiths (toolsmith / weaponsmith /
 * armorer) all install the one role, the anvil-beat overlay forges tools and
 * dresses the hand at each of the three smith POIs, forged tools become real
 * sell offers, the coal/raw_iron buy faucet stops at the treasury cap, and the
 * forge honors its daily cap. Deterministic — villagers are spawned with no free
 * will and the overlay is ticked directly, no pathfinding timing (§9.2).
 */
@GameTestHolder(HearthfolkMod.MOD_ID)
public class TinkerGameTests {

    private static Villager smith(GameTestHelper helper, VillagerProfession profession, int x, int y, int z) {
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(x, y, z));
        villager.setVillagerData(villager.getVillagerData().setProfession(profession));
        return villager;
    }

    /** Place a smith workstation adjacent to the villager and claim it as the job site. */
    private static void claimSmithPoi(GameTestHelper helper, Villager smith, BlockState station, int x, int y, int z) {
        helper.setBlock(new BlockPos(x, y, z), station);
        BlockPos abs = helper.absolutePos(new BlockPos(x, y, z));
        smith.getBrain().setMemory(MemoryModuleType.JOB_SITE,
                GlobalPos.of(helper.getLevel().dimension(), abs));
    }

    /** All three absorbed smiths install the single Tinker role (roster ruling §5.4). */
    @GameTest(template = "arena")
    public void allThreeSmithsInstallTheTinkerRole(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();

        VillagerProfession[] smiths = {
            VillagerProfession.TOOLSMITH, VillagerProfession.WEAPONSMITH, VillagerProfession.ARMORER};
        int x = 3;
        for (VillagerProfession profession : smiths) {
            Villager s = smith(helper, profession, x, 1, 3);
            RoleInstaller.install(level, s);
            helper.assertTrue(s.getData(HearthfolkAttachments.ROLE_STATE)
                            .isInstalled(RoleInstaller.TINKER, RoleInstaller.TINKER_VERSION),
                    profession + " did not install the Tinker role");
            x += 2;
        }
        helper.assertTrue(VillageRegistry.get(level).count() > 0,
                "no village registered around the installed smiths");
        helper.succeed();
    }

    /**
     * The anvil-beat overlay runs at each of the three smith workstations
     * (smithing table / grindstone / blast furnace): standing at the claimed POI
     * in a work band, it forges a tool into the stores and dresses the hand with
     * a display tool. Proves the beat is anchored by the JOB_SITE POI regardless
     * of which absorbed smith's workstation it is.
     */
    @GameTest(template = "arena")
    public void beatForgesAndDisplaysAtEachSmithPoi(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();

        BlockState[] stations = {
            Blocks.SMITHING_TABLE.defaultBlockState(),
            Blocks.GRINDSTONE.defaultBlockState(),
            Blocks.BLAST_FURNACE.defaultBlockState()};
        VillagerProfession[] smiths = {
            VillagerProfession.TOOLSMITH, VillagerProfession.WEAPONSMITH, VillagerProfession.ARMORER};

        int z = 3;
        for (int i = 0; i < stations.length; i++) {
            Villager s = smith(helper, smiths[i], 3, 1, z);
            RoleInstaller.install(level, s);
            Village village = VillageRegistry.get(level)
                    .findContaining(s.blockPosition()).orElseThrow();
            claimSmithPoi(helper, s, stations[i], 3, 1, z + 1); // adjacent → within AT_POI range
            int before = village.stores().total();

            TinkerTheater theater = new TinkerTheater();
            theater.rollDay(0);
            boolean forged = theater.overlay(level, s, village, DayClock.Band.MORNING, Season.SPRING, 10);

            helper.assertTrue(forged, smiths[i] + " forged nothing at its claimed POI");
            helper.assertTrue(village.stores().total() > before,
                    smiths[i] + " deposit did not reach the stores");
            helper.assertTrue(!s.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty(),
                    smiths[i] + " never dressed a display tool");
            z += 3;
        }
        helper.succeed();
    }

    /** Forged tools become real iron-tier sell offers on the shopfront (§5.4.1). */
    @GameTest(template = "arena")
    public void forgedToolsBecomeSellOffers(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager s = smith(helper, VillagerProfession.TOOLSMITH, 3, 1, 3);
        RoleInstaller.install(level, s);
        Village village = VillageRegistry.get(level)
                .findContaining(s.blockPosition()).orElseThrow();
        claimSmithPoi(helper, s, Blocks.SMITHING_TABLE.defaultBlockState(), 3, 1, 4);

        // Empty stores → no sell offers (Law 4: bare stall).
        boolean sellsBefore = VillageShop.refreshOffers(level, s).stream().anyMatch(o -> !o.buy());
        helper.assertTrue(!sellsBefore, "empty forge produced sell offers");

        // Forge a full day's tools directly, then the shop rebuilds with tool offers.
        StockTable sells = StockTables.sells("tinker");
        int forged = 0;
        while (TinkerForge.forgeOne(village, sells, forged).isPresent()) {
            forged++;
        }
        helper.assertValueEqual(forged, TinkerForge.DAILY_FORGE_CAP, "forge did not fill to the daily cap");

        MerchantOffer toolSell = null;
        VillageShop.refreshOffers(level, s);
        for (MerchantOffer o : s.getOffers()) {
            if (o.getCostA().is(Items.EMERALD) && sells.entryFor(itemId(o)).isPresent()) {
                toolSell = o;
                break;
            }
        }
        helper.assertTrue(toolSell != null, "no iron-tool sell offer after forging a day of tools");
        helper.assertTrue(toolSell.getCostA().is(Items.EMERALD), "tools must be sold for emeralds (Law 5)");
        helper.succeed();
    }

    /** The forge stops exactly at its daily cap — a smith can never mint tools without limit. */
    @GameTest(template = "arena")
    public void forgeStopsAtTheDailyCap(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager s = smith(helper, VillagerProfession.TOOLSMITH, 3, 1, 3);
        RoleInstaller.install(level, s);
        Village village = VillageRegistry.get(level)
                .findContaining(s.blockPosition()).orElseThrow();

        StockTable sells = StockTables.sells("tinker");
        for (int i = 0; i < TinkerForge.DAILY_FORGE_CAP; i++) {
            helper.assertTrue(TinkerForge.forgeOne(village, sells, i).isPresent(),
                    "forge " + i + " within the cap produced nothing");
        }
        helper.assertTrue(TinkerForge.forgeOne(village, sells, TinkerForge.DAILY_FORGE_CAP).isEmpty(),
                "forge continued past the daily cap");
        helper.succeed();
    }

    /** §3.5/§5.4: the coal/raw_iron buy faucet's total payout never exceeds the day's budget. */
    @GameTest(template = "arena")
    public void buyVolumeStopsAtTheTreasuryCap(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager s = smith(helper, VillagerProfession.TOOLSMITH, 3, 1, 3);
        RoleInstaller.install(level, s);
        Village village = VillageRegistry.get(level)
                .findContaining(s.blockPosition()).orElseThrow();

        int budget = village.buyBudgetToday(LedgerConfig.DEFAULT);
        helper.assertTrue(budget > 0, "seed treasury gave no buy budget");

        StockTable buys = StockTables.buys("tinker");
        List<OfferSpec> specs = VillageShop.refreshOffers(level, s);
        int maxPayout = 0;
        for (OfferSpec spec : specs) {
            if (spec.buy()) {
                helper.assertTrue(buys.entryFor(spec.itemId()).isPresent(),
                        "buy offer for an item not on the tinker buy list: " + spec.itemId());
                maxPayout += spec.emeraldCost() * spec.uses();
            }
        }
        helper.assertTrue(maxPayout > 0, "no coal/iron buy offers built from a positive budget");
        helper.assertTrue(maxPayout <= budget,
                "buy offers can pay out " + maxPayout + " > budget " + budget);
        helper.succeed();
    }

    /** Off the work band, the overlay releases the hand — no tool orphaned at rest (§5.4.2). */
    @GameTest(template = "arena")
    public void offBandReleasesHeldTool(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager s = smith(helper, VillagerProfession.TOOLSMITH, 3, 1, 3);
        RoleInstaller.install(level, s);
        Village village = VillageRegistry.get(level)
                .findContaining(s.blockPosition()).orElseThrow();
        claimSmithPoi(helper, s, Blocks.SMITHING_TABLE.defaultBlockState(), 3, 1, 4);

        TinkerTheater theater = new TinkerTheater();
        theater.rollDay(0);
        theater.overlay(level, s, village, DayClock.Band.MORNING, Season.SPRING, 10);
        helper.assertTrue(!s.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty(),
                "smith did not pick up a display tool while working");

        theater.overlay(level, s, village, DayClock.Band.NIGHT, Season.SPRING, 10);
        helper.assertTrue(s.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty(),
                "smith kept a tool in hand off the work band");
        helper.succeed();
    }

    private static String itemId(MerchantOffer offer) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(offer.getResult().getItem()).toString();
    }
}
