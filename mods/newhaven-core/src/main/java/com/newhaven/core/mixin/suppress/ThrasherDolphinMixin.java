package com.newhaven.core.mixin.suppress;

import com.newhaven.core.ThrasherDolphinAccess;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

/** Method verified in Upgrade Aquatic 7.0.1. No UA classes are linked when it is absent. */
@Pseudo
@Mixin(targets = "com.teamabnormals.upgrade_aquatic.common.entity.monster.Thrasher", remap = false)
public abstract class ThrasherDolphinMixin implements ThrasherDolphinAccess {
    @Shadow(remap = false)
    public abstract void setPossibleDetectionPoint(Optional<BlockPos> point);

    @Override
    public void newhaven_core$clearDetectionPoint() {
        setPossibleDetectionPoint(Optional.empty());
    }
}
