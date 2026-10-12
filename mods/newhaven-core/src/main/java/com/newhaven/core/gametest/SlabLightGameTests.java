package com.newhaven.core.gametest;

import com.newhaven.core.NewHavenCoreConfig;
import com.newhaven.core.NewHavenCoreMod;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Slab light (SlabStairLightMixin) measured on the real light engine. A torch sits at the bottom
 * of a one-block shaft walled in stone; the block under test sits on top of the torch and the
 * block light is read in the air above it. The shaft means the only way for light to reach the
 * probe is straight up through the test block. Torch 14 -> test block 13 -> probe 12 when light
 * passes; 0 when the block's bottom face occludes, which is vanilla for slabs and stairs.
 *
 * <p>The switched-off case lives in its own batch: batches run one after another, so flipping
 * the shared config flag there can never race the on-cases, which run in parallel in the
 * default batch.
 */
@GameTestHolder(NewHavenCoreMod.MOD_ID)
@PrefixGameTestTemplate(false)
public class SlabLightGameTests {

    private static final BlockPos BASE = new BlockPos(4, 1, 4);
    private static final BlockPos TORCH = BASE.above();
    private static final BlockPos TEST_BLOCK = TORCH.above();
    private static final BlockPos PROBE = TEST_BLOCK.above();
    private static final int LIGHT_SETTLE_TICKS = 10;

    private static void buildShaft(GameTestHelper helper, BlockState testBlock) {
        for (int x = 3; x <= 5; x++) {
            for (int z = 3; z <= 5; z++) {
                for (int y = 1; y <= 4; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                }
            }
        }
        helper.setBlock(TORCH, Blocks.TORCH);
        helper.setBlock(TEST_BLOCK, testBlock);
        helper.setBlock(PROBE, Blocks.AIR);
    }

    private static int blockLightAt(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getBrightness(LightLayer.BLOCK, helper.absolutePos(pos));
    }

    private static void expectProbeLight(GameTestHelper helper, int expected, String what) {
        helper.runAfterDelay(LIGHT_SETTLE_TICKS, () -> {
            int torch = blockLightAt(helper, TORCH);
            int probe = blockLightAt(helper, PROBE);
            helper.assertTrue(torch == 14, "torch block light must be 14, was " + torch);
            helper.assertTrue(probe == expected,
                    what + ": block light above must be " + expected + ", was " + probe);
            helper.succeed();
        });
    }

    @GameTest(template = "newhavencoregametests.arena")
    public void bottomSlabLetsTorchLightThrough(GameTestHelper helper) {
        helper.assertTrue(NewHavenCoreConfig.SLAB_LIGHT_ENABLED.get(),
                "this gate assumes slab light is enabled (the shipped default)");
        buildShaft(helper, Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
        expectProbeLight(helper, 12, "bottom slab");
    }

    @GameTest(template = "newhavencoregametests.arena")
    public void topSlabLetsTorchLightThrough(GameTestHelper helper) {
        buildShaft(helper, Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        expectProbeLight(helper, 12, "top slab");
    }

    @GameTest(template = "newhavencoregametests.arena")
    public void stairsLetTorchLightThrough(GameTestHelper helper) {
        buildShaft(helper, Blocks.STONE_STAIRS.defaultBlockState());
        expectProbeLight(helper, 12, "stairs");
    }

    /** A double slab is a full block and must still block light. */
    @GameTest(template = "newhavencoregametests.arena")
    public void doubleSlabStillBlocksLight(GameTestHelper helper) {
        buildShaft(helper, Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE));
        expectProbeLight(helper, 0, "double slab");
    }

    private static final String OFF_BATCH = "newhaven_slab_light_off";

    @BeforeBatch(batch = OFF_BATCH)
    public static void switchOff(ServerLevel level) {
        NewHavenCoreConfig.SLAB_LIGHT_ENABLED.set(false);
    }

    @AfterBatch(batch = OFF_BATCH)
    public static void switchBackOn(ServerLevel level) {
        NewHavenCoreConfig.SLAB_LIGHT_ENABLED.set(true);
    }

    /** With the switch off a bottom slab occludes like vanilla: nothing reaches the probe. */
    @GameTest(template = "newhavencoregametests.arena", batch = OFF_BATCH)
    public void disabledFlagRestoresVanillaOcclusion(GameTestHelper helper) {
        helper.assertFalse(NewHavenCoreConfig.SLAB_LIGHT_ENABLED.get(), "the off batch must start switched off");
        buildShaft(helper, Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
        expectProbeLight(helper, 0, "bottom slab with slab light off");
    }
}
