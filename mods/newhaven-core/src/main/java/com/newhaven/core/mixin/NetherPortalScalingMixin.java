package com.newhaven.core.mixin;

import com.newhaven.core.PortalReturnRouting;
import com.newhaven.core.SafePortalLanding;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.block.NetherPortalBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.newhaven.core.PolygonBorders;
import com.newhaven.core.NewHavenCoreAttachments;
import com.newhaven.core.NewHavenCoreConfig;
import com.newhaven.core.PortalCoordinates;
import java.util.Optional;

/** Reverses vanilla coordinate scaling for ordinary Nether portal blocks. */
@Mixin(NetherPortalBlock.class)
public abstract class NetherPortalScalingMixin {
    @Inject(method = "getPortalDestination", at = @At("HEAD"), cancellable = true)
    private void newhaven$returnPlayersToElderAnchor(ServerLevel level, Entity entity, BlockPos entryPos,
                                                     CallbackInfoReturnable<DimensionTransition> callback) {
        if (!(entity instanceof ServerPlayer player)) return;
        if (level.dimension() == Level.NETHER
                && !player.getData(NewHavenCoreAttachments.PLAYER_NORMAL_NETHER_TRIP)) {
            // Elder trip, or a player who was already in the Nether when this feature appeared.
            callback.setReturnValue(PortalReturnRouting.returnToAnchorOrSpawn(level, player, entryPos));
        }
    }

    @Inject(method = "getPortalDestination", at = @At("RETURN"), cancellable = true)
    private void newhaven$validateExit(ServerLevel source, Entity entity, BlockPos entryPos,
                                       CallbackInfoReturnable<DimensionTransition> callback) {
        DimensionTransition transition = callback.getReturnValue();
        if (transition == null) return;
        // Apply to ordinary exits too: vanilla collision adjustment can cross a polygon edge.
        var landing = SafePortalLanding.find(transition.newLevel(), entity, transition.pos());
        if (landing.isEmpty()) {
            callback.setReturnValue(null);
            return;
        }
        if (!landing.get().equals(transition.pos())) {
            callback.setReturnValue(new DimensionTransition(transition.newLevel(), landing.get(), Vec3.ZERO,
                    transition.yRot(), transition.xRot(), transition.postDimensionTransition()));
        }
        if (source.dimension() == Level.OVERWORLD && entity instanceof ServerPlayer player) {
            player.setData(NewHavenCoreAttachments.PLAYER_NORMAL_NETHER_TRIP, true);
            player.setData(NewHavenCoreAttachments.PLAYER_ELDER_PORTAL_ANCHOR, Optional.empty());
        }
    }

    @Redirect(
            method = "getPortalDestination",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/dimension/DimensionType;getTeleportationScale(Lnet/minecraft/world/level/dimension/DimensionType;Lnet/minecraft/world/level/dimension/DimensionType;)D")
    )
    private double newhaven$reversePortalScale(DimensionType source, DimensionType destination) {
        return 1.0 / DimensionType.getTeleportationScale(source, destination);
    }

    @Redirect(
            method = "getPortalDestination",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/border/WorldBorder;clampToBounds(DDD)Lnet/minecraft/core/BlockPos;")
    )
    private BlockPos newhaven$clampToPolygon(WorldBorder border, double x, double y, double z,
                                             ServerLevel source, Entity entity, BlockPos entryPos) {
        ServerLevel destination = source.getServer().getLevel(
                source.dimension() == Level.NETHER ? Level.OVERWORLD : Level.NETHER);
        if (destination == null) return border.clampToBounds(x, y, z);
        double scale = 1.0 / DimensionType.getTeleportationScale(
                source.dimensionType(), destination.dimensionType());
        double overworldOriginX = NewHavenCoreConfig.PORTAL_ORIGIN_X.get();
        double overworldOriginZ = NewHavenCoreConfig.PORTAL_ORIGIN_Z.get();
        double netherOriginX = overworldOriginX / 8.0;
        double netherOriginZ = overworldOriginZ / 8.0;
        boolean leavingOverworld = source.dimension() == Level.OVERWORLD;
        double targetX = PortalCoordinates.scale(entity.getX(),
                leavingOverworld ? overworldOriginX : netherOriginX,
                leavingOverworld ? netherOriginX : overworldOriginX, scale);
        double targetZ = PortalCoordinates.scale(entity.getZ(),
                leavingOverworld ? overworldOriginZ : netherOriginZ,
                leavingOverworld ? netherOriginZ : overworldOriginZ, scale);
        BlockPos vanillaClamped = border.clampToBounds(targetX, y, targetZ);
        return PolygonBorders.clampPortal(destination, vanillaClamped);
    }
}
