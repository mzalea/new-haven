package com.newhaven.sleepatdusk;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * Integration gate for Sleep at Dusk. Proves the wiring the pure {@code SleepWindowTest} /
 * {@code SleepSettingsTest} cannot reach: live {@link SleepConfig} values flow through
 * {@link SleepConfig#snapshot()} and the real dusk sweep onto real entities' goal selectors, and
 * hostiles are never touched.
 *
 * <p>These GameTests run in parallel against one process-global config and one shared level time,
 * so they are written to not fight each other: every test writes the same canonical config, and no
 * test asserts that a <em>cow</em> is awake (the only kind the dusk sweep enables). The wake path
 * is proven on a <em>pig</em> — a kind the sweep never touches under this config — via the per-mob
 * API, so a sibling test's sweep can never re-settle it mid-assertion.
 */
@GameTestHolder(SleepAtDuskMod.MOD_ID)
public class SleepAtDuskGameTests {

    /** Canonical, consistent config for every test: cow enabled, everything else off. */
    private static void canonicalConfig() {
        SleepConfig.ENABLED.set(true);
        SleepConfig.DUSK_TICK.set(13000);
        SleepConfig.DAWN_TICK.set(23000);
        SleepConfig.COW.set(true);
        SleepConfig.PIG.set(false);
        SleepConfig.SHEEP.set(false);
        SleepConfig.CHICKEN.set(false);
        SleepConfig.DEER.set(false);
        SleepConfig.DUCK.set(false);
    }

    /**
     * At dusk the real sweep settles a cow (enabled) and never a zombie (hostile), driven off the
     * live config and the level's day time.
     */
    @GameTest(template = "arena")
    public void duskSweepSettlesCowAndSkipsZombie(GameTestHelper helper) {
        canonicalConfig();
        ServerLevel level = helper.getLevel();
        level.setDayTime(14000); // just past dusk_tick

        Cow cow = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(5, 2, 3));

        SleepSettings settings = SleepConfig.snapshot();
        helper.assertTrue(settings.isSettleTime(level.getDayTime()), "14000 must read as dusk under config");
        helper.assertTrue(settings.anyEnabled(), "cow enabled so the sweep runs");

        // Run the real dusk sweep with a fresh per-level state (independent of global bookkeeping).
        SleepEvents.sweepSettle(level, settings, new SleepEvents.LevelSleepState());

        helper.assertTrue(SleepMobs.isSettled(cow), "cow should hold the settle goal after dusk");
        helper.assertFalse(SleepMobs.isSettled(zombie), "zombie must be untouched by the sweep");
        helper.assertFalse(SleepMobs.isCovered(zombie, settings), "a hostile is never a covered kind");
        helper.succeed();
    }

    /**
     * The settle goal engages (slows the mob) and the wake path fully restores vanilla AI. Uses a
     * pig — a kind the dusk sweep leaves alone under this config — so no parallel sweep re-settles it
     * between wake and assertion.
     */
    @GameTest(template = "arena")
    public void settleThenWakeRestoresAi(GameTestHelper helper) {
        canonicalConfig();
        Pig pig = helper.spawn(EntityType.PIG, new BlockPos(3, 2, 3));

        helper.assertTrue(SleepMobs.settle(pig), "pig should newly settle");
        helper.assertTrue(SleepMobs.isSettled(pig), "settle goal present immediately after add");

        // The slowdown modifier lands once the goal actually starts running (next AI ticks).
        helper.runAfterDelay(3, () -> {
            AttributeInstance speed = pig.getAttribute(Attributes.MOVEMENT_SPEED);
            helper.assertTrue(speed != null && speed.hasModifier(SettleGoal.slowdownId()),
                    "settle goal should slow the mob once running");
            helper.assertTrue(SleepMobs.wake(pig), "wake should remove the settle goal");
            helper.assertFalse(SleepMobs.isSettled(pig), "settle goal gone after wake");
            helper.assertFalse(speed.hasModifier(SettleGoal.slowdownId()),
                    "wake must restore full movement speed");
            helper.succeed();
        });
    }

    /** Hostiles and config-disabled kinds are never covered, so the sweep can never settle them. */
    @GameTest(template = "arena")
    public void hostileAndDisabledKindsAreNeverCovered(GameTestHelper helper) {
        canonicalConfig();
        SleepSettings settings = SleepConfig.snapshot();

        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(3, 2, 3));
        Skeleton skeleton = helper.spawn(EntityType.SKELETON, new BlockPos(4, 2, 3));
        Sheep sheep = helper.spawn(EntityType.SHEEP, new BlockPos(5, 2, 3)); // a passive kind, but disabled

        helper.assertFalse(SleepMobs.isCovered(zombie, settings), "zombie hostile → never covered");
        helper.assertFalse(SleepMobs.isCovered(skeleton, settings), "skeleton hostile → never covered");
        helper.assertTrue(SleepMobs.kindOf(sheep).isPresent(), "sheep is a known passive kind");
        helper.assertFalse(SleepMobs.isCovered(sheep, settings), "sheep disabled in config → not covered");
        helper.succeed();
    }

    /**
     * The Naturalist soft-dep loads clean when Naturalist is absent (the test env has no Naturalist):
     * the class check resolves to nothing and never throws, so deer/duck simply never match.
     */
    @GameTest(template = "arena")
    public void naturalistSoftDepIsCleanWhenAbsent(GameTestHelper helper) {
        Cow cow = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));
        helper.assertFalse(NaturalistSoftDep.present(), "no Naturalist on the test classpath");
        helper.assertFalse(NaturalistSoftDep.isDeer(cow), "soft-dep deer check is a safe no-op when absent");
        helper.assertFalse(NaturalistSoftDep.isDuck(cow), "soft-dep duck check is a safe no-op when absent");
        helper.succeed();
    }
}
