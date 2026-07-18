package com.newhaven.hearthfolk.village;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

/**
 * A villager's ownership of one shop stand (spec §3.1). Stored in the
 * {@link VillageRegistry} alongside the per-villager attachment claim so the
 * village can find the stand for a role even before the villager is loaded
 * (adoption on death, wake reconciliation).
 */
public record ShopClaim(BlockPos stand, UUID owner, ResourceLocation role) {

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("stand", stand.asLong());
        tag.putUUID("owner", owner);
        tag.putString("role", role.toString());
        return tag;
    }

    public static ShopClaim load(CompoundTag tag) {
        return new ShopClaim(
                BlockPos.of(tag.getLong("stand")),
                tag.getUUID("owner"),
                ResourceLocation.parse(tag.getString("role")));
    }
}
