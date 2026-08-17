package com.newhaven.core.gametest;

import com.newhaven.core.CatchupEvents;
import com.newhaven.core.NaturalDeathEvents;
import com.newhaven.core.NewHavenCoreMod;
import com.newhaven.core.WildlifeRepopulation;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * Integration gate for the catch-up mechanics — the two behaviors the pure {@code CatchupTest} can't
 * reach: crops replay their real {@code randomTick} forward, and baby / cooldown ages move via the
 * live helper on real entities.
 */
@GameTestHolder(NewHavenCoreMod.MOD_ID)
public class NewHavenCoreGameTests {

    /** A wheat crop replayed forward over a gap grows — proving randomTick replay works end to end. */
    @GameTest(template = "arena")
    public void cropReplayGrowsWheat(GameTestHelper helper) {
        BlockPos farmland = new BlockPos(2, 1, 2);
        BlockPos crop = new BlockPos(2, 2, 2);
        helper.setBlock(farmland, Blocks.FARMLAND);
        helper.setBlock(crop, Blocks.WHEAT);                // age 0
        helper.setBlock(new BlockPos(2, 5, 2), Blocks.GLOWSTONE); // guarantee light >= 9

        ServerLevel level = helper.getLevel();
        CatchupEvents.replayGrowth(level, helper.absolutePos(crop), 512);

        BlockState grown = helper.getBlockState(crop);
        int age = grown.getValue(CropBlock.AGE);
        helper.assertTrue(age >= 1, "wheat should have grown from replayed random ticks, age " + age);
        helper.succeed();
    }

    /** A large gap ages a calf up to an adult; a small gap leaves it a (older) baby. */
    @GameTest(template = "arena")
    public void babyCatchupAgesTowardAdult(GameTestHelper helper) {
        Cow bigGap = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));
        bigGap.setAge(-1000);
        CatchupEvents.ageForGap(bigGap, 4000, 0.7); // step 2800 > 1000 → clamps to adult
        helper.assertFalse(bigGap.isBaby(), "a long gap should grow the calf up, age " + bigGap.getAge());

        Cow smallGap = helper.spawn(EntityType.COW, new BlockPos(5, 2, 3));
        smallGap.setAge(-1000);
        CatchupEvents.ageForGap(smallGap, 500, 0.7); // step 350 → -650, still a baby but older
        helper.assertTrue(smallGap.isBaby(), "a short gap should still leave a baby");
        helper.assertTrue(smallGap.getAge() > -1000, "but it should have aged, age " + smallGap.getAge());
        helper.succeed();
    }

    /** A breeding cooldown (positive age) drains toward breed-ready over a gap, never past 0. */
    @GameTest(template = "arena")
    public void cooldownCatchupClears(GameTestHelper helper) {
        Cow cow = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));
        cow.setAge(1000); // mid post-breed cooldown
        CatchupEvents.ageForGap(cow, 4000, 0.7); // step 2800 > 1000 → clears to 0
        helper.assertValueEqual(cow.getAge(), 0, "cooldown should clear to breed-ready, never negative");
        helper.succeed();
    }

    /**
     * Drops-only-from-a-real-kill: an attacker-less death (suffocation) suppresses a mob's drops, while a
     * player-attributed death does not. Exercises the real {@link DamageSources} the game builds.
     */
    @GameTest(template = "arena")
    public void suppressesDropsOnlyForAttackerlessDeaths(GameTestHelper helper) {
        Cow cow = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));
        DamageSources sources = helper.getLevel().damageSources();

        helper.assertTrue(
                NaturalDeathEvents.shouldSuppressDrops(cow, sources.inWall()),
                "suffocation has no attacker — drops should be suppressed");
        helper.assertFalse(
                NaturalDeathEvents.shouldSuppressDrops(cow, sources.mobAttack(cow)),
                "a mob kill has an attacker — drops should be kept");
        helper.assertFalse(
                NaturalDeathEvents.shouldSuppressDrops(
                        helper.makeMockPlayer(GameType.SURVIVAL), sources.inWall()),
                "player victims are exempt — inventory drops must never be suppressed");
        helper.succeed();
    }

    /**
     * Repopulation density cap only counts LAND animals (CREATURE): a cow counts, a cod (WATER_CREATURE)
     * does not. This is the add-only safety — the cap that stops a chunk being piled onto must ignore the
     * self-populating water/ambient life the system deliberately leaves alone.
     */
    @GameTest(template = "arena")
    public void densityCapCountsLandAnimalsOnly(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos here = new BlockPos(3, 2, 3);
        ChunkPos chunk = new ChunkPos(helper.absolutePos(here));

        // Delta-based (robust to anything else already in the chunk): a cod adds nothing, a cow adds one.
        int base = WildlifeRepopulation.countLandCreatures(level, chunk);
        helper.spawn(EntityType.COD, here); // WATER_CREATURE — self-populating, must be ignored
        helper.assertValueEqual(WildlifeRepopulation.countLandCreatures(level, chunk), base,
                "a cod (WATER_CREATURE) must not count toward the land-animal density cap");
        helper.spawn(EntityType.COW, new BlockPos(5, 2, 3)); // CREATURE
        helper.assertValueEqual(WildlifeRepopulation.countLandCreatures(level, chunk), base + 1,
                "a cow (CREATURE) must count exactly once");
        helper.succeed();
    }
}
