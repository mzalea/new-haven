package com.newhaven.hearthfolk.brain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.newhaven.hearthfolk.brain.RoleSchedule.Row;
import com.newhaven.hearthfolk.brain.RoleSchedule.Slot;
import com.newhaven.hearthfolk.village.DayClock;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The pure day table (Lane C): rows are the contract {@code HearthfolkBrains}
 * turns into registered vanilla {@code Schedule}s, so their shape — ordering,
 * wrap, band alignment — is pinned here without Minecraft.
 */
class RoleScheduleTest {

    @Test
    void everyWorkingRoleHasAWellFormedDayTable() {
        for (String role : RoleSchedule.WORKING_ROLES) {
            List<Row> rows = RoleSchedule.rows(role);
            assertTrue(rows.size() >= 3, role + ": needs DAY/MEET/REST rows");
            assertEquals(Slot.DAY, rows.get(0).slot(), role + ": the day starts with our slot");
            assertEquals(RoleSchedule.DAY_START, rows.get(0).startTick(),
                    role + ": beats start at vanilla wake");
            for (int i = 1; i < rows.size(); i++) {
                assertTrue(rows.get(i).startTick() > rows.get(i - 1).startTick(),
                        role + ": rows must be strictly ascending");
            }
            assertEquals(Slot.REST, rows.get(rows.size() - 1).slot(),
                    role + ": the day ends in vanilla REST");
            assertTrue(rows.get(rows.size() - 1).startTick() < DayClock.TICKS_PER_DAY,
                    role + ": rows live inside one day");
        }
    }

    @Test
    void slotAtCoversTheVanillaScheduleShape() {
        for (String role : RoleSchedule.WORKING_ROLES) {
            // Pre-dawn wraps to last night's REST, exactly like vanilla's timeline.
            assertEquals(Slot.REST, RoleSchedule.slotAt(role, 0), role);
            assertEquals(Slot.REST, RoleSchedule.slotAt(role, 9), role);
            assertEquals(Slot.DAY, RoleSchedule.slotAt(role, RoleSchedule.DAY_START), role);
            // The whole vanilla WORK/IDLE/MEET stretch belongs to our DAY slot.
            assertEquals(Slot.DAY, RoleSchedule.slotAt(role, 2000), role);
            assertEquals(Slot.DAY, RoleSchedule.slotAt(role, 6000), role);
            assertEquals(Slot.DAY, RoleSchedule.slotAt(role, 10999), role);
            // Dusk MEET rides the band table's DUSK start; sleep stays vanilla.
            assertEquals(Slot.MEET, RoleSchedule.slotAt(role, RoleSchedule.MEET_START), role);
            assertEquals(Slot.MEET, RoleSchedule.slotAt(role, 11999), role);
            assertEquals(Slot.REST, RoleSchedule.slotAt(role, RoleSchedule.REST_START), role);
            assertEquals(Slot.REST, RoleSchedule.slotAt(role, 23999), role);
        }
    }

    @Test
    void meetStartIsTheDuskBandStart() {
        assertEquals(DayClock.Band.DUSK.startTick(), RoleSchedule.MEET_START,
                "dusk MEET convergence must ride the band table");
    }

    @Test
    void allNineWorkingRolesAreScheduled() {
        // The roster ruling's working tier, Millwright pending (Lane 04 gate).
        assertEquals(
                List.of("farmer", "fisher", "butcher", "herbalist", "shepherd",
                        "lumberjack", "tinker", "cartographer"),
                RoleSchedule.WORKING_ROLES);
    }
}
