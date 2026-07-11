package com.newhaven.hearthfolk.resident;

import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.VillagerRoleState;
import com.newhaven.hearthfolk.brain.BrainAuthority;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;

/**
 * The dawn/wake census (residents design §3): the synchronization pass that
 * makes the roster true again. Events are the fast path; this is the truth.
 * For each rostered resident it resolves the current entity and applies the
 * {@link CensusRules} decision:
 *
 * <ul>
 *   <li><b>Heal</b> — re-assert profession (this IS the profession lock), role
 *       state, and bed/job claims; reset the absent streak.</li>
 *   <li><b>Respawn</b> — fresh entity at the bed (else village center),
 *       reinstall the role, re-claim bed and job site, bump generation.</li>
 *   <li><b>Wait</b> — zombified with the zombie still around; the cure
 *       reinstalls.</li>
 *   <li><b>Count absent / release</b> — the stolen-villager rule: far or
 *       unloaded counts a streak; at the threshold the entity is released
 *       (role stripped, offers frozen as-is) and a replacement is recast.</li>
 * </ul>
 *
 * <p>Villagers drop nothing farmable, so a respawn duplicates nothing — a dead
 * resident's production was honestly zero until this pass replaced him.
 */
public final class ResidentCensus {

    private ResidentCensus() {}

    /**
     * Run one census over a village. Returns the number of corrective actions
     * taken (0 = the roster already matched the world). Marks the registry
     * dirty itself when anything changed.
     */
    public static int run(ServerLevel level, Village village) {
        int actions = 0;
        for (Resident resident : village.roster().all()) {
            if (censusOne(level, village, resident)) {
                actions++;
            }
        }
        if (actions > 0) {
            VillageRegistry.get(level).setDirty();
        }
        return actions;
    }

    private static boolean censusOne(ServerLevel level, Village village, Resident resident) {
        Entity entity = level.getEntity(resident.entityUuid());
        Villager villager = entity instanceof Villager v && v.isAlive() ? v : null;
        boolean zombiePresent = entity instanceof ZombieVillager z && z.isAlive();

        CensusRules.Presence presence;
        if (villager != null) {
            presence = CensusRules.beyondReleaseDistance(horizontalDistSq(villager, village))
                    ? CensusRules.Presence.PRESENT_FAR
                    : CensusRules.Presence.PRESENT_NEAR;
        } else if (zombiePresent) {
            presence = CensusRules.Presence.PRESENT_NEAR; // the zombie holds the part
        } else {
            presence = CensusRules.Presence.MISSING;
        }

        CensusRules.Decision decision = CensusRules.decide(
                resident.deceased(), resident.zombified(), presence, resident.absentStreak());
        return switch (decision) {
            case HEAL -> heal(level, village, resident, villager);
            case RESPAWN -> respawn(level, village, resident);
            case WAIT_FOR_CURE -> false;
            case COUNT_ABSENT -> {
                village.roster().put(resident.withAbsentStreak(resident.absentStreak() + 1));
                yield true;
            }
            case RELEASE -> {
                release(level, resident, villager);
                yield respawn(level, village, resident);
            }
        };
    }

    // --- heal ----------------------------------------------------------------

    /**
     * Present and near: heal drift toward the roster. The entity's live claims
     * win when it has them (vanilla may have legitimately re-acquired after a
     * broken bed); the roster's claim is re-asserted when the entity lost its
     * memory (§3 fallback: vanilla re-acquires lazily, this touch-up corrects).
     */
    private static boolean heal(ServerLevel level, Village village,
                                Resident resident, Villager villager) {
        boolean changed = false;
        Resident updated = resident;

        // Profession lock: vanilla strips a profession when the job-site POI
        // drops out; the census puts it back. The brain must be rebuilt to
        // match — setVillagerData alone leaves the old profession's brain
        // packages running, and a NONE-built ValidateNearbyPoi erases any
        // job-site claim we re-assert (live-verified failure mode).
        if (!RoleInstaller.professionKey(villager).equals(resident.professionId())) {
            VillagerProfession profession =
                    BuiltInRegistries.VILLAGER_PROFESSION.get(resident.professionId());
            if (profession != null) {
                villager.setVillagerData(villager.getVillagerData().setProfession(profession));
                villager.refreshBrain(level);
                changed = true;
            }
        }

        // Role state + follow range, idempotent (§1: RoleInstaller is the hook).
        RoleInstaller.install(level, villager);

        Optional<BlockPos> healedBed = syncClaim(level, villager,
                MemoryModuleType.HOME, resident.bedPos());
        if (healedBed.isPresent() && !healedBed.equals(resident.bedPos())) {
            updated = updated.withBed(healedBed.get());
            changed = true;
        }
        Optional<BlockPos> healedJob = syncClaim(level, villager,
                MemoryModuleType.JOB_SITE, resident.jobSitePos());
        if (healedJob.isPresent() && !healedJob.equals(resident.jobSitePos())) {
            updated = updated.withJobSite(healedJob.get());
            changed = true;
        }

        if (updated.absentStreak() > 0) {
            updated = updated.withAbsentStreak(0);
            changed = true;
        }
        if (changed) {
            village.roster().put(updated);
        }
        return changed;
    }

