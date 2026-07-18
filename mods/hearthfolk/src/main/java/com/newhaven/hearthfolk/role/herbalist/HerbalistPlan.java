package com.newhaven.hearthfolk.role.herbalist;

import com.newhaven.hearthfolk.economy.Season;

/**
 * The Herbalist's pure decision function (spec §5.3 + §9.1): the driver
 * snapshots the world into {@link HerbalistSnapshot}, asks {@link #next} what to
 * do, and executes. All branching lives here where it unit-tests without
 * Minecraft.
 *
 * <p>Schedule (behaviors note §3.6): dawn berry round → morning brew loop →
 * midday (deposit is implicit — production credits stores in place, so there is
 * no carry-home leg, same as the Butcher) → afternoon brew loop → dusk vanilla
 * MEET → night REST. Environment-contract fallbacks: no qualifying flora at all
 * → the round skips and the Herbalist idles the dawn band ({@link
 * HerbalistWork} produces an honest zero); the brew loop's own no-POI fallback
 * lives in the theater. Winter (§5.3.3): no rounds — the stand still brews
 * stored stock through the work bands.
 */
public final class HerbalistPlan {

    public enum Action {
        /** Dawn perimeter walk: pick ripe bushes, poof at flowers (§5.3). */
        BERRY_ROUND,
        /** Stand at the brewing-stand POI: bubble, witch, brew, credit (§5.3). */
        BREW_LOOP,
        /** Vanilla MEET activity (dusk social). */
        GO_MEET,
        /** Vanilla REST activity (night). */
        REST,
        /** Nothing to do this slot — fall through to vanilla idle. */
        IDLE
    }

    private HerbalistPlan() {}

    public static Action next(HerbalistSnapshot s) {
        return switch (s.band()) {
            case NIGHT -> Action.REST;
            case DUSK -> Action.GO_MEET;
            // Winter cancels rounds; done or no flora → idle the dawn band (§3.6).
            case DAWN -> (s.season() != Season.WINTER && !s.roundDone() && s.hasBerryTargets())
                    ? Action.BERRY_ROUND : Action.IDLE;
            case MORNING, AFTERNOON -> Action.BREW_LOOP;
            // Deposit is implicit (production credits stores in place).
            case MIDDAY -> Action.IDLE;
        };
    }
}
