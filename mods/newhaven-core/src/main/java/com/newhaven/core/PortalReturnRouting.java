package com.newhaven.core;

import java.util.Optional;
import net.minecraft.BlockUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;

/** Player-specific return routing from the Nether to an Overworld Elder Portal. */
public final class PortalReturnRouting {
    private PortalReturnRouting() {
    }

    public static DimensionTransition returnToAnchorOrSpawn(ServerLevel source, ServerPlayer player, BlockPos entryPos) {
        ServerLevel overworld = source.getServer().getLevel(Level.OVERWORLD);
        if (overworld == null) return null;

        Optional<Long> stored = player.getData(NewHavenCoreAttachments.PLAYER_ELDER_PORTAL_ANCHOR);
        if (stored.isPresent()) {
            BlockPos anchor = BlockPos.of(stored.get());
            BlockState state = overworld.getBlockState(anchor);
            if (state.is(ElderPortalBlocks.ELDER_PORTAL.get())
                    && PolygonBorders.portalInteriorFits(overworld, anchor)
                    && overworld.getWorldBorder().isWithinBounds(anchor)) {
                Direction.Axis axis = state.getValue(BlockStateProperties.HORIZONTAL_AXIS);
                BlockUtil.FoundRectangle rectangle = BlockUtil.getLargestRectangleAround(
                        anchor, axis, 21, Direction.Axis.Y, 21,
                        pos -> overworld.getBlockState(pos) == state);
                return ElderPortalBlock.transitionFromExit(player, entryPos, rectangle, overworld,
                        DimensionTransition.PLAY_PORTAL_SOUND.then(entity -> entity.placePortalTicket(anchor)));
            }

            // A removed or invalid anchor must not keep sending the player toward stale coordinates.
            player.setData(NewHavenCoreAttachments.PLAYER_ELDER_PORTAL_ANCHOR, Optional.empty());
        }

        BlockPos spawn = overworld.getSharedSpawnPos();
        Optional<Vec3> landing = SafePortalLanding.find(overworld, player, Vec3.atBottomCenterOf(spawn));
        if (landing.isEmpty()) return null;
        Vec3 destination = landing.get();
        return new DimensionTransition(overworld, destination, Vec3.ZERO, player.getYRot(), player.getXRot(),
                DimensionTransition.PLAY_PORTAL_SOUND.then(DimensionTransition.PLACE_PORTAL_TICKET));
    }
}
