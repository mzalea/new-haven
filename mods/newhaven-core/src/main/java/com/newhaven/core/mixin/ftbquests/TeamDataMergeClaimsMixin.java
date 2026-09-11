package com.newhaven.core.mixin.ftbquests;

import dev.ftb.mods.ftbquests.quest.TeamData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * FTB Quests 2101.1.27: {@code TeamData.mergeClaimedRewards} copies claim entries from the
 * source TeamData but never calls {@code markDirty} on the destination, so
 * {@code saveIfChanged} silently skips writing the updated state. A player who claims a
 * one-time reward while in a party then leaves would lose the claimed flag across restarts.
 * This tail-inject calls {@code markDirty} on every team-leave merge so the personal data
 * is always scheduled for persistence after the copy. The cost of an extra write when no
 * new claims are present is negligible and safe.
 */
@Mixin(value = TeamData.class, remap = false)
public abstract class TeamDataMergeClaimsMixin {

    @Shadow public abstract void markDirty();

    @Inject(method = "mergeClaimedRewards", require = 1, at = @At("TAIL"))
    private void newhaven_core$markDirtyAfterClaimsMerge(TeamData from, CallbackInfo ci) {
        markDirty();
    }
}
