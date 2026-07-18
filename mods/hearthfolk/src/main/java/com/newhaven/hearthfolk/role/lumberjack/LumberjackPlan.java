package com.newhaven.hearthfolk.role.lumberjack;

import com.newhaven.hearthfolk.economy.Season;
import com.newhaven.hearthfolk.village.DayClock;

/**
 * The Lumberjack's pure decision function (spec §4.3.2 + §9.1): the driver
 * snapshots the world into a {@link LumberjackSnapshot}, asks {@link #next} what
 * to do, and executes the returned {@link Action}. All schedule, season, and
 * environment-contract branching lives here where it unit-tests without
 * Minecraft; the driver only executes.
 *
 * <p>Schedule (behaviors note §1 Lumberjack row): dawn/morning/afternoon are
 * work bands, midday is the trip-return deposit window, dusk MEETs, night RESTs.
 * Within a work band the role picks planting vs. felling by season (§4.3.3):
 *
 * <ul>
 *   <li><b>Spring</b> — planting-heavy: plant whenever there's ground, only fell
 *       when there's nothing to plant.</li>
 *   <li><b>Summer</b> — normal: morning favours the fell trip, afternoon favours
 *       planting (the behaviors-note band split), each falling back to the other.</li>
 *   <li><b>Autumn</b> — felling-heavy: fell whenever there's a tree, plant only
 *       when there's nothing to fell (firewood-before-winter flavour).</li>
 *   <li><b>Winter</b> — no planting at all (DT dormancy): rare short fell trips
 *       only, otherwise the fireside/job-site floor.</li>
 * </ul>
 *
 * <p>Environment contract (behaviors note §1b, lane brief §1): when a band would
 * work but neither planting nor felling is possible, it returns {@link
 * Action#JOBSITE_BEAT} — the villager still visibly works at its fletching table
 * and wood production is honestly zero. No-plant-but-fellable and
 * plantable-but-no-tree both stay productive; only the truly barren case floors
 * out. This is hardcoded until the generic {@code SeasonOverride} machinery
 * (behaviors note §5) lands, matching the Fisher's winter rows.
 */
public final class LumberjackPlan {

    public enum Action {
        /** Walk the village perimeter planting DT saplings on open ground (§4.3.2). */
        PLANT_ROUND,
        /** Day Trip to a mature tree: fell one, replant at the stump, carry a log home (§4.3.2). */
        GROVE_TRIP,
        /** Bank carried wood into the village stores (§3.3, shared with Farmer). */
        DEPOSIT,
        /** Environment-contract floor: swing at the fletching table, wood zero (§1b). */
        JOBSITE_BEAT,
        /** Vanilla MEET activity (dusk social). */
        GO_MEET,
        /** Vanilla REST activity (night). */
        REST
    }

    private LumberjackPlan() {}

    public static Action next(LumberjackSnapshot s) {
        return switch (s.band()) {
            case NIGHT -> Action.REST;
            case DUSK -> Action.GO_MEET;
            // Midday is the scheduled return-and-deposit window.
            case MIDDAY -> s.carriedWood() > 0 ? Action.DEPOSIT : work(s);
            case DAWN, MORNING, AFTERNOON ->
                    s.carriedWood() >= s.depositThreshold() ? Action.DEPOSIT : work(s);
        };
    }

    /** Choose the work-band action by season and (in summer) band. */
    private static Action work(LumberjackSnapshot s) {
        return switch (s.season()) {
            // Winter: no planting; only the occasional fell, else the fireside floor.
            case WINTER -> s.canFell() ? Action.GROVE_TRIP : Action.JOBSITE_BEAT;
            // Spring: plant first, fell only when there's nowhere left to plant.
            case SPRING -> plantThenFell(s);
            // Autumn: fell first, plant only when there's no tree to take.
            case AUTUMN -> fellThenPlant(s);
            // Summer: the behaviors-note band split — morning fells, afternoon plants.
            case SUMMER -> s.band() == DayClock.Band.MORNING ? fellThenPlant(s) : plantThenFell(s);
        };
    }

    private static Action plantThenFell(LumberjackSnapshot s) {
        if (s.canPlant()) {
            return Action.PLANT_ROUND;
        }
        return s.canFell() ? Action.GROVE_TRIP : Action.JOBSITE_BEAT;
    }

    private static Action fellThenPlant(LumberjackSnapshot s) {
        if (s.canFell()) {
            return Action.GROVE_TRIP;
        }
        return s.canPlant() ? Action.PLANT_ROUND : Action.JOBSITE_BEAT;
    }
}
