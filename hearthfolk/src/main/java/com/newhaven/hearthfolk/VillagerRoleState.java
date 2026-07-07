package com.newhaven.hearthfolk;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/**
 * Immutable per-villager Hearthfolk state, stored as a data attachment on the
 * Villager (server-authoritative; survives save/load and applies to villagers
 * that existed before the mod was installed).
 *
 * <p>This is the {@code hearthfolk:installed} flag from spec §3.2. {@code role}
 * present means the role chassis has been layered onto the brain at
 * {@code roleVersion}; a bump in the role's version triggers a reinstall on
 * next join. {@code claimedStand} belongs to the parked shop-stand chassis
 * (Farmer's Market branch, spec §6) — carried for forward compatibility, never
 * set in v1.
 */
public record VillagerRoleState(Optional<ResourceLocation> role,
                                int roleVersion,
                                Optional<BlockPos> claimedStand) {

    public static final VillagerRoleState DEFAULT =
            new VillagerRoleState(Optional.empty(), 0, Optional.empty());

    public static final Codec<VillagerRoleState> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.optionalFieldOf("role").forGetter(VillagerRoleState::role),
            Codec.INT.optionalFieldOf("role_version", 0).forGetter(VillagerRoleState::roleVersion),
            BlockPos.CODEC.optionalFieldOf("claimed_stand").forGetter(VillagerRoleState::claimedStand)
    ).apply(i, VillagerRoleState::new));

    /** True if the given role at the given version is already installed. */
    public boolean isInstalled(ResourceLocation roleId, int version) {
        return role.map(r -> r.equals(roleId)).orElse(false) && roleVersion >= version;
    }

    public VillagerRoleState withRole(ResourceLocation roleId, int version) {
        return new VillagerRoleState(Optional.of(roleId), version, claimedStand);
    }

    public VillagerRoleState withClaim(BlockPos stand) {
        return new VillagerRoleState(role, roleVersion, Optional.of(stand));
    }

    public VillagerRoleState withoutClaim() {
        return new VillagerRoleState(role, roleVersion, Optional.empty());
    }

    public boolean hasClaim() {
        return claimedStand.isPresent();
    }
}
