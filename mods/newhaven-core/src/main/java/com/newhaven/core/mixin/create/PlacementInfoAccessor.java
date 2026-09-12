package com.newhaven.core.mixin.create;

import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackPlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = TrackPlacement.PlacementInfo.class, remap = false)
public interface PlacementInfoAccessor {
    @Accessor("curve") BezierConnection newhaven$curve();
    @Accessor("pos1") BlockPos newhaven$pos1();
    @Accessor("pos2") BlockPos newhaven$pos2();
    @Accessor("axis1") Vec3 newhaven$axis1();
    @Accessor("axis2") Vec3 newhaven$axis2();
    @Accessor("end1Extent") int newhaven$extent1();
    @Accessor("end2Extent") int newhaven$extent2();
    @Accessor("valid") boolean newhaven$valid();
    @Accessor("valid") void newhaven$valid(boolean valid);
}
