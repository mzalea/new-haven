package com.newhaven.gooddog;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the cap-gated reconcile logic in {@link RosterSyncEvents}.
 *
 * <p>Tests {@link RosterSyncEvents#canReconcileActivate} — the pure cap decision extracted for
 * testability. The full entity-mutation path (wolf.setOrderedToSit) requires a GameTest harness.
 *
 * <p>Previously, RosterSyncEvents blindly activated a standing-but-parked companion on join
 * without checking cap. A standing wolf loading while the owner has three active companions would
 * silently give four. These tests verify the fix.
 */
class RosterSyncEventsTest {

    @Test
    void allowsActivationWhenCapHasRoom() {
        assertTrue(RosterSyncEvents.canReconcileActivate(2, 0, 3));
    }

    @Test
    void blocksActivationWhenCapExact() {
        assertFalse(RosterSyncEvents.canReconcileActivate(3, 0, 3));
    }

    @Test
    void blocksActivationWhenCapFullMixed() {
        assertFalse(RosterSyncEvents.canReconcileActivate(1, 2, 3));
    }

    @Test
    void allowsActivationWhenEmpty() {
        assertTrue(RosterSyncEvents.canReconcileActivate(0, 0, 3));
    }

    @Test
    void blocksActivationWhenOverCap() {
        assertFalse(RosterSyncEvents.canReconcileActivate(4, 0, 3));
    }
}
