package com.newhaven.core.mixin.xaero;

import com.newhaven.core.WaypointCreatedPayload;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.waypoint.WaypointPurpose;

import java.util.ArrayList;

/** Xaero 26.4.2 Confirm: observe new permanent waypoints only after insertion into their set. */
@Pseudo // Xaero is optional; never resolve this target on a client without it.
@Mixin(targets = "xaero.common.gui.GuiAddWaypoint", remap = false)
public abstract class GuiAddWaypointMixin {
    @Shadow private boolean adding;
    @Shadow private ArrayList<Waypoint> waypointsEdited;
    @Unique private int newhaven_core$beforeConfirm;

    @Inject(method = "lambda$init$5", at = @At("HEAD"), require = 1)
    private void newhaven_core$beforeConfirm(CallbackInfo ci) {
        newhaven_core$beforeConfirm = waypointsEdited.size();
    }

    // This call follows both addAll branches. Imports/edits already have entries at HEAD;
    // loading, rendering, quick temporary waypoints and bird detections never use this callback.
    @Inject(method = "lambda$init$5", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lxaero/hud/minimap/world/io/MinimapWorldManagerIO;saveWorld(Lxaero/hud/minimap/world/MinimapWorld;)V"),
            require = 1)
    private void newhaven_core$created(CallbackInfo ci) {
        if (!adding || newhaven_core$beforeConfirm != 0 || waypointsEdited.isEmpty()) return;
        boolean created = waypointsEdited.stream().anyMatch(waypoint ->
                !waypoint.isTemporary() && !waypoint.isThirdParty()
                        && waypoint.getPurpose() == WaypointPurpose.NORMAL);
        var connection = Minecraft.getInstance().getConnection();
        if (created && connection != null && connection.hasChannel(WaypointCreatedPayload.TYPE)) {
            PacketDistributor.sendToServer(WaypointCreatedPayload.INSTANCE);
        }
    }
}
