package com.newhaven.hearthfolk.brain;

import com.newhaven.hearthfolk.HearthfolkMod;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.schedule.Schedule;
import net.minecraft.world.entity.schedule.ScheduleBuilder;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registry wiring for the brain-authority lane (residents design Lane C): the
 * {@code hearthfolk:day} activity every working role's beats run under, and
 * one registered {@link Schedule} per working role built from the pure
 * {@link RoleSchedule} day table.
 *
 * <p>Schedules are registered empty and populated at common setup — vanilla's
 * own {@code Schedule.register} pattern — so the schedule registry event never
 * has to race the activity registry for {@link #DAY}.
 */
public final class HearthfolkBrains {

    public static final DeferredRegister<Activity> ACTIVITIES =
            DeferredRegister.create(Registries.ACTIVITY, HearthfolkMod.MOD_ID);
    public static final DeferredRegister<Schedule> SCHEDULES =
            DeferredRegister.create(Registries.SCHEDULE, HearthfolkMod.MOD_ID);

    /** The Hearthfolk day activity — the slot role beats own (Lane C). */
    public static final DeferredHolder<Activity, Activity> DAY =
            ACTIVITIES.register("day", () -> new Activity("hearthfolk_day"));

    private static final Map<String, DeferredHolder<Schedule, Schedule>> ROLE_SCHEDULES =
            new HashMap<>();

    static {
        for (String role : RoleSchedule.WORKING_ROLES) {
            ROLE_SCHEDULES.put(role, SCHEDULES.register(role + "_day", Schedule::new));
        }
    }

    private HearthfolkBrains() {}

    /** Populate the registered schedules from the day table (common setup). */
    public static void buildSchedules() {
        for (Map.Entry<String, DeferredHolder<Schedule, Schedule>> entry
                : ROLE_SCHEDULES.entrySet()) {
            ScheduleBuilder builder = new ScheduleBuilder(entry.getValue().get());
            for (RoleSchedule.Row row : RoleSchedule.rows(entry.getKey())) {
                builder.changeActivityAt(row.startTick(), activityFor(row.slot()));
            }
            builder.build();
        }
    }

    private static Activity activityFor(RoleSchedule.Slot slot) {
        return switch (slot) {
            case DAY -> DAY.get();
            case MEET -> Activity.MEET;
            case REST -> Activity.REST;
        };
    }

    /** The registered schedule for a working role, or null for unscheduled roles. */
    @Nullable
    public static Schedule scheduleFor(String rolePath) {
        DeferredHolder<Schedule, Schedule> holder = ROLE_SCHEDULES.get(rolePath);
        return holder == null ? null : holder.get();
    }
}
