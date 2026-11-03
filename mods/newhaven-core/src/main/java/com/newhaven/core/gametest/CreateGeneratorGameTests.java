package com.newhaven.core.gametest;

import java.lang.reflect.Field;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.fluids.FluidInteractionRegistry.InteractionInformation;
import net.neoforged.neoforge.fluids.FluidType;

/** Real pinned mod integration; reflection keeps the normal no-Create runtime independent. */
@GameTestHolder("newhaven_generator")
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = "newhaven_core", bus = EventBusSubscriber.Bus.MOD)
public class CreateGeneratorGameTests {
    private static final String DRILL = "com.simibubi.create.content.kinetics.drill.";
    private static final BlockPos TARGET = new BlockPos(3, 3, 3);

    @SubscribeEvent
    public static void filterUpstreamFixtures(RegisterGameTestsEvent event) {
        if ("newhaven_generator".equals(System.getProperty("neoforge.enabledGameTestNamespaces"))) {
            // CobbleGen registers these directly, bypassing NeoForge's namespace filter.
            // They require its special test config (barrier/bedrock drops), not our production rules.
            GameTestRegistry.getAllTestFunctions().removeIf(test -> test.structureName().startsWith("cobblegen:"));
        }
    }

    @GameTest(template = "newhavencoregametests.arena", timeoutTicks = 200)
    public void cobblestoneCannotBeRepeatedlyHarvestedIntoMillstone(GameTestHelper helper) throws Exception {
        Object drill = setup(helper, Blocks.COBBLESTONE, false);
        Object millstone = helper.getLevel().getBlockEntity(helper.absolutePos(TARGET.below()));
        var canProcess = millstone.getClass().getDeclaredMethod("canProcess", ItemStack.class);
        canProcess.setAccessible(true);
        helper.assertTrue((boolean) canProcess.invoke(millstone, new ItemStack(Items.COBBLESTONE)),
                "the baseline millstone must accept cobblestone for the gravel chain");
        helper.assertTrue(!(boolean) canProcess.invoke(millstone, new ItemStack(Items.COBBLED_DEEPSLATE)),
                "regenerated cobbled deepslate must not feed the gravel/iron chain");
        helper.assertTrue(!optimise(drill, Blocks.COBBLESTONE),
                "old cobblestone must leave the cached harvest path (the iron bypass)");
        drill.getClass().getMethod("onBlockBroken", BlockState.class)
                .invoke(drill, Blocks.COBBLESTONE.defaultBlockState());
        helper.assertBlockNotPresent(Blocks.COBBLESTONE, TARGET);
        helper.getLevel().scheduleTick(helper.absolutePos(TARGET.east()), Fluids.LAVA, 1);
        helper.succeedWhen(() -> {
            helper.assertTrue(helper.getBlockState(TARGET).is(Blocks.COBBLED_DEEPSLATE),
                    "target=" + helper.getBlockState(TARGET) + ", lava=" + helper.getBlockState(TARGET.east())
                            + ", water=" + helper.getBlockState(TARGET.west()));
            try {
                for (int i = 0; i < 20; i++) {
                    helper.assertTrue(optimise(drill, Blocks.COBBLED_DEEPSLATE),
                            "regenerated deepslate must retain optimized harvesting");
                    helper.assertBlockPresent(Blocks.COBBLED_DEEPSLATE, TARGET);
                    helper.assertTrue(!optimise(drill, Blocks.COBBLESTONE),
                            "cached prediction must never resume cobblestone harvesting");
                }
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
        });
    }

    @GameTest(template = "newhavencoregametests.arena", timeoutTicks = 200)
    public void stonePredictionAndRegenerationAgree(GameTestHelper helper) throws Exception {
        // Horizontal drill leaves room for lava above the water/stone target.
        Object drill = setup(helper, Blocks.STONE, true);
        helper.assertTrue(!optimise(drill, Blocks.STONE), "old stone must break normally");
        drill.getClass().getMethod("onBlockBroken", BlockState.class)
                .invoke(drill, Blocks.STONE.defaultBlockState());
        // A stone generator is water replenished beneath falling lava.
        helper.setBlock(TARGET, Blocks.WATER);
        helper.succeedWhen(() -> {
            helper.assertBlockPresent(Blocks.DEEPSLATE, TARGET);
            try {
                helper.assertTrue(!optimise(drill, Blocks.STONE), "stone must not resume cached harvesting");
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
        });
    }

    @GameTest(template = "newhavencoregametests.arena")
    @SuppressWarnings("unchecked")
    public void stoneReturnIsCorrectedAndOtherReturnsSurvive(GameTestHelper helper) throws Exception {
        setup(helper, Blocks.STONE, true);
        // Pinned NeoForge has no native stone interaction in this registry. Supply one temporarily
        // to exercise Create's actual determineOutput return path, then restore the real registry.
        var interactions = (java.util.Map<FluidType, java.util.List<InteractionInformation>>)
                Class.forName("com.simibubi.create.foundation.mixin.accessor.FluidInteractionRegistryAccessor")
                        .getMethod("getInteractions").invoke(null);
        var lava = NeoForgeMod.LAVA_TYPE.value();
        var original = interactions.get(lava);
        try {
            interactions.put(lava, java.util.List.of(new InteractionInformation(
                    (level, pos, neighbor, fluid) -> true, Blocks.STONE.defaultBlockState())));
            helper.assertTrue(predict(helper).is(Blocks.DEEPSLATE), "stone return must become deepslate");
            interactions.put(lava, java.util.List.of(new InteractionInformation(
                    (level, pos, neighbor, fluid) -> true, Blocks.OBSIDIAN.defaultBlockState())));
            helper.assertTrue(predict(helper).is(Blocks.OBSIDIAN), "other returns must be preserved");
        } finally {
            interactions.put(lava, original);
        }
        helper.succeed();
    }

    @GameTest(template = "newhavencoregametests.arena")
    public void ordinaryMiningAndBasaltStayUnchanged(GameTestHelper helper) throws Exception {
        Object drill = setup(helper, Blocks.IRON_ORE, false);
        helper.setBlock(TARGET.east(), Blocks.AIR);
        helper.setBlock(TARGET.west(), Blocks.AIR);
        helper.assertTrue(!optimise(drill, Blocks.IRON_ORE), "ordinary ore must not be cached");
        drill.getClass().getMethod("onBlockBroken", BlockState.class)
                .invoke(drill, Blocks.IRON_ORE.defaultBlockState());
        helper.assertBlockNotPresent(Blocks.IRON_ORE, TARGET);

        // Basalt prediction requires soul soil below and adjacent blue ice.
        BlockPos absolute = helper.absolutePos(TARGET);
        helper.getLevel().setBlock(absolute.west().above(), Blocks.GLASS.defaultBlockState(), 2);
        helper.getLevel().setBlock(absolute.below(), Blocks.SOUL_SOIL.defaultBlockState(), 2);
        helper.getLevel().setBlock(absolute.east(), Blocks.BLUE_ICE.defaultBlockState(), 2);
        helper.getLevel().setBlock(absolute.west(), Blocks.LAVA.defaultBlockState(), 2);
        helper.assertTrue(predict(helper).is(Blocks.BASALT), "basalt prediction must remain basalt");
        helper.succeed();
    }

    private static BlockState predict(GameTestHelper helper) throws Exception {
        BlockPos absolute = helper.absolutePos(TARGET);
        Object config = Class.forName(DRILL + "CobbleGenOptimisation$CobbleGenBlockConfiguration")
                .getConstructor(java.util.List.class).newInstance(java.util.Arrays.stream(Direction.values())
                        .map(d -> helper.getLevel().getBlockState(absolute.relative(d))).toList());
        return (BlockState) Class.forName(DRILL + "CobbleGenOptimisation")
                .getMethod("determineOutput", net.minecraft.server.level.ServerLevel.class,
                        BlockPos.class, config.getClass()).invoke(null, helper.getLevel(), absolute, config);
    }

    private static Object setup(GameTestHelper helper, Block initial, boolean stone) throws Exception {
        BlockPos absolute = helper.absolutePos(TARGET);
        // Contain both source fluids so they flow into the mined target rather than draining away.
        for (int x = 1; x <= 5; x++) {
            for (int y = 2; y <= 5; y++) {
                for (int z = 1; z <= 5; z++) {
                    helper.getLevel().setBlock(helper.absolutePos(new BlockPos(x, y, z)),
                            Blocks.GLASS.defaultBlockState(), 2);
                }
            }
        }
        Direction facing = stone ? Direction.SOUTH : Direction.DOWN;
        Block drillBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:mechanical_drill"));
        Block millstone = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:millstone"));
        helper.assertTrue(drillBlock != Blocks.AIR && millstone != Blocks.AIR, "pinned Create must be loaded");
        helper.getLevel().setBlock(absolute, initial.defaultBlockState(), 2);
        helper.getLevel().setBlock(absolute.below(), millstone.defaultBlockState(), 2);
        helper.getLevel().setBlock(absolute.relative(facing.getOpposite()),
                drillBlock.defaultBlockState().setValue(BlockStateProperties.FACING, facing), 2);
        helper.getLevel().setBlock(absolute.west(), Blocks.WATER.defaultBlockState(), 2);
        if (!stone) {
            // Falling water beside the target cannot spread into the lava source and turn it
            // into obsidian. This is the usual water-side drain in a cobblestone generator.
            helper.getLevel().setBlock(absolute.west().below(), Blocks.AIR.defaultBlockState(), 2);
            helper.getLevel().setBlock(absolute.west().above(), Blocks.WATER.defaultBlockState(), 2);
            helper.getLevel().setBlock(absolute.west(),
                    Fluids.FLOWING_WATER.getFlowing(8, true).createLegacyBlock(), 2);
        }
        helper.getLevel().setBlock(stone ? absolute.above() : absolute.east(),
                Blocks.LAVA.defaultBlockState(), 3);
        Object drill = helper.getLevel().getBlockEntity(absolute.relative(facing.getOpposite()));
        Field breakingPos = Class.forName("com.simibubi.create.content.kinetics.base.BlockBreakingKineticBlockEntity")
                .getDeclaredField("breakingPos");
        breakingPos.setAccessible(true);
        breakingPos.set(drill, absolute);
        // Initialize the millstone's DirectBeltInputBehaviour before calling the drill harvest path.
        Object receiver = helper.getLevel().getBlockEntity(absolute.below());
        receiver.getClass().getMethod("initialize").invoke(receiver);
        return drill;
    }

    private static boolean optimise(Object drill, Block block) throws ReflectiveOperationException {
        return (boolean) drill.getClass().getMethod("optimiseCobbleGen", BlockState.class)
                .invoke(drill, block.defaultBlockState());
    }
}
