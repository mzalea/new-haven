package com.newhaven.hearthfolk.brain;

import com.newhaven.hearthfolk.village.DayClock;
import java.util.List;

/**
 * The per-role day table (behaviors note §1, residents design Lane C): which
 * schedule slot a working role occupies at each vanilla tick-of-day. Pure —
 * strings and ints only — so the table construction unit-tests without
 * Minecraft; {@link BrainAuthority} turns rows into real {@code Schedule}s.
 *
 * <p>One slot spans the whole DAWN-through-AFTERNOON stretch: the band table's
 * per-band differences (commute, work loop, deposit trip) are what the role
 * beats already express from {@link DayClock} bands — the schedule's only job
 * is keeping vanilla WORK/IDLE/MEET from preempting them. Dusk MEET and the
 * vanilla-shaped REST stay vanilla activities (§1: every role MEETs at dusk
 * and sleeps at night).
 */
public final class RoleSchedule {

    /** What a schedule row hands the villager to. */
    public enum Slot {
        /** The Hearthfolk day activity — beats own the villager (Lane C). */
        DAY,
        /** Vanilla MEET — dusk convergence at the bell. */
        MEET,
        /** Vanilla REST — sleep, vanilla-shaped. */
        REST
    }

    /** One schedule keyframe: from {@code startTick} of the day, run {@code slot}. */
    public record Row(int startTick, Slot slot) {}

    /** Vanilla's first schedule keyframe — the day's beats start at wake. */
    public static final int DAY_START = 10;
    /** MEET begins where the band table's DUSK band does. */
    public static final int MEET_START = DayClock.Band.DUSK.startTick();
    /** Vanilla villagers head to bed at 12000; sleep stays vanilla-shaped. */
    public static final int REST_START = 12000;

    /**
     * The working roles that get a schedule (RoleInstaller's role ids' paths).
     * Kept by hand alongside the role constants — the Cartographer is here even
     * though he has no stock table, because his beats need the same protection.
     */
    public static final List<String> WORKING_ROLES = List.of(
            "farmer", "fisher", "butcher", "herbalist", "shepherd", "lumberjack",
            "tinker", "cartographer");

    private RoleSchedule() {}

    /**
     * The day table for a role, keyed per role so a role's sheet can diverge
     * (per-role dusk variations and data-driven rows are the flagged stretch)
     * without touching the machinery. v1: all working roles share the band
     * table's common shape — the beats differentiate, the schedule protects.
     */
    public static List<Row> rows(String rolePath) {
        return List.of(
                new Row(DAY_START, Slot.DAY),
                new Row(MEET_START, Slot.MEET),
                new Row(REST_START, Slot.REST));
    }

    /** The slot a role's day is in at a tick-of-day (pre-dawn wraps to REST). */
    public static Slot slotAt(String rolePath, int tickOfDay) {
        List<Row> rows = rows(rolePath);
        Slot slot = rows.get(rows.size() - 1).slot(); // before the first row: still last night's slot
        for (Row row : rows) {
            if (tickOfDay >= row.startTick()) {
                slot = row.slot();
            }
        }
        return slot;
    }
}
