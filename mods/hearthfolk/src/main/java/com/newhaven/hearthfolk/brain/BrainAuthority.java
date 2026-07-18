package com.newhaven.hearthfolk.brain;

import com.google.common.collect.ImmutableList;
import com.mojang.datafixers.util.Pair;
import com.newhaven.hearthfolk.HearthfolkAttachments;
import com.newhaven.hearthfolk.VillagerRoleState;
import com.newhaven.hearthfolk.role.RoleInstaller;
import com.newhaven.hearthfolk.village.DayClock;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.DoNothing;
import net.minecraft.world.entity.ai.behavior.HarvestFarmland;
import net.minecraft.world.entity.ai.behavior.RunOne;
import net.minecraft.world.entity.ai.behavior.SetEntityLookTarget;
import net.minecraft.world.entity.ai.behavior.SetLookAndInteract;
import net.minecraft.world.entity.ai.behavior.SetWalkTargetFromBlockMemory;
import net.minecraft.world.entity.ai.behavior.ShowTradesToPlayer;
import net.minecraft.world.entity.ai.behavior.StrollAroundPoi;
import net.minecraft.world.entity.ai.behavior.StrollToPoi;
import net.minecraft.world.entity.ai.behavior.UpdateActivityFromSchedule;
import net.minecraft.world.entity.ai.behavior.UseBonemeal;
import net.minecraft.world.entity.ai.behavior.VillageBoundRandomStroll;
import net.minecraft.world.entity.ai.behavior.WorkAtComposter;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.schedule.Schedule;

/**
 * Puts a working role's villager on OUR day (residents design Lane C): swaps
 * the brain's schedule for the role's registered one, registers the
 * {@code hearthfolk:day} activity package, and adds the {@link PanicHomeward}
 * override — all through the first-class Brain API, no mixin, no
 * {@code makeBrain} rewrite. Vanilla WORK/IDLE stay registered on the brain
 * but our schedule never selects them, so their wander/socialize behaviors can
 * never preempt a beat; CORE (movement, doors, panic trigger, POI claims,
 * trading follow) and vanilla-shaped MEET/REST are untouched.
 *
 * <p>{@link #ensure} is idempotent and cheap (a schedule reference compare),
 * so it rides every path that can rebuild the brain: role install (join, cure,
 * census heal — heal's {@code refreshBrain} runs before its install), the
 * census respawn (whose {@code refreshBrain} runs after install), and the
 * theater driver's awake sweep, which heals the wipe from any vanilla
 * {@code setVillagerData}/age-up refresh within a second.
 *
 * <p>A released villager (stolen-villager rule) keeps whatever brain he has
 * until vanilla next rebuilds it — {@code ensure} never touches him, and a
 * reload restores pure vanilla since the schedule is not persisted.
 */
public final class BrainAuthority {

    /** Vanilla villager behavior speed modifier. */
    static final float SPEED_MODIFIER = 0.5F;
    /** Vanilla stroll pace for the between-beats filler. */
    static final float STROLL_SPEED = 0.4F;

    private BrainAuthority() {}

    /** True when the villager's brain already runs this role's schedule. */
    public static boolean hasAuthority(Villager villager) {
        VillagerRoleState state = villager.getData(HearthfolkAttachments.ROLE_STATE);
        return state.role()
                .map(role -> villager.getBrain().getSchedule()
                        == HearthfolkBrains.scheduleFor(role.getPath()))
                .orElse(false);
    }

    /**
     * Install the role's schedule + day package on the villager's brain if it
     * does not already carry them. Safe to call every sweep tick: the schedule
     * reference is the applied-marker, and a brain rebuild (refreshBrain,
     * profession change) resets it to vanilla, which re-opens the gate.
     */
    public static void ensure(ServerLevel level, Villager villager) {
        VillagerRoleState state = villager.getData(HearthfolkAttachments.ROLE_STATE);
        if (state.released() || state.role().isEmpty()) {
            return; // ambient tier keeps its vanilla brain (scope boundary)
        }
        String rolePath = state.role().get().getPath();
        Schedule ours = HearthfolkBrains.scheduleFor(rolePath);
        if (ours == null) {
            return;
        }
        Brain<Villager> brain = villager.getBrain();
        if (brain.getSchedule() == ours) {
            return; // already applied to this brain instance
        }
        brain.setSchedule(ours);
        brain.addActivity(HearthfolkBrains.DAY.get(), dayPackage(rolePath));
        // Purely additive on PANIC at priority 0, ahead of vanilla's
        // absent-gated away-setters: PanicHomeward owns the walk target for the
        // panic's duration and re-points it home every tick (see its class doc).
        brain.addActivity(Activity.PANIC,
                ImmutableList.of(Pair.of(0, new PanicHomeward())));
        // Snap to the slot the new schedule says we are in; the vanilla
        // activity packages' own UpdateActivityFromSchedule would converge
        // within 20 ticks anyway, this just skips the lag.
        brain.setActiveActivityIfPossible(
                ours.getActivityAt(DayClock.tickOfDay(level.getDayTime())));
    }

    /**
     * The {@code hearthfolk:day} package. Everything that writes WALK_TARGET
     * here is gated on the memory being absent, so a beat's walk target is
     * never overwritten — the fillers only live in the gaps between beats.
     * {@link UpdateActivityFromSchedule} must ride along (vanilla keeps it in
     * every non-core package) or the villager could never leave DAY.
     *
     * <p>The Farmer additionally carries vanilla's real work behaviors —
     * {@code HarvestFarmland} IS his harvest/replant mechanism (ruling
     * 2026-07-10 §1: the deposit beat banks what it reaps) — so suppressing
     * vanilla WORK must not take the fields with it.
     */
    private static ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>>
            dayPackage(String rolePath) {
        ImmutableList.Builder<Pair<Integer, ? extends BehaviorControl<? super Villager>>> b =
                ImmutableList.builder();
        if (RoleInstaller.FARMER.getPath().equals(rolePath)) {
            b.add(Pair.of(2, SetWalkTargetFromBlockMemory.create(
                    MemoryModuleType.JOB_SITE, SPEED_MODIFIER, 9, 100, 1200)));
            b.add(Pair.of(5, new RunOne<Villager>(ImmutableList.of(
                    Pair.of(new WorkAtComposter(), 7),
                    Pair.of(StrollAroundPoi.create(MemoryModuleType.JOB_SITE, STROLL_SPEED, 4), 2),
                    Pair.of(StrollToPoi.create(MemoryModuleType.JOB_SITE, STROLL_SPEED, 1, 10), 5),
                    Pair.of(new HarvestFarmland(), 2),
                    Pair.of(new UseBonemeal(), 4)))));
        }
        b.add(Pair.of(5, new RunOne<Villager>(ImmutableList.of(
                Pair.of(SetEntityLookTarget.create(EntityType.VILLAGER, 8.0F), 2),
                Pair.of(SetEntityLookTarget.create(EntityType.PLAYER, 8.0F), 2),
                Pair.of(new DoNothing(30, 60), 8)))));
        b.add(Pair.of(5, new RunOne<Villager>(ImmutableList.of(
                Pair.of(VillageBoundRandomStroll.create(STROLL_SPEED), 1),
                Pair.of(new DoNothing(30, 60), 2)))));
        b.add(Pair.of(10, new ShowTradesToPlayer(400, 1600)));
        b.add(Pair.of(10, SetLookAndInteract.create(EntityType.PLAYER, 4)));
        b.add(Pair.of(99, UpdateActivityFromSchedule.create()));
        return b.build();
    }
}
