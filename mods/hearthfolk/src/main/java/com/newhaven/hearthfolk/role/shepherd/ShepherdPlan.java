package com.newhaven.hearthfolk.role.shepherd;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.DayClock;

/**
 * The Shepherd's pure decision function (spec §5.2, behaviors §3.4): behaviors
 * are thin shells that snapshot the world into {@link ShepherdSnapshot}, ask
 * {@link #next} what to do, and execute the returned {@link Action}. All
 * branching logic lives here where it unit-tests without Minecraft; GameTests
 * verify execution, not logic.
 *
 * <p>Schedule (behaviors §1/§3.4): dawn/dusk = pen commute, morning = shear then
 * tend, midday = deposit, afternoon = tend, dusk = vanilla MEET, night = REST.
 * The cap-gated breeding decision inside {@code TEND_FLOCK} is a second gate
 * ({@link ShepherdBreeding}) the executor consults with live flock counts — this
 * plan only routes the beat.
 *
 * <p>Environment contract (behaviors §1b): {@code hasFlock == false} collapses
 * every flock beat to {@link Action#IDLE}, which the driver renders as the
 * generic job-site beat at the shepherd's loom — production honestly zero until
 * a flock exists.
 */
public final class ShepherdPlan {

    public enum Action {
        /** Walk barn→pen at dawn, pen→barn at dusk (behaviors §3.4 PenCommute). */
        PEN_COMMUTE,
        /** Shear the nearest ready sheep, wool to inventory (ShearFlock). */
        SHEAR_FLOCK,
        /** Stand among the flock, hold wheat, breed under cap (TendFlock). */
        TEND_FLOCK,
        /** Carry banked wool to the village stores (DepositToStores). */
        DEPOSIT,
        /** Vanilla MEET activity (dusk social). */
        GO_MEET,
        /** Vanilla REST activity (night). */
        REST,
        /** No flock work possible — fall through to the generic job-site beat. */
        IDLE
    }

    private ShepherdPlan() {}

    public static Action next(ShepherdSnapshot s) {
        return switch (s.band()) {
            case NIGHT -> Action.REST;
            case DUSK -> Action.GO_MEET;
            case DAWN -> s.hasFlock() ? Action.PEN_COMMUTE : Action.IDLE;
            // Midday is the scheduled deposit window; nothing to carry → tend on.
            case MIDDAY -> s.carriedWool() > 0 ? Action.DEPOSIT : workAction(s);
            // Morning/afternoon are the work bands: bank a full pack early, else
            // shear a ready sheep, else tend (which is where breeding happens).
            default -> s.carriedWool() >= s.depositThreshold() ? Action.DEPOSIT : workAction(s);
        };
    }

    private static Action workAction(ShepherdSnapshot s) {
        if (!s.hasFlock()) {
            return Action.IDLE; // no animals → generic job-site beat, honest zero
        }
        // Winter shelter (§5.2.3): the flock is kept in, no shear trips, breeding
        // is already blocked in ShepherdBreeding — he tends the flock and the
        // shop sells stored wool/leather. Winter wool production is honestly zero.
        if (s.season() == Season.WINTER) {
            return Action.TEND_FLOCK;
        }
        return s.shearReady() ? Action.SHEAR_FLOCK : Action.TEND_FLOCK;
    }
}
