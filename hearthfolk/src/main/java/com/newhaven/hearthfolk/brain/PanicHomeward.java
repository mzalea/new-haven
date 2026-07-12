package com.newhaven.hearthfolk.brain;

import com.google.common.collect.ImmutableMap;
import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.VillagerRoleState;
import com.newhaven.hearthfolk.village.Village;
import com.newhaven.hearthfolk.village.VillageRegistry;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;

/**
 * The resident panic override (residents design Lane C): a panicking resident
 * runs <em>home</em> — bed, else meeting point, else village center
 * (environment-contract chain) — instead of vanilla's random sprint away from
 * the threat, which is how villagers end up in the sea.
 *
 * <p>Added to {@code Activity.PANIC} at priority 0 — ahead of vanilla's
 * priority-1 {@code SetWalkTargetAwayFrom} pair and priority-3
 * {@code VillageBoundRandomStroll}, all of which register with
 * {@code hasTarget=false} / an absent {@code WALK_TARGET} gate, so they decline
 * whenever a target is already present ({@code Brain} starts behaviors in
 * ascending priority order, so this one is offered first). Rather than gate its
 * own entry on the target being absent, this behavior enters on the target
 * merely being {@code REGISTERED} and <em>owns</em> the walk target for the
 * panic's duration: it re-points a drifted or erased {@code WALK_TARGET} back
 * home every running tick, so the away-setters and the stroll never find the
 * absent gap they need to fire. Vanilla's {@code VillagerCalmDown} still ends
 * the panic, and once the resident is standing at the destination this behavior
 * stands down, so a threat that chased him all the way home hands local dodging
 * back to vanilla rather than pinning him in place.
 *
 * <p>Clean skip (§1b): a resident with no bed claim, no meeting point, and no
 * resolvable village record panics pure vanilla — never an error.
 */
public final class PanicHomeward extends Behavior<Villager> {

    /** Vanilla panic pace: the 0.5 villager speed modifier × its 1.5 panic factor. */
    static final float FLEE_SPEED = 0.75f;
    /** Stop pathing this close to the destination block. */
    static final int CLOSE_ENOUGH = 1;
    /** Within this of home the override stands down (local dodging is vanilla's). */
    static final int ARRIVED_DIST_SQ = 3 * 3;
    /** Long enough to hold the target across any survivable panic. */
    private static final int MAX_DURATION = 1200;

    public PanicHomeward() {
        // REGISTERED, not VALUE_ABSENT: this behavior owns the walk target for
        // the whole panic and re-points it every tick, so entry must succeed
        // even while a target is already present (see class doc).
        super(ImmutableMap.of(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED),
                MAX_DURATION);
    }

    @Override
    protected boolean checkExtraStartConditions(ServerLevel level, Villager villager) {
        return destination(level, villager)
                .filter(pos -> villager.blockPosition().distSqr(pos) > ARRIVED_DIST_SQ)
                .isPresent();
    }

    @Override
    protected void start(ServerLevel level, Villager villager, long gameTime) {
        destination(level, villager).ifPresent(pos -> {
            villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET,
                    new WalkTarget(pos, FLEE_SPEED, CLOSE_ENOUGH));
            villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET,
                    new BlockPosTracker(pos));
        });
    }

    @Override
    protected boolean canStillUse(ServerLevel level, Villager villager, long gameTime) {
        // Keep steering until home is reached or stops resolving; tick()
        // re-points anything that erased or replaced the walk target.
        return checkExtraStartConditions(level, villager);
    }

    @Override
    protected void tick(ServerLevel level, Villager villager, long gameTime) {
        destination(level, villager).ifPresent(pos -> {
            boolean pointedHome = villager.getBrain()
                    .getMemory(MemoryModuleType.WALK_TARGET)
                    .map(walk -> walk.getTarget().currentBlockPosition().equals(pos))
                    .orElse(false);
            if (!pointedHome) {
                villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET,
                        new WalkTarget(pos, FLEE_SPEED, CLOSE_ENOUGH));
            }
        });
    }

    /** Bed → meeting point → village center — whichever exists (§1b chain). */
    private static Optional<BlockPos> destination(ServerLevel level, Villager villager) {
        Optional<BlockPos> bed = memoryPos(villager, MemoryModuleType.HOME);
        if (bed.isPresent()) {
            return bed;
        }
        Optional<BlockPos> bell = memoryPos(villager, MemoryModuleType.MEETING_POINT);
        if (bell.isPresent()) {
            return bell;
        }
        return villageCenter(level, villager);
    }

    private static Optional<BlockPos> memoryPos(Villager villager,
                                                MemoryModuleType<GlobalPos> memory) {
        return villager.getBrain().getMemory(memory).map(GlobalPos::pos);
    }

    /** The rostered home village's center (identity resolves across all records). */
    private static Optional<BlockPos> villageCenter(ServerLevel level, Villager villager) {
        VillagerRoleState state = villager.getData(HearthfolkAttachments.ROLE_STATE);
        if (state.released() || state.residentId().isEmpty()) {
            return Optional.empty();
        }
        UUID residentId = state.residentId().get();
        for (Village village : VillageRegistry.get(level).all()) {
            if (village.roster().byId(residentId).isPresent()) {
                return Optional.of(village.center());
            }
        }
        return Optional.empty();
    }
}
