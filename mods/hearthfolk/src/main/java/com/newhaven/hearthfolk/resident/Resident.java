package com.newhaven.hearthfolk.resident;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

/**
 * One rostered working-role villager (residents design §1): the persistent
 * identity a village keeps for a named cast member, independent of any one
 * entity. The entity is disposable — {@code entityUuid} points at whoever
 * currently plays the part and {@code generation} counts recastings, so a
 * stale copy of a replaced villager can be recognized and stripped to ambient
 * (design §3). Roles, claims, and stores live here and in the village, never
 * on the entity, so nothing duplicates.
 *
 * <p>{@code appearanceType} is the villager's biome-type skin, captured at
 * enrollment so a recast entity looks like the same person (empty on entries
 * saved before the field existed; respawn then falls back to the biome).
 *
 * <p>Immutable; the roster swaps entries wholesale. {@code deceased} is the
 * event fast path's mark ({@code LivingDeathEvent}), {@code zombified} tracks
 * a conversion in flight (cure reinstalls; census waits), and
 * {@code absentStreak} counts consecutive censuses the resident was missing
 * or beyond the release distance — the stolen-villager rule (§3).
 */
public record Resident(UUID residentId,
                       UUID entityUuid,
                       int generation,
                       ResourceLocation professionId,
                       Optional<ResourceLocation> appearanceType,
                       ResourceLocation roleId,
                       int roleVersion,
                       Optional<BlockPos> bedPos,
                       Optional<BlockPos> jobSitePos,
                       boolean deceased,
                       Optional<String> deathCause,
                       boolean zombified,
                       int absentStreak) {

    /** A freshly enrolled resident: first generation, alive, present. */
    public static Resident enroll(UUID residentId, UUID entityUuid,
                                  ResourceLocation professionId,
                                  Optional<ResourceLocation> appearanceType,
                                  ResourceLocation roleId, int roleVersion,
                                  Optional<BlockPos> bedPos, Optional<BlockPos> jobSitePos) {
        return new Resident(residentId, entityUuid, 1, professionId, appearanceType, roleId, roleVersion,
                bedPos, jobSitePos, false, Optional.empty(), false, 0);
    }

    /** The role was recast onto a fresh entity: new UUID, next generation, clean slate. */
    public Resident respawned(UUID newEntityUuid) {
        return new Resident(residentId, newEntityUuid, generation + 1, professionId, appearanceType,
                roleId, roleVersion, bedPos, jobSitePos, false, Optional.empty(), false, 0);
    }

    /** Event fast path: the current entity died; the census respawns at dawn. */
    public Resident markDeceased(String cause) {
        return new Resident(residentId, entityUuid, generation, professionId, appearanceType, roleId,
                roleVersion, bedPos, jobSitePos, true, Optional.of(cause), false, absentStreak);
    }

    /** Zombified in place: track the converted entity and wait for a cure. */
    public Resident markZombified(UUID zombieUuid) {
        return new Resident(residentId, zombieUuid, generation, professionId, appearanceType, roleId,
                roleVersion, bedPos, jobSitePos, false, Optional.empty(), true, absentStreak);
    }

    /** Cured: the same resident, now played by the post-cure entity. */
    public Resident cured(UUID villagerUuid) {
        return new Resident(residentId, villagerUuid, generation, professionId, appearanceType, roleId,
                roleVersion, bedPos, jobSitePos, false, Optional.empty(), false, absentStreak);
    }

    /** A relinked entity UUID with everything else untouched. */
    public Resident withEntityUuid(UUID newEntityUuid) {
        return new Resident(residentId, newEntityUuid, generation, professionId, appearanceType, roleId,
                roleVersion, bedPos, jobSitePos, deceased, deathCause, zombified, absentStreak);
    }

    public Resident withAbsentStreak(int streak) {
        return new Resident(residentId, entityUuid, generation, professionId, appearanceType, roleId,
                roleVersion, bedPos, jobSitePos, deceased, deathCause, zombified, streak);
    }

    public Resident withBed(BlockPos bed) {
        return new Resident(residentId, entityUuid, generation, professionId, appearanceType, roleId,
                roleVersion, Optional.of(bed.immutable()), jobSitePos, deceased, deathCause,
                zombified, absentStreak);
    }

    public Resident withJobSite(BlockPos jobSite) {
        return new Resident(residentId, entityUuid, generation, professionId, appearanceType, roleId,
                roleVersion, bedPos, Optional.of(jobSite.immutable()), deceased, deathCause,
                zombified, absentStreak);
    }

    // --- persistence -------------------------------------------------------

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("residentId", residentId);
        tag.putUUID("entityUuid", entityUuid);
        tag.putInt("generation", generation);
        tag.putString("profession", professionId.toString());
        appearanceType.ifPresent(t -> tag.putString("appearance", t.toString()));
        tag.putString("role", roleId.toString());
        tag.putInt("roleVersion", roleVersion);
        bedPos.ifPresent(p -> tag.putLong("bed", p.asLong()));
        jobSitePos.ifPresent(p -> tag.putLong("jobSite", p.asLong()));
        tag.putBoolean("deceased", deceased);
        deathCause.ifPresent(c -> tag.putString("deathCause", c));
        tag.putBoolean("zombified", zombified);
        tag.putInt("absentStreak", absentStreak);
        return tag;
    }

    public static Resident load(CompoundTag tag) {
        return new Resident(
                tag.getUUID("residentId"),
                tag.getUUID("entityUuid"),
                tag.getInt("generation"),
                ResourceLocation.parse(tag.getString("profession")),
                tag.contains("appearance")
                        ? Optional.of(ResourceLocation.parse(tag.getString("appearance")))
                        : Optional.empty(),
                ResourceLocation.parse(tag.getString("role")),
                tag.getInt("roleVersion"),
                tag.contains("bed") ? Optional.of(BlockPos.of(tag.getLong("bed")))
                        : Optional.empty(),
                tag.contains("jobSite") ? Optional.of(BlockPos.of(tag.getLong("jobSite")))
                        : Optional.empty(),
                tag.getBoolean("deceased"),
                tag.contains("deathCause") ? Optional.of(tag.getString("deathCause"))
                        : Optional.empty(),
                tag.getBoolean("zombified"),
                tag.getInt("absentStreak"));
    }
}
