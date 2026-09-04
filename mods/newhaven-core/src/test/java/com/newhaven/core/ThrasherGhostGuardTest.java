package com.newhaven.core;

import static com.newhaven.core.ThrasherGhostGuard.GREAT_THRASHER;
import static com.newhaven.core.ThrasherGhostGuard.THRASHER;
import static com.newhaven.core.ThrasherGhostGuard.UPGRADE_AQUATIC;
import static com.newhaven.core.ThrasherGhostGuard.shouldSuppressAdd;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Pure test of the ghost-thrasher add predicate — no Minecraft world. Proves the guard fires only for
 * an already-removed Upgrade Aquatic thrasher, and never touches a live entity or any other mod's mob.
 */
class ThrasherGhostGuardTest {

    @Test
    void suppressesTheRemovedPlaceholderThrasher() {
        assertTrue(shouldSuppressAdd(true, UPGRADE_AQUATIC, THRASHER));
    }

    @Test
    void suppressesARemovedGreatThrasherDefensively() {
        assertTrue(shouldSuppressAdd(true, UPGRADE_AQUATIC, GREAT_THRASHER));
    }

    @Test
    void leavesLiveThrashersAlone() {
        // The Great Thrasher is added fresh and NOT removed — it must spawn normally.
        assertFalse(shouldSuppressAdd(false, UPGRADE_AQUATIC, THRASHER));
        assertFalse(shouldSuppressAdd(false, UPGRADE_AQUATIC, GREAT_THRASHER));
    }

    @Test
    void ignoresOtherUpgradeAquaticEntities() {
        // A removed pike/lionfish/etc. from the same mod is not our bug; leave the vanilla path (and its
        // warning, if any) untouched rather than swallow adds we do not understand.
        assertFalse(shouldSuppressAdd(true, UPGRADE_AQUATIC, "pike"));
        assertFalse(shouldSuppressAdd(true, UPGRADE_AQUATIC, "lionfish"));
    }

    @Test
    void ignoresOtherModsAndVanilla() {
        assertFalse(shouldSuppressAdd(true, "minecraft", "zombie"));
        assertFalse(shouldSuppressAdd(true, "cobblemon", "pokemon"));
        // Same path, wrong namespace: must not match on path alone.
        assertFalse(shouldSuppressAdd(true, "someothermod", THRASHER));
    }
}
