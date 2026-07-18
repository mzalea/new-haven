package com.newhaven.hearthfolk.economy;

/**
 * The outcome of resolving one day of the ledger (spec §3.5): the new economic
 * state plus a full breakdown of the day's flows. Watched days bank real
 * harvests and settle here with {@code produced == 0}; unwatched days compute
 * the expected production in closed form (§3.6) — consistent numbers from the
 * same planted fields, whichever fidelity ran.
 *
 * @param economy            resulting village state
 * @param produced           closed-form food units grown/caught today
 *                           (season-scaled, capped); 0 on a theater day, whose
 *                           production entered the stores live via deposits
 * @param consumed           food units villagers ate today
 * @param depositedToStock   net change to stand stock (negative = drawn down)
 * @param importedFood       food units bought via famine insurance
 * @param treasurySpent      emeralds spent on imports
 * @param trickleIn          emeralds added by the traveler trickle
 * @param unmetConsumption   food demand left unfilled — cosmetic only (thin
 *                           stock, no breeding), never starvation or decay
 */
public record DayResult(
        VillageEconomy economy,
        int produced,
        int consumed,
        int depositedToStock,
        int importedFood,
        int treasurySpent,
        int trickleIn,
        int unmetConsumption
) {}
