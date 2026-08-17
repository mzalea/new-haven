package com.newhaven.hearthfolk.resident;

/**
 * The pure decision matrix of the dawn/wake census (residents design §3).
 * Events are the fast path, the census is the truth: given what the census
 * observed about one resident, decide the corrective action. No Minecraft
 * types — unit-tests without booting the game.
 *
 * <p>The stolen-villager rule: a resident missing or beyond
 * {@value #RELEASE_DISTANCE_BLOCKS} blocks for {@value #RELEASE_STREAK_CENSUSES}
 * consecutive censuses is <em>released</em>, never respawned over — an
 * unloaded villager might just be hauled away in a boat, and respawning too
 * eagerly would duplicate a working trader. Respawn fires only on a confirmed
 * death (the event marked it) or a vanished zombie conversion.
 */
public final class CensusRules {

    /** Horizontal distance from village center beyond which a resident counts absent. */
    public static final int RELEASE_DISTANCE_BLOCKS = 500;

    /** Consecutive absent censuses before a resident is released from the roster. */
    public static final int RELEASE_STREAK_CENSUSES = 3;

    /** What the census found when it looked for the resident's current entity. */
    public enum Presence {
        /** Loaded, alive, within the release distance of the village center. */
        PRESENT_NEAR,
        /** Loaded and alive but beyond the release distance — stolen-villager candidate. */
        PRESENT_FAR,
        /** Not found among loaded entities: unloaded, despawned, or gone. */
        MISSING
    }

    public enum Decision {
        /** Re-assert profession, role state, and bed/job claims; reset the absent streak. */
        HEAL,
        /** Recast: fresh entity at the bed, reinstall role, bump generation. */
        RESPAWN,
        /** Zombified and the zombie still exists — the cure path reinstalls; do nothing. */
        WAIT_FOR_CURE,
        /** Count one more absent census toward release. */
        COUNT_ABSENT,
        /** Drop the entity from tracking (offers freeze) and recast the role. */
        RELEASE
    }

    private CensusRules() {}

    /**
     * Decide the census action for one resident. {@code absentStreak} is the
     * count of absent censuses <em>before</em> this one; the caller records
     * the increment when the decision is {@link Decision#COUNT_ABSENT}.
     */
    public static Decision decide(boolean deceased, boolean zombified,
                                  Presence presence, int absentStreak) {
        if (deceased) {
            return Decision.RESPAWN; // confirmed by the death event — safe to recast
        }
        if (zombified) {
            // Same entity, converted: the cure reinstalls (GameTested). If the
            // zombie is gone (zombie villagers despawn like any monster), recast.
            return presence == Presence.MISSING ? Decision.RESPAWN : Decision.WAIT_FOR_CURE;
        }
        if (presence == Presence.PRESENT_NEAR) {
            return Decision.HEAL;
        }
        // Far or unloaded: both count toward release, never toward respawn-over.
        return absentStreak + 1 >= RELEASE_STREAK_CENSUSES
                ? Decision.RELEASE
                : Decision.COUNT_ABSENT;
    }

    /** True once a horizontal squared distance is beyond the release radius. */
    public static boolean beyondReleaseDistance(long horizontalDistSq) {
        long d = RELEASE_DISTANCE_BLOCKS;
        return horizontalDistSq > d * d;
    }
}
