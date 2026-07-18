package com.newhaven.hearthfolk.resident;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.newhaven.hearthfolk.resident.CensusRules.Decision;
import com.newhaven.hearthfolk.resident.CensusRules.Presence;
import org.junit.jupiter.api.Test;

/**
 * The census decision matrix (residents design §3): deceased/zombified/
 * present/missing crossed with the absent streak. The stolen-villager rule's
 * asymmetry is the point under test — absence counts toward release, never
 * toward respawn-over, so a hauled-away trader is never duplicated.
 */
class CensusRulesTest {

    @Test
    void presentNearHeals() {
        assertEquals(Decision.HEAL,
                CensusRules.decide(false, false, Presence.PRESENT_NEAR, 0));
        // A returned wanderer heals no matter how long he was away.
        assertEquals(Decision.HEAL,
                CensusRules.decide(false, false, Presence.PRESENT_NEAR,
                        CensusRules.RELEASE_STREAK_CENSUSES - 1));
    }

    @Test
    void confirmedDeathRespawnsImmediately() {
        assertEquals(Decision.RESPAWN,
                CensusRules.decide(true, false, Presence.MISSING, 0));
        // The death event is authoritative even if a stale entity reads present.
        assertEquals(Decision.RESPAWN,
                CensusRules.decide(true, false, Presence.PRESENT_NEAR, 0));
    }

    @Test
    void zombifiedWaitsWhileTheZombieExists() {
        assertEquals(Decision.WAIT_FOR_CURE,
                CensusRules.decide(false, true, Presence.PRESENT_NEAR, 0));
        assertEquals(Decision.WAIT_FOR_CURE,
                CensusRules.decide(false, true, Presence.PRESENT_FAR, 0));
    }

    @Test
    void vanishedZombieRespawns() {
        assertEquals(Decision.RESPAWN,
                CensusRules.decide(false, true, Presence.MISSING, 0));
    }

    @Test
    void absenceCountsTowardReleaseNeverRespawn() {
        for (Presence away : new Presence[] {Presence.PRESENT_FAR, Presence.MISSING}) {
            for (int streak = 0; streak < CensusRules.RELEASE_STREAK_CENSUSES - 1; streak++) {
                assertEquals(Decision.COUNT_ABSENT,
                        CensusRules.decide(false, false, away, streak),
                        away + " at streak " + streak);
            }
            assertEquals(Decision.RELEASE,
                    CensusRules.decide(false, false, away,
                            CensusRules.RELEASE_STREAK_CENSUSES - 1),
                    away + " at the release threshold");
        }
    }

    @Test
    void releaseDistanceIsAStrictBoundary() {
        long d = CensusRules.RELEASE_DISTANCE_BLOCKS;
        assertFalse(CensusRules.beyondReleaseDistance(d * d), "at the radius is still near");
        assertTrue(CensusRules.beyondReleaseDistance(d * d + 1));
    }
}
