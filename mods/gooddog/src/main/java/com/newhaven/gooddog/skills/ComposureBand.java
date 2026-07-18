package com.newhaven.gooddog.skills;

import java.util.ArrayList;
import java.util.List;

/**
 * The automatic Composure ladder (DOG_MOD_SPEC §4): as a dog levels it sheds
 * vanilla wolf jank in five bands, no points spent. Each band is a level-gated
 * goal-set attached by {@link SkillGoalManager#sync} — the same path the talents
 * and load-reapply use — so composure updates the instant a dog levels and
 * survives save/load.
 *
 * <p>Bands are cumulative: a dog keeps every lower band's calm as it climbs, so
 * a level-15 dog carries all five. This enum is the pure level→band mapping;
 * the in-world behaviours attach as {@link ComposureGoal}s.
 */
public enum ComposureBand {
    NONE(0),
    MANNERS(1),
    HEEL(4),
    SENSE(7),
    POISE(10),
    BONDED(13);

    private final int minLevel;

    ComposureBand(int minLevel) {
        this.minLevel = minLevel;
    }

    public int minLevel() {
        return minLevel;
    }

    /** The highest band a dog of this level has reached. */
    public static ComposureBand forLevel(int level) {
        ComposureBand best = NONE;
        for (ComposureBand b : values()) {
            if (b != NONE && level >= b.minLevel) {
                best = b;
            }
        }
        return best;
    }

    /**
     * Every real band a dog of this level holds (cumulative, excluding NONE), in
     * ascending order — the goal-set {@link SkillGoalManager} attaches.
     */
    public static List<ComposureBand> bandsFor(int level) {
        List<ComposureBand> out = new ArrayList<>();
        for (ComposureBand b : values()) {
            if (b != NONE && level >= b.minLevel) {
                out.add(b);
            }
        }
        return out;
    }
}
