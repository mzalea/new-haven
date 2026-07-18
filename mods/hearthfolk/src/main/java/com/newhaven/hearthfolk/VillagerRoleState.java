package com.newhaven.hearthfolk;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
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
 *
 * <p>Resident identity (residents design §1/§3): {@code residentId} +
 * {@code generation} tie this entity to its roster entry in the village
 * SavedData — the roster is authoritative, the attachment is the entity's
 * claim to a part. A copy whose generation is behind the roster's is a stale
 * duplicate (boated away, already recast) and is stripped to ambient on join.
 * {@code released} marks a villager the stolen-villager rule dropped from the
 * roster: he keeps his frozen trade offers but never re-enrolls.
 */
public record VillagerRoleState(Optional<ResourceLocation> role,
                                int roleVersion,
                                Optional<BlockPos> claimedStand,
                                Optional<UUID> residentId,
                                int generation,
                                boolean released) {

    public static final VillagerRoleState DEFAULT = new VillagerRoleState(
            Optional.empty(), 0, Optional.empty(), Optional.empty(), 0, false);

    public static final Codec<VillagerRoleState> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.optionalFieldOf("role").forGetter(VillagerRoleState::role),
            Codec.INT.optionalFieldOf("role_version", 0).forGetter(VillagerRoleState::roleVersion),
            BlockPos.CODEC.optionalFieldOf("claimed_stand").forGetter(VillagerRoleState::claimedStand),
            UUIDUtil.CODEC.optionalFieldOf("resident_id").forGetter(VillagerRoleState::residentId),
            Codec.INT.optionalFieldOf("generation", 0).forGetter(VillagerRoleState::generation),
            Codec.BOOL.optionalFieldOf("released", false).forGetter(VillagerRoleState::released)
    ).apply(i, VillagerRoleState::new));

    /** True if the given role at the given version is already installed. */
    public boolean isInstalled(ResourceLocation roleId, int version) {
        return role.map(r -> r.equals(roleId)).orElse(false) && roleVersion >= version;
    }

    public VillagerRoleState withRole(ResourceLocation roleId, int version) {
        return new VillagerRoleState(Optional.of(roleId), version, claimedStand,
                residentId, generation, released);
    }

    /** Bind this entity to its roster entry (residents design §1). */
    public VillagerRoleState withResident(UUID id, int generation) {
        return new VillagerRoleState(role, roleVersion, claimedStand,
                Optional.of(id), generation, released);
    }

    /**
     * Strip to released ambient (design §3): role and resident identity gone,
     * {@code released} latched so the installer never re-enrolls this entity.
     * Trade offers live on the entity and simply stop being rebuilt — frozen.
     */
    public VillagerRoleState strippedReleased() {
        return new VillagerRoleState(Optional.empty(), 0, claimedStand,
                Optional.empty(), 0, true);
    }

    public VillagerRoleState withClaim(BlockPos stand) {
        return new VillagerRoleState(role, roleVersion, Optional.of(stand),
                residentId, generation, released);
    }

    public VillagerRoleState withoutClaim() {
        return new VillagerRoleState(role, roleVersion, Optional.empty(),
                residentId, generation, released);
    }

    public boolean hasClaim() {
        return claimedStand.isPresent();
    }
}
