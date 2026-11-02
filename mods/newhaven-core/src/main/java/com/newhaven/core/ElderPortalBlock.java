package com.newhaven.core;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.MapCodec;
import java.util.Comparator;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.BlockUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.portal.PortalShape;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** A manually placed portal interior that retains vanilla Nether coordinate scaling. */
public final class ElderPortalBlock extends NetherPortalBlock {
    public static final MapCodec<NetherPortalBlock> CODEC = simpleCodec(ElderPortalBlock::new);
    private static final Logger LOGGER = LogUtils.getLogger();

    public ElderPortalBlock(Properties properties) {
        super(properties);
    }

    @Override
    public MapCodec<NetherPortalBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction.Axis axis = context.getHorizontalDirection().getClockWise().getAxis();
        return defaultBlockState().setValue(AXIS, axis);
    }

    /** Elder interiors are creative-placed and do not depend on frame validation. */
    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
                                     LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return state;
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return new ItemStack(ElderPortalBlocks.ELDER_PORTAL.get());
    }

    @Nullable
    @Override
    public DimensionTransition getPortalDestination(ServerLevel source, Entity entity, BlockPos entryPos) {
        if (source.dimension() == Level.NETHER && entity instanceof ServerPlayer player) {
            return PortalReturnRouting.returnToAnchorOrSpawn(source, player, entryPos);
        }

        ServerLevel destination = source.getServer().getLevel(source.dimension() == Level.NETHER ? Level.OVERWORLD : Level.NETHER);
        if (destination == null) return null;

        boolean destinationIsNether = destination.dimension() == Level.NETHER;
        WorldBorder border = destination.getWorldBorder();
        double scale = DimensionType.getTeleportationScale(source.dimensionType(), destination.dimensionType());
        // Elder Portals deliberately retain vanilla's absolute coordinate scaling.
        BlockPos target = border.clampToBounds(entity.getX() * scale, entity.getY(), entity.getZ() * scale);
        target = PolygonBorders.clampPortal(destination, target);
        DimensionTransition transition = getExitPortal(destination, entity, entryPos, target, destinationIsNether, border);
        if (transition != null && source.dimension() == Level.OVERWORLD && entity instanceof ServerPlayer player) {
            player.setData(NewHavenCoreAttachments.PLAYER_ELDER_PORTAL_ANCHOR, Optional.of(entryPos.asLong()));
            player.setData(NewHavenCoreAttachments.PLAYER_NORMAL_NETHER_TRIP, false);
        }
        return transition;
    }

    @Nullable
    private DimensionTransition getExitPortal(ServerLevel destination, Entity entity, BlockPos entryPos,
                                              BlockPos target, boolean destinationIsNether, WorldBorder border) {
        Optional<BlockPos> existing = findClosestElderPortal(destination, target, destinationIsNether, border);
        BlockUtil.FoundRectangle rectangle;
        DimensionTransition.PostDimensionTransition postTransition;

        if (existing.isPresent()) {
            BlockPos portalPos = existing.get();
            BlockState portalState = destination.getBlockState(portalPos);
            rectangle = BlockUtil.getLargestRectangleAround(
                    portalPos, portalState.getValue(BlockStateProperties.HORIZONTAL_AXIS), 21,
                    Direction.Axis.Y, 21, pos -> destination.getBlockState(pos) == portalState);
            postTransition = DimensionTransition.PLAY_PORTAL_SOUND.then(e -> e.placePortalTicket(portalPos));
        } else {
            Direction.Axis axis = entity.level().getBlockState(entryPos).getOptionalValue(AXIS).orElse(Direction.Axis.X);
            Optional<BlockUtil.FoundRectangle> created = destination.getPortalForcer().createPortal(target, axis);
            if (created.isEmpty()) {
                LOGGER.error("Unable to create an Elder Portal, likely target out of world border");
                return null;
            }
            rectangle = created.get();
            replaceInteriorWithElder(destination, rectangle, axis);
            postTransition = DimensionTransition.PLAY_PORTAL_SOUND.then(DimensionTransition.PLACE_PORTAL_TICKET);
        }

        return transitionFromExit(entity, entryPos, rectangle, destination, postTransition);
    }

    private static Optional<BlockPos> findClosestElderPortal(ServerLevel level, BlockPos target,
                                                             boolean destinationIsNether, WorldBorder border) {
        PoiManager pois = level.getPoiManager();
        int radius = destinationIsNether ? 16 : 128;
        pois.ensureLoadedAndValid(level, target, radius);
        return pois.getInSquare(holder -> holder.is(ElderPortalBlocks.ELDER_PORTAL_POI_KEY),
                        target, radius, PoiManager.Occupancy.ANY)
                .map(PoiRecord::getPos)
                .filter(border::isWithinBounds)
                .filter(pos -> level.getBlockState(pos).is(ElderPortalBlocks.ELDER_PORTAL.get()))
                .filter(pos -> PolygonBorders.portalInteriorFits(level, pos))
                .min(Comparator.<BlockPos>comparingDouble(pos -> pos.distSqr(target)).thenComparingInt(Vec3i::getY));
    }

    private static void replaceInteriorWithElder(ServerLevel level, BlockUtil.FoundRectangle rectangle, Direction.Axis axis) {
        BlockState elder = ElderPortalBlocks.ELDER_PORTAL.get().defaultBlockState().setValue(AXIS, axis);
        Direction across = Direction.get(Direction.AxisDirection.POSITIVE, axis);
        for (int x = 0; x < rectangle.axis1Size; x++) {
            for (int y = 0; y < rectangle.axis2Size; y++) {
                level.setBlock(rectangle.minCorner.relative(across, x).above(y), elder, 18);
            }
        }
    }

    static DimensionTransition transitionFromExit(Entity entity, BlockPos entryPos,
                                                  BlockUtil.FoundRectangle rectangle, ServerLevel destination,
                                                  DimensionTransition.PostDimensionTransition postTransition) {
        BlockState entryState = entity.level().getBlockState(entryPos);
        Direction.Axis entryAxis;
        Vec3 relativePosition;
        if (entryState.hasProperty(BlockStateProperties.HORIZONTAL_AXIS)) {
            entryAxis = entryState.getValue(BlockStateProperties.HORIZONTAL_AXIS);
            BlockUtil.FoundRectangle entryRectangle = BlockUtil.getLargestRectangleAround(
                    entryPos, entryAxis, 21, Direction.Axis.Y, 21,
                    pos -> entity.level().getBlockState(pos) == entryState);
            relativePosition = entity.getRelativePortalPosition(entryAxis, entryRectangle);
        } else {
            entryAxis = Direction.Axis.X;
            relativePosition = new Vec3(0.5, 0.0, 0.0);
        }
        return createTransition(destination, rectangle, entryAxis, relativePosition, entity, postTransition);
    }

    private static DimensionTransition createTransition(ServerLevel destination, BlockUtil.FoundRectangle rectangle,
                                                        Direction.Axis entryAxis, Vec3 offset, Entity entity,
                                                        DimensionTransition.PostDimensionTransition postTransition) {
        BlockPos corner = rectangle.minCorner;
        Direction.Axis exitAxis = destination.getBlockState(corner)
                .getOptionalValue(BlockStateProperties.HORIZONTAL_AXIS).orElse(Direction.Axis.X);
        double width = rectangle.axis1Size;
        double height = rectangle.axis2Size;
        EntityDimensions dimensions = entity.getDimensions(entity.getPose());
        int rotation = entryAxis == exitAxis ? 0 : 90;
        Vec3 speed = entryAxis == exitAxis ? entity.getDeltaMovement()
                : new Vec3(entity.getDeltaMovement().z, entity.getDeltaMovement().y, -entity.getDeltaMovement().x);
        double across = dimensions.width() / 2.0 + (width - dimensions.width()) * offset.x();
        double vertical = (height - dimensions.height()) * offset.y();
        double depth = 0.5 + offset.z();
        boolean xAxis = exitAxis == Direction.Axis.X;
        Vec3 exit = new Vec3(corner.getX() + (xAxis ? across : depth), corner.getY() + vertical,
                corner.getZ() + (xAxis ? depth : across));
        Vec3 collisionFree = PortalShape.findCollisionFreePosition(exit, destination, entity, dimensions);
        Optional<Vec3> landing = SafePortalLanding.find(destination, entity, collisionFree);
        if (landing.isEmpty()) return null;
        Vec3 safeExit = landing.get();
        return new DimensionTransition(destination, safeExit, speed, entity.getYRot() + rotation,
                entity.getXRot(), postTransition);
    }
}
