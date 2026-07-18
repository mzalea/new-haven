package com.newhaven.hearthfolk.gametest;

import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.ambient.AmbientBeatRow;
import com.newhaven.hearthfolk.role.ambient.AmbientBeats;
import com.newhaven.hearthfolk.role.ambient.JobSiteBeat;
import com.newhaven.hearthfolk.role.ambient.NitwitLeisure;
import com.newhaven.hearthfolk.village.DayClock;
import java.util.Optional;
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
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * The ambient tier end to end (spec §5.7): the generic job-site beat drives a
 * professioned villager without a working role, the classifier routes each
 * profession to the right behavior, and — the environment contract (§1b) — every
 * degraded village (no POI, no water, no meeting point) runs without erroring or
 * leaving a villager dead-eyed. Deterministic: the beat is driven directly with
 * an explicit tick window and a hand-built row, so no pathfinding or scheduling
 * can flake.
 */
@GameTestHolder(HearthfolkMod.MOD_ID)
public class AmbientBeatGameTests {

    private static final AmbientBeatRow BRICK_ROW = new AmbientBeatRow(
            "minecraft:mason", "minecraft:crit", "minecraft:block.grindstone.use",
            150, Optional.of("minecraft:brick"), Optional.empty());

    private static Villager villager(GameTestHelper helper, VillagerProfession profession, int x, int y, int z) {
        Villager v = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(x, y, z));
        v.setVillagerData(v.getVillagerData().setProfession(profession));
        return v;
    }

    private static void giveJobSite(Villager v, ServerLevel level, BlockPos pos) {
        v.getBrain().setMemory(MemoryModuleType.JOB_SITE, GlobalPos.of(level.dimension(), pos));
    }

    /** A window guaranteed to cross at least one swing boundary (period ≤ 100). */
    private static void tickOnce(Villager v, ServerLevel level, DayClock.Band band, Season season) {
        JobSiteBeat.tick(v, level, BRICK_ROW, 1000, 1200, band, season);
    }

    @GameTest(template = "arena")
    public void professionedNoRoleSwingsAndHoldsItemAtItsPoi(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Villager mason = villager(helper, VillagerProfession.MASON, 4, 1, 4);
        // The POI is the villager's own (absolute) position, so it reads as "at
        // its job site" — the beat's craft particles only fire once it has arrived.
        giveJobSite(mason, level, mason.blockPosition());

        tickOnce(mason, level, DayClock.Band.MORNING, Season.SPRING);

        helper.assertTrue(mason.swinging, "ambient villager did not swing at its job site");
        helper.assertTrue(mason.getItemBySlot(EquipmentSlot.MAINHAND).is(Items.BRICK),
                "held item was not equipped during the work band");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void beatReleasesTheHandAtDusk(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Villager mason = villager(helper, VillagerProfession.MASON, 4, 1, 4);
        giveJobSite(mason, level, mason.blockPosition());
        // Equip during work, then roll to dusk: vanilla MEET takes over, hand clears.
        tickOnce(mason, level, DayClock.Band.MORNING, Season.SPRING);
        helper.assertTrue(mason.getItemBySlot(EquipmentSlot.MAINHAND).is(Items.BRICK), "not equipped");

        JobSiteBeat.tick(mason, level, BRICK_ROW, 1200, 1400, DayClock.Band.DUSK, Season.SPRING);
        helper.assertTrue(mason.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty(),
                "hand not released at dusk");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void winterAfternoonIsFiresideNotWork(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Villager mason = villager(helper, VillagerProfession.MASON, 4, 1, 4);
        giveJobSite(mason, level, mason.blockPosition());

        JobSiteBeat.tick(mason, level, BRICK_ROW, 1000, 1200, DayClock.Band.AFTERNOON, Season.WINTER);
        helper.assertFalse(mason.swinging, "villager worked through the winter fireside band");
        helper.assertTrue(mason.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty(),
                "hand not released for the winter fireside idle");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void noClaimedPoiSkipsCleanlyWithoutError(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Villager mason = villager(helper, VillagerProfession.MASON, 4, 1, 4);
        // No JOB_SITE memory set — the environment contract's clean skip (§1b).
        tickOnce(mason, level, DayClock.Band.MORNING, Season.SPRING);
        helper.assertFalse(mason.swinging, "beat ran without a claimed POI");
        helper.assertTrue(mason.isAlive(), "villager without a POI did not survive the beat");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void classifierRoutesEachProfession(GameTestHelper helper) {
        helper.assertTrue(
                AmbientBeats.classify(villager(helper, VillagerProfession.NONE, 3, 1, 3))
                        == AmbientBeats.Kind.UNTOUCHED,
                "unemployed was not left untouched");
        helper.assertTrue(
                AmbientBeats.classify(villager(helper, VillagerProfession.NITWIT, 4, 1, 3))
                        == AmbientBeats.Kind.NITWIT_LEISURE,
                "nitwit did not route to leisure");
        helper.assertTrue(
                AmbientBeats.classify(villager(helper, VillagerProfession.MASON, 5, 1, 3))
                        == AmbientBeats.Kind.JOB_SITE_BEAT,
                "mason did not route to the job-site beat");
        helper.assertTrue(
                AmbientBeats.classify(villager(helper, VillagerProfession.FARMER, 6, 1, 3))
                        == AmbientBeats.Kind.WORKING_ROLE,
                "farmer was not left to the economy");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void nitwitLeisureSurvivesABareVillage(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // Flat arena: no water, no meeting point, nobody working. The chain must
        // fall through to a plain wander without erroring (§1b degraded case).
        Villager nitwit = villager(helper, VillagerProfession.NITWIT, 4, 1, 4);
        NitwitLeisure.tick(nitwit, level, DayClock.Band.MIDDAY, Season.SPRING);
        helper.assertTrue(nitwit.isAlive(), "nitwit did not survive at-leisure in a bare village");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void bareVillageRunsEveryBeatWithoutError(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // One of each ambient case, no world features at all — nothing may throw.
        Villager mason = villager(helper, VillagerProfession.MASON, 3, 1, 3);
        giveJobSite(mason, level, mason.blockPosition());
        Villager nitwit = villager(helper, VillagerProfession.NITWIT, 5, 1, 5);
        Villager unemployed = villager(helper, VillagerProfession.NONE, 7, 1, 3);

        for (DayClock.Band band : DayClock.Band.values()) {
            tickOnce(mason, level, band, Season.WINTER);
            NitwitLeisure.tick(nitwit, level, band, Season.WINTER);
        }
        helper.assertTrue(mason.isAlive() && nitwit.isAlive() && unemployed.isAlive(),
                "a villager died running the ambient beats in a bare village");
        helper.assertTrue(unemployed.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty(),
                "unemployed villager was touched by the ambient tier");
        helper.succeed();
    }
}
