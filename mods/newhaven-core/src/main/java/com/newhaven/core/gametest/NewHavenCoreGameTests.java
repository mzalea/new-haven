package com.newhaven.core.gametest;

import com.newhaven.core.CatchupEvents;
import com.newhaven.core.NewHavenCoreMod;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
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
}
