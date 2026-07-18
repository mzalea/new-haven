package com.newhaven.hearthfolk.gametest;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.HearthfolkMod;
import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.role.shepherd.FlockSurvey;
import com.newhaven.hearthfolk.role.shepherd.ShepherdBreeding;
import com.newhaven.hearthfolk.role.shepherd.ShepherdPlan;
import com.newhaven.hearthfolk.role.shepherd.ShepherdWork;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * §5.2 Shepherd acceptance gate: role install (incl. the absorbed Leatherworker),
 * real shearing banks wool, cap-gated breeding is real and refuses at the cap,
 * the no-animals case degrades to the generic job-site beat, deposit banks
 * husbandry goods, and the fence-pen predicate detects an enclosure but falls
 * back cleanly with no fence. Live-entity effects that the pure JUnit layer can't
 * reach; the cap invariant itself is property-tested in {@code ShepherdBreedingTest}.
 */
@GameTestHolder(HearthfolkMod.MOD_ID)
public class ShepherdGameTests {

    private static Villager shepherd(GameTestHelper helper, int x, int y, int z) {
        Villager villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(x, y, z));
        villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.SHEPHERD));
        return villager;
    }

    private static FlockSurvey.Flock flockOf(List<Animal> animals, Villager near) {
        AABB region = new AABB(near.blockPosition()).inflate(16);
        return new FlockSurvey.Flock(animals, near.blockPosition(), false, region);
    }

    @GameTest(template = "arena")
    public void shepherdInstallsAndAbsorbsLeatherworkerButOthersStayVanilla(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();

        Villager s = shepherd(helper, 4, 1, 4);
        RoleInstaller.install(level, s);
        var state = s.getData(HearthfolkAttachments.ROLE_STATE);
        helper.assertTrue(state.isInstalled(RoleInstaller.SHEPHERD, RoleInstaller.SHEPHERD_VERSION),
                "shepherd role flag/version not set");
        helper.assertTrue(VillageRegistry.get(level).findContaining(s.blockPosition()).isPresent(),
                "no village registered around the installed shepherd");

        // Leatherworker is absorbed — it installs the very same Shepherd role.
        Villager leather = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(6, 1, 4));
        leather.setVillagerData(leather.getVillagerData().setProfession(VillagerProfession.LEATHERWORKER));
        RoleInstaller.install(level, leather);
        helper.assertTrue(leather.getData(HearthfolkAttachments.ROLE_STATE)
                        .isInstalled(RoleInstaller.SHEPHERD, RoleInstaller.SHEPHERD_VERSION),
                "absorbed leatherworker did not install the shepherd role");

        Villager librarian = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(2, 1, 4));
        librarian.setVillagerData(librarian.getVillagerData().setProfession(VillagerProfession.LIBRARIAN));
        RoleInstaller.install(level, librarian);
        helper.assertTrue(librarian.getData(HearthfolkAttachments.ROLE_STATE).role().isEmpty(),
                "librarian was given a role");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void shearBanksWoolAndMarksTheSheepSheared(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Villager s = shepherd(helper, 4, 1, 4);
        Sheep sheep = helper.spawn(EntityType.SHEEP, new BlockPos(5, 1, 4));
        helper.assertTrue(sheep.readyForShearing(), "fresh sheep should be shearable");

        int wool = ShepherdWork.shearNearest(s, flockOf(List.of(sheep), s), level);

        helper.assertTrue(wool > 0, "shearing banked no wool");
        helper.assertTrue(sheep.isSheared(), "sheep was not marked sheared");
        helper.assertTrue(!sheep.readyForShearing(), "a sheared sheep should not still be ready");
        helper.assertValueEqual(ShepherdWork.carriedWool(s), wool, "wool not banked into inventory");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void breedingUnderCapSpawnsALambAndConsumesFeed(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager s = shepherd(helper, 4, 1, 4);
        RoleInstaller.install(level, s);
        Village village = VillageRegistry.get(level).findContaining(s.blockPosition()).orElseThrow();
        village.depositToStores("minecraft:wheat", 4); // feed surplus

        Sheep a = helper.spawn(EntityType.SHEEP, new BlockPos(4, 1, 5));
        Sheep b = helper.spawn(EntityType.SHEEP, new BlockPos(5, 1, 5));
        List<Animal> pair = List.of(a, b);

        boolean bred = ShepherdWork.tryBreed(s, village, flockOf(pair, s), level, Season.SPRING, /*cap*/ 8);

        helper.assertTrue(bred, "a fed pair under the cap did not breed");
        helper.assertValueEqual(village.stores().count("minecraft:wheat"),
                4 - ShepherdBreeding.FEED_PER_BREED, "feed not decremented by a breed");
        int sheepNow = level.getEntitiesOfClass(Sheep.class,
                new AABB(s.blockPosition()).inflate(16)).size();
        helper.assertTrue(sheepNow >= 3, "no lamb was spawned by the breed");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void breedingIsRefusedAtTheCap(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager s = shepherd(helper, 4, 1, 4);
        RoleInstaller.install(level, s);
        Village village = VillageRegistry.get(level).findContaining(s.blockPosition()).orElseThrow();
        village.depositToStores("minecraft:wheat", 4);

        Sheep a = helper.spawn(EntityType.SHEEP, new BlockPos(4, 1, 5));
        Sheep b = helper.spawn(EntityType.SHEEP, new BlockPos(5, 1, 5));
        List<Animal> pair = List.of(a, b);

        // Flock count 2 with cap 2 → at the cap → the invariant refuses the breed.
        boolean bred = ShepherdWork.tryBreed(s, village, flockOf(pair, s), level, Season.SPRING, /*cap*/ 2);

        helper.assertTrue(!bred, "bred at the population cap — the invariant was violated");
        helper.assertValueEqual(village.stores().count("minecraft:wheat"), 4, "feed spent on a refused breed");
        int sheepNow = level.getEntitiesOfClass(Sheep.class,
                new AABB(s.blockPosition()).inflate(16)).size();
        helper.assertValueEqual(sheepNow, 2, "a lamb was spawned despite the cap");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void mixedFlockBreedsASameSpeciesPairAndCountsAllTypesAgainstTheCap(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager s = shepherd(helper, 4, 1, 4);
        RoleInstaller.install(level, s);
        Village village = VillageRegistry.get(level).findContaining(s.blockPosition()).orElseThrow();
        village.depositToStores("minecraft:wheat", 4);

        // A mixed flock: two sheep + two cows (data-driven tag membership).
        Animal sheepA = helper.spawn(EntityType.SHEEP, new BlockPos(3, 1, 5));
        Animal cowA = helper.spawn(EntityType.COW, new BlockPos(4, 1, 5));
        Animal sheepB = helper.spawn(EntityType.SHEEP, new BlockPos(5, 1, 5));
        Animal cowB = helper.spawn(EntityType.COW, new BlockPos(3, 1, 3));
        List<Animal> mixed = List.of(sheepA, cowA, sheepB, cowB);

        // Cap 4 with 4 animals of mixed type → at the cap, counted across types.
        helper.assertTrue(!ShepherdWork.tryBreed(s, village, flockOf(mixed, s), level, Season.SPRING, 4),
                "mixed flock bred at the cap — types not counted together");

        // Cap 8 → a same-species pair breeds; the offspring matches one parent species.
        AABB region = new AABB(s.blockPosition()).inflate(16);
        int before = level.getEntitiesOfClass(Animal.class, region).size();
        boolean bred = ShepherdWork.tryBreed(s, village, flockOf(mixed, s), level, Season.SPRING, 8);
        helper.assertTrue(bred, "mixed flock under the cap did not breed a same-species pair");
        int after = level.getEntitiesOfClass(Animal.class, region).size();
        helper.assertValueEqual(after, before + 1, "breeding did not add exactly one animal");
        helper.assertValueEqual(village.stores().count("minecraft:wheat"),
                4 - ShepherdBreeding.FEED_PER_BREED, "feed not decremented by the mixed-flock breed");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void noAnimalsDegradesToTheJobSiteBeat(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // Pin the clock to a work band (MORNING) — ShepherdPlan reads the world
        // day-time, so an unpinned clock lands on NIGHT→REST once the growing
        // test suite drifts it past dusk. The assert below is about the flock, not the hour.
        level.setDayTime(3000);
        Villager s = shepherd(helper, 4, 1, 4);

        // Empty flock (no animals in the leash): every work band collapses to IDLE,
        // which the driver renders as the generic job-site beat (behaviors §1b).
        FlockSurvey.Flock empty = flockOf(List.of(), s);
        var snap = ShepherdWork.snapshot(s, level, Season.SPRING, empty);
        helper.assertTrue(!snap.hasFlock(), "empty flock reported as having a flock");
        helper.assertValueEqual(ShepherdPlan.next(snap).toString(),
                ShepherdPlan.Action.IDLE.toString(), "no-animals morning did not degrade to IDLE");
        helper.assertValueEqual(ShepherdWork.shearNearest(s, empty, level), 0, "sheared with no sheep");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void depositMovesBankedWoolIntoStores(GameTestHelper helper) {
        VillageRegistry.get(helper.getLevel()).reset();
        ServerLevel level = helper.getLevel();
        Villager s = shepherd(helper, 4, 1, 4);
        RoleInstaller.install(level, s);
        Village village = VillageRegistry.get(level).findContaining(s.blockPosition()).orElseThrow();

        s.getInventory().addItem(new ItemStack(Items.WHITE_WOOL, 5));
        s.getInventory().addItem(new ItemStack(Items.LEATHER, 2));

        int deposited = ShepherdWork.deposit(s, village);

        helper.assertValueEqual(deposited, 7, "deposit moved the wrong count");
        helper.assertValueEqual(village.stores().count("minecraft:white_wool"), 5, "wool not banked");
        helper.assertValueEqual(village.stores().count("minecraft:leather"), 2, "leather not banked");
        helper.assertValueEqual(village.economy().foodStock(), 7, "ledger did not move with the deposit");
        helper.assertValueEqual(ShepherdWork.carriedWool(s), 0, "goods left after a deposit");
        helper.succeed();
    }

    @GameTest(template = "arena")
    public void penPredicateDetectsAFenceEnclosureAndFallsBackWithoutOne(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // Work on an empty air layer well above the arena floor so the flood-fill
        // sees only what this test places — the detector scans origin.getY().
        int y = 3;
        BlockPos origin = helper.absolutePos(new BlockPos(4, y, 4));
        helper.assertTrue(level.getBlockState(origin).isAir(), "scan layer is not clear air");

        // No fence → no pen (open ground); the driver then uses the leash radius.
        helper.assertTrue(FlockSurvey.detectPen(level, origin, FlockSurvey.PEN_MAX_RADIUS).isEmpty(),
                "reported a pen where no fence exists");

        // Build a 5x5 fence ring around the centre → an enclosed pen.
        for (int d = -2; d <= 2; d++) {
            helper.setBlock(new BlockPos(4 + d, y, 2), Blocks.OAK_FENCE);
            helper.setBlock(new BlockPos(4 + d, y, 6), Blocks.OAK_FENCE);
            helper.setBlock(new BlockPos(2, y, 4 + d), Blocks.OAK_FENCE);
            helper.setBlock(new BlockPos(6, y, 4 + d), Blocks.OAK_FENCE);
        }
        Optional<AABB> pen = FlockSurvey.detectPen(level, origin, FlockSurvey.PEN_MAX_RADIUS);
        helper.assertTrue(pen.isPresent(), "a fence-enclosed region was not detected as a pen");
        helper.succeed();
    }
}
