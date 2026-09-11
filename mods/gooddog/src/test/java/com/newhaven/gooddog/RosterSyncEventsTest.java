package com.newhaven.gooddog;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the cap-gated reconcile logic in {@link RosterSyncEvents}.
 *
 * <p>These test {@link RosterSyncEvents#canReconcileActivate} — the pure cap decision
 * extracted for testability. The full entity-mutation path (wolf.setOrderedToSit) requires
 * a GameTest harness with a live server and registered players/entities.
 *
 * <p>Previously, RosterSyncEvents blindly activated a standing-but-roster-parked companion
 * on join without checking cap. A standing wolf loading while the owner has three active
 * companions would silently give four. These tests verify the fix.
 */
class RosterSyncEventsTest {

    // --- canReconcileActivate ---

    @Test
    void allowsActivationWhenCapHasRoom() {
        // 2 active dogs, 0 active pets, cap 3 → slot free
        DogRoster dogs = rosterWithActive(2);
        PetRoster pets = PetRoster.EMPTY;
        assertTrue(RosterSyncEvents.canReconcileActivate(dogs, pets, 3));
    }

    @Test
    void blocksActivationWhenCapExact() {
        // 3 active dogs, cap 3 → cap full
        DogRoster dogs = rosterWithActive(3);
        PetRoster pets = PetRoster.EMPTY;
        assertFalse(RosterSyncEvents.canReconcileActivate(dogs, pets, 3));
    }

    @Test
    void blocksActivationWhenCapFullMixed() {
        // 1 active dog + 2 active pets, cap 3 → cap full
        DogRoster dogs = rosterWithActive(1);
        PetRoster pets = petRosterWithActive(2);
        assertFalse(RosterSyncEvents.canReconcileActivate(dogs, pets, 3));
    }

    @Test
    void allowsActivationWithParkedDogsNotCounted() {
        // 0 active dogs (all parked), 0 active pets, cap 3 → cap has room
        DogRoster dogs = rosterWithActive(0);
        PetRoster pets = PetRoster.EMPTY;
        assertTrue(RosterSyncEvents.canReconcileActivate(dogs, pets, 3));
    }

    @Test
    void blocksActivationWhenOverCap() {
        // 4 active dogs (somehow over cap), cap 3 → still blocked
        DogRoster dogs = rosterWithActive(4);
        PetRoster pets = PetRoster.EMPTY;
        assertFalse(RosterSyncEvents.canReconcileActivate(dogs, pets, 3));
    }

    // --- Helpers ---

    private static DogRoster rosterWithActive(int count) {
        List<DogSlot> slots = new java.util.ArrayList<>();
        for (int i = 0; i < count; i++) {
            slots.add(DogSlot.fresh(UUID.randomUUID(), "dog" + i, Optional.empty(),
                    UUID.randomUUID(), true));
        }
        return new DogRoster(slots);
    }

    private static PetRoster petRosterWithActive(int count) {
        List<PetSlot> slots = new java.util.ArrayList<>();
        for (int i = 0; i < count; i++) {
            slots.add(PetSlot.fresh(UUID.randomUUID(), "naturalist:bird", "bird" + i,
                    UUID.randomUUID(), true));
        }
        return new PetRoster(slots);
    }
}
