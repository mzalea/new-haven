package com.newhaven.hearthfolk.role.farmer;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.DayClock;

/**
 * The Farmer's pure decision function (spec §9.2 flake-control): behaviors are
 * thin shells that snapshot the world into {@link FarmSnapshot}, ask
 * {@link #next} what to do, and execute the returned {@link Action}. All the
 * branching logic — the schedule, seasonal gating, claim-then-deposit ordering —
 * lives here where it unit-tests without Minecraft, so GameTests only have to
 * verify execution, not logic.
 *
 * <p>Encodes the §4.1.1 schedule (dawn/afternoon tend, midday deposit + idle,
 * dusk MEET, night REST) and the §4.1.3 winter swap (fireside idle, sells stored
 * stock, no field work).
 */
public final class FarmPlan {

    public enum Action {
        /** Walk to a harvestable/plantable crop and work it. */
        TEND_CROPS,
        /** Carry surplus to the claimed stand and deposit (keeping the reserve). */
        DEPOSIT_TO_SHOP,
        /** One-shot: claim the designated stand. */
        CLAIM_STAND,
        /** Winter atmosphere: stand near a heat source. */
        SEEK_HEAT,
        /** Vanilla MEET activity (dusk social). */
        GO_MEET,
        /** Vanilla REST activity (night). */
        REST,
        /** Nothing to do this slot — fall through to vanilla idle. */
        IDLE
    }

    private FarmPlan() {}

    public static Action next(FarmSnapshot s) {
        DayClock.Band band = s.band();

        // Winter (§4.1.3): fields are dormant. Fireside idle by day, still the
        // vanilla evening/night rhythm, sells stored stock (no field work).
        if (s.season() == Season.WINTER) {
            return switch (band) {
                case NIGHT -> Action.REST;
                case DUSK -> Action.GO_MEET;
                default -> Action.SEEK_HEAT;
            };
        }

        switch (band) {
            case NIGHT:
                return Action.REST;
            case DUSK:
                return Action.GO_MEET;
            default:
                // Working hours (dawn/morning/midday/afternoon).
                if (!s.hasClaim()) {
                    // No stand is never an error (Law 4): claim if one's free,
                    // otherwise just work the fields (vanilla trades still work).
                    if (s.standAvailableToClaim()) {
                        return Action.CLAIM_STAND;
                    }
                    return s.hasHarvestTarget() ? Action.TEND_CROPS : Action.IDLE;
                }
                // Deposit when the pack is full enough, or at the midday slot
                // (schedule: "midday: deposit + idle at composter").
                if (s.carriedSellables() >= s.depositThreshold()) {
                    return Action.DEPOSIT_TO_SHOP;
                }
                if (band == DayClock.Band.MIDDAY) {
                    return s.carriedSellables() > 0 ? Action.DEPOSIT_TO_SHOP : Action.IDLE;
                }
                if (s.hasHarvestTarget()) {
                    return Action.TEND_CROPS;
                }
                // Fields exhausted for now: bank whatever we're carrying.
                return s.carriedSellables() > 0 ? Action.DEPOSIT_TO_SHOP : Action.IDLE;
        }
    }
}
