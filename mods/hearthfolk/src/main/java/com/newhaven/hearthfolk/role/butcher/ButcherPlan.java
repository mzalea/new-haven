package com.newhaven.hearthfolk.role.butcher;

/**
 * The Butcher's pure decision function (spec §5.1.2 + §9.1): the driver
 * snapshots the world into {@link ButcherSnapshot}, asks {@link #next} what to
 * do, and executes. All branching lives here where it unit-tests without
 * Minecraft.
 *
 * <p>Schedule (spec §5.1.1): dawn market walk → morning hearth loop → midday
 * meal display → afternoon hearth loop → dusk vanilla MEET → night REST. The
 * environment-contract fallbacks (behaviors note §3.3): no market-walk target
 * at all → the beat skips and the hearth loop starts early; no dish produced
 * yet → the display skips. The Butcher's deposit is implicit — the hearth
 * conversion moves stores-to-stores atomically, so there is no carry-home leg.
 */
public final class ButcherPlan {

    public enum Action {
        /** Dawn flavor walk to the Fisher/Farmer/meeting point (§5.1.2). */
        MARKET_WALK,
        /** Stand at the smoker POI: swing, smoke, sizzle, convert (§5.1.2). */
        HEARTH_LOOP,
        /** Carry the latest dish to the meeting point — displayed, never offered. */
        MEAL_DISPLAY,
        /** Vanilla MEET activity (dusk social). */
        GO_MEET,
        /** Vanilla REST activity (night). */
        REST,
        /** Nothing to do this slot — fall through to vanilla idle. */
        IDLE
    }

    private ButcherPlan() {}

    public static Action next(ButcherSnapshot s) {
        return switch (s.band()) {
            case NIGHT -> Action.REST;
            case DUSK -> Action.GO_MEET;
            // No target for the walk → skip the beat, hearth starts early (§3.3).
            case DAWN -> s.marketWalkDone() ? Action.HEARTH_LOOP
                    : s.hasMarketTarget() ? Action.MARKET_WALK
                    : Action.HEARTH_LOOP;
            case MORNING, AFTERNOON -> Action.HEARTH_LOOP;
            // No dish produced yet → skip the display cleanly (§3.3).
            case MIDDAY -> !s.displayDone() && s.hasDishToDisplay()
                    ? Action.MEAL_DISPLAY : Action.IDLE;
        };
    }
}
