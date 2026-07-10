package com.newhaven.hearthfolk.role.fisher;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.DayClock;

/**
 * The Fisher's pure decision function (spec §9.1 + §4.2.2): behaviors are thin
 * shells that snapshot the world into {@link FishSnapshot}, ask {@link #next}
 * what to do, and execute the returned {@link Action}. All branching logic lives
 * here where it unit-tests without Minecraft; GameTests verify execution, not
 * logic.
 *
 * <p>Schedule (spec §4.2.1): dawn/morning/midday = fish, afternoon = deposit,
 * dusk = vanilla MEET, night = REST. Thunder overrides to go-home regardless of
 * time (§4.2.2). The Fisher is the year-round anchor.
 *
 * <p>Winter override (§4.2.3): shorter hours — no dawn fishing (a late start)
 * and a midday fire warm-up (idle, no fishing) — but he still works the MORNING
 * and AFTERNOON bands, so the anchor keeps producing all winter. This is
 * hardcoded here for now; when the generic {@code SeasonOverride} config
 * machinery (behaviors note §5) lands, these winter rows lift into data.
 */
public final class FishPlan {

    public enum Action {
        /** Locate or revalidate the fishing spot (FISHING_SPOT memory, §4.2.2). */
        SEEK_SPOT,
        /** Walk to spot, sit, cast, reel. Stagecraft gated on bobber mixin (§4.2.2). */
        FISH,
        /** Transfer carried fish from personal inventory to village stores (§3.3). */
        DEPOSIT_CATCH,
        /** Vanilla MEET activity (dusk social). */
        GO_MEET,
        /** Vanilla REST activity (night). */
        REST,
        /** Nothing to do this slot — fall through to vanilla idle. */
        IDLE
    }

    private FishPlan() {}

    public static Action next(FishSnapshot s) {
        // Thunder overrides the schedule: go home until it passes (§4.2.2).
        if (s.thunderstorm()) {
            return s.band() == DayClock.Band.NIGHT ? Action.REST : Action.IDLE;
        }
        boolean winter = s.season() == Season.WINTER;
        return switch (s.band()) {
            case NIGHT -> Action.REST;
            case DUSK -> Action.GO_MEET;
            // Late afternoon is the scheduled deposit window.
            case AFTERNOON -> s.carriedCatch() > 0 ? Action.DEPOSIT_CATCH : Action.IDLE;
            // Winter shortens hours: no dawn fishing, midday fire warm-up (§4.2.3).
            case DAWN, MIDDAY -> winter ? Action.IDLE : workingHoursAction(s);
            // Morning: fish year-round — or deposit early if the pack is full.
            case MORNING -> workingHoursAction(s);
        };
    }

    private static Action workingHoursAction(FishSnapshot s) {
        if (s.carriedCatch() >= s.depositThreshold()) {
            return Action.DEPOSIT_CATCH;
        }
        if (!s.hasSpot()) {
            return Action.SEEK_SPOT;
        }
        return Action.FISH;
    }
}
