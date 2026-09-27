package com.newhaven.tempo.gametest;

import com.newhaven.tempo.StalkThrottle;
import com.newhaven.tempo.TempoAttachments;
import com.newhaven.tempo.TempoConfig;
import com.newhaven.tempo.TempoEvents;
import com.newhaven.tempo.TempoMod;
import com.newhaven.tempo.TempoTuning;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * Integration gate for the Tempo timers. These prove the wiring the pure {@code TempoRatesTest}
 * cannot reach: config values flow through {@link TempoTuning} resolution (registry ids + real
 * block/entity tags) into the live NeoForge event handlers, and gestation state lives on a real
 * entity and delivers a baby on time.
 *
 * <p>These GameTests run in parallel against one process-global config, so no test ever resets
 * the whole config (that would clobber a sibling mid-flight). Instead each test touches only its
 * own disjoint knob, and the two directions of a knob (slow vs fast) are proven inside one test
 * via a category default plus a per-species override rather than in two racing tests.
 */
@GameTestHolder(TempoMod.MOD_ID)
public class TempoGameTests {

    private static final int VANILLA_BREED_COOLDOWN = 6000;

    // --- helpers ---------------------------------------------------------------------------

    /** Run the real crop handler over a freshly-built {@code Pre} event and report its verdict. */
    private static CropGrowEvent.Pre.Result cropVerdict(GameTestHelper helper, BlockState state) {
        CropGrowEvent.Pre event = new CropGrowEvent.Pre(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), state);
        TempoEvents.onCropGrow(event);
        return event.getResult();
    }

    private static int babyCount(GameTestHelper helper, Class<? extends Animal> type) {
        ServerLevel level = helper.getLevel();
        return level.getEntitiesOfClass(type, new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(6),
                e -> e.isAlive() && e.isBaby()).size();
    }

    // --- crop growth -----------------------------------------------------------------------

    /** A frozen crop (multiplier 0) is told DO_NOT_GROW; wheat resolves through the live config. */
    @GameTest(template = "arena")
    public void frozenCropIsSuppressed(GameTestHelper helper) {
        TempoConfig.CROP_DEFAULT.set(0.0);
        TempoConfig.CROP_OVERRIDES.set(List.of());
        TempoTuning.reload();
        helper.assertValueEqual(cropVerdict(helper, Blocks.WHEAT.defaultBlockState()),
                CropGrowEvent.Pre.Result.DO_NOT_GROW, "frozen crop verdict");
        helper.succeed();
    }

    /** At vanilla (1.0) the handler leaves a season-paused crop paused: it never re-grows it. */
    @GameTest(template = "arena")
    public void vanillaMultiplierPreservesASeasonPause(GameTestHelper helper) {
        TempoConfig.CROP_DEFAULT.set(1.0);
        TempoConfig.CROP_OVERRIDES.set(List.of());
        TempoTuning.reload();
        // Simulate Serene Seasons having already voted DO_NOT_GROW this tick.
        CropGrowEvent.Pre event = new CropGrowEvent.Pre(helper.getLevel(),
                helper.absolutePos(new BlockPos(1, 1, 1)), Blocks.WHEAT.defaultBlockState());
        event.setResult(CropGrowEvent.Pre.Result.DO_NOT_GROW);
        TempoEvents.onCropGrow(event);
        helper.assertValueEqual(event.getResult(), CropGrowEvent.Pre.Result.DO_NOT_GROW,
                "tempo must not override a season pause at multiplier 1.0");
        helper.succeed();
    }

    /** A tag override beats the category default: #minecraft:crops members thaw, others freeze. */
    @GameTest(template = "arena")
    public void cropTagOverrideBeatsDefault(GameTestHelper helper) {
        TempoConfig.CROP_DEFAULT.set(0.0);                        // default freezes everything
        TempoConfig.CROP_OVERRIDES.set(List.of("#minecraft:crops=2.0")); // crops tag thaws
        TempoTuning.reload();
        // Wheat is in #minecraft:crops → the tag override (2.0) wins over the frozen default,
        // so it is never suppressed. (>1 gives FORCE-or-DEFAULT, both non-suppressing.)
        helper.assertFalse(cropVerdict(helper, Blocks.WHEAT.defaultBlockState()) == CropGrowEvent.Pre.Result.DO_NOT_GROW,
                "crops-tag member should follow the override, not the frozen default");
        // Stone is not in #minecraft:crops (and is not a stalk block) → falls to the frozen default.
        helper.assertValueEqual(cropVerdict(helper, Blocks.STONE.defaultBlockState()),
                CropGrowEvent.Pre.Result.DO_NOT_GROW, "non-member should follow the frozen default");
        helper.succeed();
    }

    /**
     * Bamboo and kelp fire {@code CropGrowEvent.Pre} too, but the crop gate must leave them at
     * DEFAULT no matter the crop config — the {@code stalk} mixins already own their throttle.
     * Regression test for GH #300 (stalks were previously gated twice: 0.8 stalk x 0.25 crop
     * default = 0.2 effective, instead of 0.8).
     */
    @GameTest(template = "arena")
    public void cropGateSkipsStalkBlocks(GameTestHelper helper) {
        TempoConfig.CROP_DEFAULT.set(0.0); // would suppress everything if it applied to stalks
        TempoConfig.CROP_OVERRIDES.set(List.of());
        TempoTuning.reload();
        helper.assertValueEqual(cropVerdict(helper, Blocks.BAMBOO.defaultBlockState()),
                CropGrowEvent.Pre.Result.DEFAULT, "bamboo must not be gated by the crop default");
        helper.assertValueEqual(cropVerdict(helper, Blocks.KELP.defaultBlockState()),
                CropGrowEvent.Pre.Result.DEFAULT, "kelp (a GrowingPlantHeadBlock) must not be gated by the crop default");
        helper.succeed();
    }

    /**
     * Statistically prove the stalk mixin's keep-probability equals the configured {@code stalk}
     * multiplier alone, unaffected by the crop default. Regression test for GH #300: before the
     * fix, effective keep-probability was {@code stalkMultiplier * cropDefault} (0.8 * 0.25 =
     * 0.2); after the fix it is {@code stalkMultiplier} alone (0.8).
     */
    @GameTest(template = "arena")
    public void stalkKeepProbabilityMatchesStalkMultiplierAlone(GameTestHelper helper) {
        TempoConfig.STALK_DEFAULT.set(0.8);
        TempoConfig.STALK_OVERRIDES.set(List.of());
        TempoConfig.CROP_DEFAULT.set(0.25); // must not compound with the stalk rate
        TempoConfig.CROP_OVERRIDES.set(List.of());
        TempoTuning.reload();

        RandomSource random = RandomSource.create(12345L);
        int trials = 20_000;
        int bambooKept = 0;
        int kelpKept = 0;
        BlockState bamboo = Blocks.BAMBOO.defaultBlockState();
        BlockState kelp = Blocks.KELP.defaultBlockState();
        for (int i = 0; i < trials; i++) {
            if (!StalkThrottle.suppress(bamboo, random)) {
                bambooKept++;
            }
            if (!StalkThrottle.suppress(kelp, random)) {
                kelpKept++;
            }
        }
        double bambooRate = bambooKept / (double) trials;
        double kelpRate = kelpKept / (double) trials;
        helper.assertTrue(Math.abs(bambooRate - 0.8) < 0.02,
                "bamboo keep-rate should be ~0.8 (the stalk multiplier alone), was " + bambooRate);
        helper.assertTrue(Math.abs(kelpRate - 0.8) < 0.02,
                "kelp keep-rate should be ~0.8 (the stalk multiplier alone), was " + kelpRate);
        helper.succeed();
    }

    // --- baby growth -----------------------------------------------------------------------

    /**
     * Baby growth, both directions in one test: a frozen default keeps a cow calf a baby, while a
     * fast per-species override grows a pig piglet up. Proves the aging handler moves real age and
     * that id overrides resolve live.
     */
    @GameTest(template = "arena")
    public void babyGrowthScalesPerSpecies(GameTestHelper helper) {
        TempoConfig.BABY_DEFAULT.set(0.0);
        TempoConfig.BABY_OVERRIDES.set(List.of("minecraft:pig=1000"));
        TempoTuning.reload();
        Cow calf = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));
        calf.setAge(-100);
        Pig piglet = helper.spawn(EntityType.PIG, new BlockPos(5, 2, 3));
        piglet.setAge(-100);
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(calf.isBaby(), "frozen cow calf should still be a baby, age " + calf.getAge());
            helper.assertFalse(piglet.isBaby(), "accelerated piglet should have grown up, age " + piglet.getAge());
            helper.succeed();
        });
    }

    // --- breed cooldown --------------------------------------------------------------------

    /**
     * Breed cooldown, both directions in one test: a frozen default keeps a cow mid-cooldown, while
     * a fast per-species override drains a pig's cooldown to breed-ready (age 0).
     */
    @GameTest(template = "arena")
    public void breedCooldownScalesPerSpecies(GameTestHelper helper) {
        TempoConfig.COOLDOWN_DEFAULT.set(0.0);
        TempoConfig.COOLDOWN_OVERRIDES.set(List.of("minecraft:pig=1000"));
        TempoTuning.reload();
        Cow cow = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));
        cow.setAge(100); // mid post-breed cooldown
        Pig pig = helper.spawn(EntityType.PIG, new BlockPos(5, 2, 3));
        pig.setAge(100);
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(cow.getAge() >= 95, "frozen cooldown should barely move, was " + cow.getAge());
            helper.assertValueEqual(pig.getAge(), 0, "accelerated pig cooldown should be cleared");
            helper.succeed();
        });
    }

    // --- gestation -------------------------------------------------------------------------

    /**
     * Gestation, both cases in one test: a cow (override 20 ticks) breeds into a delayed birth with
     * the cooldown applied exactly once, while a pig (default 0) keeps the vanilla instant baby.
     */
    @GameTest(template = "arena")
    public void gestationDelaysThenDeliversAndZeroStaysInstant(GameTestHelper helper) {
        TempoConfig.GESTATION_DEFAULT.set(0.0);
        TempoConfig.GESTATION_OVERRIDES.set(List.of("minecraft:cow=20"));
        TempoTuning.reload();
        ServerLevel level = helper.getLevel();

        Cow mother = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));
        Cow father = helper.spawn(EntityType.COW, new BlockPos(4, 2, 3));
        mother.spawnChildFromBreeding(level, father);

        // Synchronous, before the next tick: no calf yet, mother expecting, cooldown applied once.
        helper.assertValueEqual(babyCount(helper, Cow.class), 0, "no calf should spawn immediately under gestation");
        helper.assertTrue(mother.hasData(TempoAttachments.EXPECTING)
                && mother.getData(TempoAttachments.EXPECTING).isExpecting(), "mother should be expecting");
        helper.assertValueEqual(mother.getAge(), VANILLA_BREED_COOLDOWN, "breed cooldown should be applied once");

        // A pig pair with gestation 0 keeps the vanilla instant baby.
        Pig sow = helper.spawn(EntityType.PIG, new BlockPos(6, 2, 3));
        Pig boar = helper.spawn(EntityType.PIG, new BlockPos(7, 2, 3));
        sow.spawnChildFromBreeding(level, boar);
        helper.assertValueEqual(babyCount(helper, Pig.class), 1, "zero-gestation pig should birth instantly");
        helper.assertFalse(sow.hasData(TempoAttachments.EXPECTING), "no gestation should be recorded at 0 ticks");

        helper.runAfterDelay(30, () -> {
            helper.assertValueEqual(babyCount(helper, Cow.class), 1, "gestation should have delivered a calf");
            helper.assertFalse(mother.hasData(TempoAttachments.EXPECTING), "pregnancy should clear after delivery");
            helper.succeed();
        });
    }

    // --- egg laying ------------------------------------------------------------------------

    /**
     * Egg laying, both directions in one test: a frozen default holds an adult chicken's egg timer
     * still, while a vanilla-rate override on a second species keeps counting down. The chick's
     * timer is left alone, matching vanilla's own adult-only countdown.
     */
    @GameTest(template = "arena")
    public void eggLayingFreezesAdultTimerOnly(GameTestHelper helper) {
        TempoConfig.EGG_DEFAULT.set(0.0);
        TempoConfig.EGG_OVERRIDES.set(List.of());
        TempoTuning.reload();
        Chicken hen = helper.spawn(EntityType.CHICKEN, new BlockPos(3, 2, 3));
        hen.eggTime = 1000;
        Chicken chick = helper.spawn(EntityType.CHICKEN, new BlockPos(5, 2, 3));
        chick.setAge(-24000);
        chick.eggTime = 1000;
        helper.runAfterDelay(40, () -> {
            helper.assertValueEqual(hen.eggTime, 1000, "frozen hen egg timer should not move");
            helper.assertValueEqual(chick.eggTime, 1000, "a chick's egg timer is vanilla's (frozen) and untouched");
            TempoConfig.EGG_DEFAULT.set(1.0);
            TempoTuning.reload();
            helper.runAfterDelay(20, () -> {
                helper.assertTrue(hen.eggTime <= 985, "vanilla rate should count the timer down, was " + hen.eggTime);
                helper.succeed();
            });
        });
    }
}
