package com.newhaven.core.gametest;

import com.mojang.authlib.GameProfile;
import com.newhaven.core.mixin.create.PlacementInfoAccessor;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.Create;
import com.simibubi.create.content.decoration.girder.GirderBlock;
import com.simibubi.create.content.trains.graph.DimensionPalette;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackBlockItem;
import com.simibubi.create.content.trains.track.TrackPaver;
import com.simibubi.create.content.trains.track.TrackPlacement;
import com.simibubi.create.content.trains.track.TrackPropagator;
import com.simibubi.create.content.trains.track.TrackShape;
import com.simibubi.create.content.trains.track.TrackMaterial;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Only compiled/loaded by -PcreateIntegration; drives the real pinned item's and planner's gates. */
@GameTestHolder("newhaven_tracks")
@PrefixGameTestTemplate(false)
public class TrackSupportGameTests {
    @GameTest(template = "newhavencoregametests.arena", timeoutTicks = 200)
    public void pinnedCreatePlacement(GameTestHelper helper) {
        helper.assertTrue(ModList.get().getModContainerById("create").orElseThrow()
                .getModInfo().getVersion().toString().equals("6.0.10"), "must run against pinned Create 6.0.10");
        Rig rig = new Rig(helper);
        for (BlockState support : new BlockState[] {
                Blocks.STONE.defaultBlockState(),
                Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP),
                Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE),
                AllBlocks.METAL_GIRDER.getDefaultState(),
                AllBlocks.METAL_GIRDER.getDefaultState().setValue(GirderBlock.AXIS, Direction.Axis.X)
                        .setValue(GirderBlock.X, true),
                AllBlocks.METAL_GIRDER.getDefaultState().setValue(BlockStateProperties.WATERLOGGED, true)}) {
            rig.direct(support, true);
        }
        for (BlockState support : new BlockState[] {
                Blocks.AIR.defaultBlockState(), Blocks.WATER.defaultBlockState(),
                Blocks.SHORT_GRASS.defaultBlockState(), Blocks.STONE_SLAB.defaultBlockState(),
                AllBlocks.TRACK.getDefaultState()}) {
            rig.direct(support, false);
        }
        rig.straight(false);
        rig.straight(true);
        rig.curve("turn-full-deck", new BlockPos(16, 5, 16), TrackShape.XO, TrackShape.ZO, Blocks.STONE);
        rig.curve("turn-slab-deck", new BlockPos(16, 5, 16), TrackShape.XO, TrackShape.ZO, Blocks.STONE_SLAB);
        rig.curve("ascending-full-deck", new BlockPos(20, 7, 4), TrackShape.XO, TrackShape.XO, Blocks.STONE);
        rig.curve("ascending-slab-deck", new BlockPos(20, 7, 4), TrackShape.XO, TrackShape.XO, Blocks.STONE_SLAB);
        rig.curve("slope-transition", new BlockPos(14, 9, 4), TrackShape.AE, TrackShape.XO, Blocks.STONE_SLAB);
        // Core hibernates empty servers, so explicitly tick the real existing BE rather than
        // awaiting level ticks in a headless server with no connected players.
        TrackBlockEntity old = (TrackBlockEntity) rig.level.getBlockEntity(rig.oldTrack);
        for (int i = 0; i < 5; i++) {
            old.tick();
        }
        helper.assertFalse(old.getConnections().isEmpty(), "pre-existing floating connection survives BE ticks");
        System.out.println("[track-support] pinned Create: all placement, deck, rejection atomicity and old-track checks passed");
        helper.succeed();
    }

    private static final class Rig {
        final GameTestHelper helper;
        final ServerLevel level;
        final ServerPlayer player;
        final BlockPos origin;
        final BlockPos start;
        final BlockPos oldTrack;

        Rig(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            // This namespace runs alone in Gradle's disposable GameTest world. A separate cleared
            // volume above the small shared template fits a long span and does not touch its barriers.
            origin = helper.absolutePos(new BlockPos(0, 20, 0));
            start = origin.offset(4, 5, 4);
            oldTrack = origin.offset(2, 10, 2);
            player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "track-support"));
            player.setGameMode(GameType.SURVIVAL);
        }

        void reset() {
            for (BlockPos pos : BlockPos.betweenClosed(origin, origin.offset(24, 12, 20))) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
            level.setBlock(oldTrack, track(TrackShape.XO).setValue(TrackBlock.HAS_BE, true), 3);
            BlockPos oldEnd = oldTrack.offset(12, 0, 12);
            level.setBlock(oldEnd, track(TrackShape.ZO).setValue(TrackBlock.HAS_BE, true), 3);
            // Fixture represents an already-built unsupported world connection. Creating it directly
            // is intentional: the placement gate must neither migrate it nor remove it on later ticks.
            BezierConnection oldCurve = new BezierConnection(Couple.create(oldTrack, oldEnd),
                    Couple.create(Vec3.atBottomCenterOf(oldTrack).add(0.5, 0, 0),
                            Vec3.atBottomCenterOf(oldEnd).add(0, 0, -0.5)),
                    Couple.create(new Vec3(1, 0, 0), new Vec3(0, 0, -1)),
                    Couple.create(new Vec3(0, 1, 0), new Vec3(0, 1, 0)), true, false, TrackMaterial.ANDESITE);
            ((TrackBlockEntity) level.getBlockEntity(oldTrack)).addConnection(oldCurve);
            ((TrackBlockEntity) level.getBlockEntity(oldEnd)).addConnection(oldCurve.secondary());
            TrackPropagator.onRailAdded(level, oldTrack, level.getBlockState(oldTrack));
            helper.assertFalse(Create.RAILWAYS.trackNetworks.isEmpty(), "old floating track has a real railway graph");
            player.getInventory().clearContent();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AllBlocks.TRACK.asItem(), 64));
            player.setYRot(-90);
            player.setXRot(0);
            player.setPos(start.getX(), start.getY() + 2, start.getZ());
        }

        void direct(BlockState support, boolean expected) {
            reset();
            level.setBlock(start.below(), support, 2);
            Snapshot before = snapshot();
            ItemStack stack = player.getMainHandItem();
            InteractionResult result = stack.getItem().useOn(context(start));
            helper.assertTrue(result.consumesAction() == expected, "direct useOn: " + support + " -> " + result);
            if (expected) {
                helper.assertTrue(level.getBlockState(start).getBlock() instanceof TrackBlock, "direct track placed");
                helper.assertTrue(stack.getCount() == 63, "direct placement costs stock one item");
            } else {
                before.assertUnchanged("direct useOn reject " + support);
                result = ((BlockItem) stack.getItem()).place(new BlockPlaceContext(context(start)));
                helper.assertTrue(result == InteractionResult.FAIL, "inherited direct place() also rejects");
                before.assertUnchanged("direct place reject " + support);
                result = player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(start), Direction.UP, start, false));
                helper.assertTrue(result == InteractionResult.FAIL, "server game-mode useItemOn rejects");
                before.assertUnchanged("server direct reject " + support);
                player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(AllBlocks.TRACK.asItem(), 64));
                before = snapshot();
                result = player.getOffhandItem().getItem().useOn(new UseOnContext(player, InteractionHand.OFF_HAND,
                        new BlockHitResult(Vec3.atCenterOf(start), Direction.UP, start, false)));
                helper.assertTrue(result == InteractionResult.FAIL, "offhand useOn rejects");
                before.assertUnchanged("offhand reject " + support);
            }
            System.out.println("[track-support] direct " + support + " expected=" + expected);
        }

        void straight(boolean creative) {
            reset();
            player.setGameMode(creative ? GameType.CREATIVE : GameType.SURVIVAL);
            BlockPos end = origin.offset(20, 5, 4);
            level.setBlock(start, track(TrackShape.XO), 3);
            level.setBlock(start.below(), Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(end.below(), Blocks.STONE.defaultBlockState(), 3);
            select();
            // Offhand girder cannot turn an unsupported span into a supported bridge.
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(AllBlocks.METAL_GIRDER.asItem(), 64));
            Snapshot before = snapshot();
            var rejected = connect(end, TrackShape.XO);
            helper.assertFalse(access(rejected).newhaven$valid(), "supported endpoints do not support the middle");
            before.assertUnchanged("long span, creative=" + creative);
            InteractionResult itemResult = player.getMainHandItem().getItem().useOn(context(end));
            helper.assertTrue(itemResult == InteractionResult.FAIL, "item connection entry also rejects span");
            before.assertUnchanged("item long span");
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            for (int x = 4; x <= 20; x++) {
                level.setBlock(origin.offset(x, 4, 4), Blocks.STONE.defaultBlockState(), 3);
            }
            var accepted = connect(end, TrackShape.XO);
            helper.assertTrue(access(accepted).newhaven$valid(), "fully supported straight succeeds");
            for (int x = 4; x <= 20; x++) {
                helper.assertTrue(level.getBlockState(origin.offset(x, 5, 4)).getBlock() instanceof TrackBlock,
                        "straight track at " + x);
            }
            helper.assertTrue(player.getMainHandItem().getCount() == (creative ? 64 : 48), "stock straight cost");
            helper.assertTrue(level.getBlockState(oldTrack).getBlock() instanceof TrackBlock, "old floating track preserved");
            player.setGameMode(GameType.SURVIVAL);
            System.out.println("[track-support] straight reject/success creative=" + creative);
        }

        void curve(String name, BlockPos relativeEnd, TrackShape firstShape, TrackShape lastShape, Block paving) {
            reset();
            BlockPos end = origin.offset(relativeEnd);
            level.setBlock(start, track(firstShape), 3);
            level.setBlock(start.below(), Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(end.below(), Blocks.STONE.defaultBlockState(), 3);
            player.setYRot(lastShape == TrackShape.ZO ? 0 : -90);
            select();
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(AllBlocks.METAL_GIRDER.asItem(), 64));
            Snapshot before = snapshot();
            var rejected = connect(end, lastShape);
            var plan = access(rejected);
            helper.assertFalse(plan.newhaven$valid(), name + " floating curve rejects");
            helper.assertTrue(plan.newhaven$curve() != null, name + " generated real Bezier geometry");
            before.assertUnchanged(name + " floating reject");
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);

            // Create itself builds the appropriate stair-stepped slab/full-block deck, independent
            // of our predicate. This catches support-height errors on slopes and curve raster offsets.
            var visited = new HashSet<BlockPos>();
            TrackPaver.paveStraight(level, plan.newhaven$pos1().below(), plan.newhaven$axis1(),
                    plan.newhaven$extent1() + 1, paving, false, visited);
            TrackPaver.paveStraight(level, plan.newhaven$pos2().below(), plan.newhaven$axis2(),
                    plan.newhaven$extent2() + 1, paving, false, visited);
            TrackPaver.paveCurve(level, plan.newhaven$curve(), paving, false, visited);

            // Remove an entire interior deck column; supported endpoints are unchanged.
            BlockPos middle = BlockPos.containing(plan.newhaven$curve().getPosition(0.5));
            Map<BlockPos, BlockState> removed = new HashMap<>();
            for (int y = origin.getY(); y <= middle.getY(); y++) {
                BlockPos pos = new BlockPos(middle.getX(), y, middle.getZ());
                removed.put(pos, level.getBlockState(pos));
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
            before = snapshot();
            helper.assertFalse(access(connect(end, lastShape)).newhaven$valid(), name + " missing middle rejects");
            before.assertUnchanged(name + " deck hole reject");
            removed.forEach((pos, state) -> level.setBlock(pos, state, 2));
            var accepted = connect(end, lastShape);
            helper.assertTrue(access(accepted).newhaven$valid(), name + " Create's proper deck succeeds");
            var curve = access(accepted).newhaven$curve();
            helper.assertTrue(level.getBlockEntity(curve.bePositions.getFirst()) instanceof TrackBlockEntity first
                    && first.getConnections().containsKey(curve.bePositions.getSecond()), name + " forward connection");
            helper.assertTrue(level.getBlockEntity(curve.bePositions.getSecond()) instanceof TrackBlockEntity second
                    && second.getConnections().containsKey(curve.bePositions.getFirst()), name + " reverse connection");
            helper.assertTrue(player.getMainHandItem().getCount() == 64 - accepted.requiredTracks, name + " stock cost");
            helper.assertTrue(level.getBlockState(oldTrack).getValue(TrackBlock.HAS_BE), name + " old floating BE preserved");
            System.out.println("[track-support] " + name + " reject/hole/success, stockCost=" + accepted.requiredTracks);
        }

        void select() {
            helper.assertTrue(TrackBlockItem.select(level, start, new Vec3(1, 0, 0), player.getMainHandItem()),
                    "select existing start track");
        }

        TrackPlacement.PlacementInfo connect(BlockPos end, TrackShape shape) {
            return TrackPlacement.tryConnect(level, player, end, track(shape), player.getMainHandItem(),
                    AllBlocks.METAL_GIRDER.isIn(player.getOffhandItem()), false);
        }

        UseOnContext context(BlockPos target) {
            return new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false));
        }

        Snapshot snapshot() { return new Snapshot(); }

        final class Snapshot {
            final Map<BlockPos, BlockState> blocks = new HashMap<>();
            final Map<BlockPos, CompoundTag> entities = new HashMap<>();
            final Map<UUID, CompoundTag> graphs = graphs();
            final ItemStack main = player.getMainHandItem().copy();
            final ItemStack offhand = player.getOffhandItem().copy();

            Snapshot() {
                for (BlockPos pos : BlockPos.betweenClosed(origin, origin.offset(24, 12, 20))) {
                    blocks.put(pos.immutable(), level.getBlockState(pos));
                    if (level.getBlockEntity(pos) != null) {
                        entities.put(pos.immutable(), level.getBlockEntity(pos).saveWithFullMetadata(level.registryAccess()));
                    }
                }
            }

            void assertUnchanged(String label) {
                Snapshot after = new Snapshot();
                helper.assertTrue(blocks.equals(after.blocks), label + ": no partial block/pavement writes");
                helper.assertTrue(entities.equals(after.entities), label + ": no partial BE/connection writes, old tracks intact");
                helper.assertTrue(graphs.equals(after.graphs), label + ": railway graph unchanged");
                helper.assertTrue(ItemStack.matches(main, player.getMainHandItem()), label + ": no track cost or selection loss");
                helper.assertTrue(ItemStack.matches(offhand, player.getOffhandItem()), label + ": no support-item cost");
            }
        }

        Map<UUID, CompoundTag> graphs() {
            Map<UUID, CompoundTag> result = new HashMap<>();
            Create.RAILWAYS.trackNetworks.forEach((id, graph) ->
                    result.put(id, graph.write(level.registryAccess(), new DimensionPalette())));
            return result;
        }
    }

    private static BlockState track(TrackShape shape) {
        return AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, shape);
    }

    private static PlacementInfoAccessor access(TrackPlacement.PlacementInfo info) {
        return (PlacementInfoAccessor) info;
    }
}