    /**
     * One claim, both directions: the entity's live memory is adopted into the
     * roster when present; otherwise the roster's position is re-asserted onto
     * the brain (plus a best-effort POI ticket). Returns the position the
     * roster should now carry.
     */
    private static Optional<BlockPos> syncClaim(ServerLevel level, Villager villager,
                                                MemoryModuleType<GlobalPos> memory,
                                                Optional<BlockPos> rostered) {
        Optional<BlockPos> live = villager.getBrain().getMemory(memory)
                .map(GlobalPos::pos).map(BlockPos::immutable);
        if (live.isPresent()) {
            return live;
        }
        rostered.ifPresent(pos -> claim(level, villager, memory, pos));
        return rostered;
    }

    // --- respawn ---------------------------------------------------------------

    /**
     * Recast the role onto a fresh entity at the bed (else village center):
     * same profession, role reinstalled, bed and job site re-claimed, roster
     * UUID updated, generation bumped. The roster entry is updated <em>before</em>
     * the entity joins the level so the join-time installer binds it to this
     * entry instead of enrolling a duplicate.
     */
    private static boolean respawn(ServerLevel level, Village village, Resident resident) {
        Villager fresh = EntityType.VILLAGER.create(level);
        if (fresh == null) {
            return false;
        }
        BlockPos at = resident.bedPos().map(BlockPos::above).orElse(village.center());
        fresh.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5,
                level.getRandom().nextFloat() * 360f, 0f);

        VillagerProfession profession =
                BuiltInRegistries.VILLAGER_PROFESSION.get(resident.professionId());
        if (profession != null) {
            fresh.setVillagerData(fresh.getVillagerData().setProfession(profession));
        }
        // Appearance carry-over: the recast wears the enrolled biome-type skin
        // (else the biome here decides, matching vanilla spawns).
        VillagerType appearance = resident.appearanceType()
                .map(BuiltInRegistries.VILLAGER_TYPE::get)
                .orElseGet(() -> VillagerType.byBiome(level.getBiome(at)));
        if (appearance != null) {
            fresh.setVillagerData(fresh.getVillagerData().setType(appearance));
        }

        Resident recast = resident.respawned(fresh.getUUID());
        village.roster().put(recast);
        fresh.setData(HearthfolkAttachments.ROLE_STATE, VillagerRoleState.DEFAULT
                .withResident(recast.residentId(), recast.generation()));

        if (!level.addFreshEntity(fresh)) {
            // Could not place the entity — put the entry back; next census retries.
            village.roster().put(resident);
            return false;
        }
        RoleInstaller.install(level, fresh); // idempotent; covers paths without a join event
        // Rebuild the brain for the profession set above: EntityType.create built
        // it for NONE, whose ValidateNearbyPoi would erase the job-site claim.
        fresh.refreshBrain(level);
        // That refresh wiped the schedule the install applied — put it back.
        BrainAuthority.ensure(level, fresh);
        recast.bedPos().ifPresent(pos -> claim(level, fresh, MemoryModuleType.HOME, pos));
        recast.jobSitePos().ifPresent(pos -> claim(level, fresh, MemoryModuleType.JOB_SITE, pos));
        return true;
    }

    // --- release ---------------------------------------------------------------

    /**
     * The stolen-villager rule (§3): stop tracking the hauled-away entity. If
     * it is loaded, strip its role now — its trade offers stay on the entity,
     * frozen as-is, so the player who hauled him home keeps a working trader.
     * If unloaded, the stale-generation guard strips it whenever it chunk-loads.
     */
    private static void release(ServerLevel level, Resident resident, Villager villager) {
        if (villager != null) {
            villager.setData(HearthfolkAttachments.ROLE_STATE,
                    villager.getData(HearthfolkAttachments.ROLE_STATE).strippedReleased());
        }
    }

    // --- helpers ---------------------------------------------------------------

    /**
     * Set a brain claim and take the POI ticket, best effort: if the ticket is
     * already held or the POI is gone, vanilla re-acquires lazily and the next
     * census touch-up corrects (design's verified fallback).
     */
    static void claim(ServerLevel level, Villager villager,
                      MemoryModuleType<GlobalPos> memory, BlockPos pos) {
        villager.getBrain().setMemory(memory, GlobalPos.of(level.dimension(), pos));
        level.getPoiManager().take(
                type -> true,
                (type, poiPos) -> poiPos.equals(pos),
                pos, 1);
    }

    private static long horizontalDistSq(Villager villager, Village village) {
        long dx = villager.blockPosition().getX() - village.center().getX();
        long dz = villager.blockPosition().getZ() - village.center().getZ();
        return dx * dx + dz * dz;
    }

    /** For the debug command's readout. */
    public static String describe(Resident r) {
        return String.format("%s gen%d %s%s%s bed=%s job=%s streak=%d entity=%s",
                r.roleId().getPath(), r.generation(), r.professionId().getPath(),
                r.deceased() ? " DECEASED(" + r.deathCause().orElse("?") + ")" : "",
                r.zombified() ? " ZOMBIFIED" : "",
                r.bedPos().map(BlockPos::toShortString).orElse("-"),
                r.jobSitePos().map(BlockPos::toShortString).orElse("-"),
                r.absentStreak(), r.entityUuid());
    }
}
